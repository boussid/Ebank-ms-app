import { DecimalPipe } from '@angular/common';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { BankService, OperationStats, SimulationStatus } from '../core/bank.service';
import { errorMessage } from '../core/credit.service';

@Component({
  selector: 'app-activity',
  imports: [DecimalPipe, FormsModule],
  template: `
    <div class="heading">
      <h1>Activité des comptes</h1>
      <span class="live" [class.on]="live()" role="status">{{ live() ? 'En direct' : 'Connexion…' }}</span>
    </div>
    <p class="muted">Calculé par analytics-service (Kafka Streams) à partir des opérations publiées par ebank-service.</p>
    <div class="actions simulation">
      <button type="button" [class.secondary]="!simulation()?.running" (click)="toggleSimulation()" [disabled]="switching()">
        {{ simulation()?.running ? 'Arrêter la simulation' : 'Simuler des opérations' }}
      </button>
      <span class="muted" role="status">
        @if (simulation()?.running) {
          Une opération aléatoire toutes les 2 s ({{ simulation()?.generated }} enregistrée(s)), arrêt automatique après 3 min.
        } @else {
          Ou saisissez une opération dans le menu Opérations.
        }
      </span>
    </div>
    <div class="filters">
      <label>Du <input type="date" [ngModel]="from()" (ngModelChange)="from.set($event ?? ''); load()" /></label>
      <label>au <input type="date" [ngModel]="to()" (ngModelChange)="to.set($event ?? ''); load()" /></label>
      @if (from() || to()) {
        <button type="button" class="secondary" (click)="from.set(''); to.set(''); load()">Toute la période</button>
      }
    </div>
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
    @if (stats(); as s) {
      <dl class="stats">
        <div><dt>Opérations</dt><dd>{{ s.total.count }}</dd></div>
        <div><dt>Total des crédits</dt><dd>{{ s.total.creditTotal | number: '1.2-2' }}</dd></div>
        <div><dt>Total des débits</dt><dd>{{ s.total.debitTotal | number: '1.2-2' }}</dd></div>
      </dl>
      <p class="muted">Mis à jour à {{ updatedAt() }}</p>

      <h2>Par compte</h2>
      <table>
        <thead>
          <tr><th scope="col">Compte</th><th scope="col" class="amount">Opérations</th>
            <th scope="col" class="amount">Crédits (DH)</th><th scope="col" class="amount">Débits (DH)</th></tr>
        </thead>
        <tbody>
          @for (line of s.accounts; track line.key) {
            <tr [class.flash]="flashed() === line.key">
              <td>{{ line.key }}</td>
              <td class="amount">{{ line.count }}</td>
              <td class="amount">{{ line.creditTotal | number: '1.2-2' }}</td>
              <td class="amount">{{ line.debitTotal | number: '1.2-2' }}</td>
            </tr>
          } @empty {
            <tr><td colspan="4" class="muted">Aucune opération sur cette période.</td></tr>
          }
        </tbody>
      </table>

      <h2 class="spaced">Par jour</h2>
      <table>
        <thead>
          <tr><th scope="col">Jour</th><th scope="col" class="amount">Opérations</th>
            <th scope="col" class="amount">Crédits (DH)</th><th scope="col" class="amount">Débits (DH)</th></tr>
        </thead>
        <tbody>
          @for (line of s.days; track line.key) {
            <tr>
              <td>{{ line.key }}</td>
              <td class="amount">{{ line.count }}</td>
              <td class="amount">{{ line.creditTotal | number: '1.2-2' }}</td>
              <td class="amount">{{ line.debitTotal | number: '1.2-2' }}</td>
            </tr>
          }
        </tbody>
      </table>
    } @else if (!error()) {
      <p class="muted">Chargement…</p>
    }
  `,
})
export class Activity {
  private readonly bank = inject(BankService);
  readonly from = signal('');
  readonly to = signal('');
  readonly stats = signal<OperationStats | null>(null);
  readonly error = signal('');
  readonly live = signal(false);
  readonly updatedAt = signal('');
  readonly flashed = signal('');
  readonly simulation = signal<SimulationStatus | null>(null);
  readonly switching = signal(false);
  private pending: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    this.load();
    const stop = this.bank.followStats(
      () => this.scheduleReload(),
      (live) => {
        this.live.set(live);
        if (live) this.load(); // rattrape ce qui a pu arriver pendant une coupure
      },
    );
    inject(DestroyRef).onDestroy(() => {
      stop();
      clearTimeout(this.pending);
    });
  }

  toggleSimulation(): void {
    this.switching.set(true);
    this.bank.setSimulation(!this.simulation()?.running).subscribe({
      next: (status) => {
        this.simulation.set(status);
        this.switching.set(false);
      },
      error: (e) => {
        this.switching.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }

  private refreshSimulation(): void {
    this.bank.simulation().subscribe({ next: (status) => this.simulation.set(status), error: () => {} });
  }

  /** Regroupe les rafales d'événements en un seul rechargement. */
  private scheduleReload(): void {
    clearTimeout(this.pending);
    this.pending = setTimeout(() => this.load(), 300);
  }

  load(): void {
    this.refreshSimulation();
    const before = this.stats();
    this.bank.stats(this.from(), this.to()).subscribe({
      next: (stats) => {
        const changed = stats.accounts.find(
          (line) => before && before.accounts.find((old) => old.key === line.key)?.count !== line.count,
        );
        this.flashed.set(changed?.key ?? '');
        this.stats.set(stats);
        this.error.set('');
        this.updatedAt.set(new Date().toLocaleTimeString('fr-FR'));
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }
}
