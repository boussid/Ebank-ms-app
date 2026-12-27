import { DecimalPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { accountLabel, BankService, JobResult, monthLabel, previousMonth, Statement } from '../core/bank.service';
import { errorMessage } from '../core/credit.service';

@Component({
  selector: 'app-statements-admin',
  imports: [DecimalPipe, FormsModule],
  template: `
    <h1>Relevés mensuels</h1>
    <p class="muted">
      Le job Spring Batch tourne seul le 1er de chaque mois à 3 h pour le mois écoulé. Vous pouvez aussi le lancer ici.
      Relancer un mois met à jour ses relevés sans créer de doublon.
    </p>
    <div class="filters">
      <label>Mois <input type="month" [max]="maxMonth" [ngModel]="month()" (ngModelChange)="month.set($event ?? ''); load()" /></label>
      <button type="button" (click)="generate()" [disabled]="running() || !month()">
        {{ running() ? 'Génération…' : 'Générer les relevés' }}
      </button>
    </div>
    @if (result(); as r) {
      <p [class.ok]="r.status === 'COMPLETED'" [class.error]="r.status !== 'COMPLETED'" role="status">
        @if (r.status === 'COMPLETED') {
          {{ monthLabel(r.month) }} : {{ r.statements }} relevé(s), dont {{ r.created }} créé(s) et {{ r.updated }} mis à jour.
        } @else {
          Le job a échoué ({{ r.status }}). Aucun relevé n'a été modifié.
        }
      </p>
    }
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
    @if (month()) {
      <h2 class="spaced">Relevés de {{ monthLabel(month()) }}</h2>
      <table>
        <thead>
          <tr>
            <th scope="col">Compte</th><th scope="col">Client</th><th scope="col" class="amount">Opér.</th>
            <th scope="col" class="amount">Solde initial</th><th scope="col" class="amount">Crédits</th>
            <th scope="col" class="amount">Débits</th><th scope="col" class="amount">Solde final</th>
          </tr>
        </thead>
        <tbody>
          @for (s of statements(); track s.id) {
            <tr>
              <td>{{ accountLabel(s.accountType) }} {{ s.accountId.slice(0, 8) }}</td>
              <td>n° {{ s.customerId }}</td>
              <td class="amount">{{ s.operationCount }}</td>
              <td class="amount">{{ s.openingBalance | number: '1.2-2' }}</td>
              <td class="amount">{{ s.totalCredits | number: '1.2-2' }}</td>
              <td class="amount">{{ s.totalDebits | number: '1.2-2' }}</td>
              <td class="amount">{{ s.closingBalance | number: '1.2-2' }}</td>
            </tr>
          } @empty {
            <tr><td colspan="7" class="muted">Aucun relevé pour ce mois. Lancez la génération.</td></tr>
          }
        </tbody>
      </table>
    }
  `,
})
export class StatementsAdmin {
  private readonly bank = inject(BankService);
  readonly maxMonth = previousMonth(new Date(new Date().getFullYear(), new Date().getMonth() + 1, 1));
  readonly month = signal(previousMonth());
  readonly statements = signal<Statement[]>([]);
  readonly result = signal<JobResult | null>(null);
  readonly error = signal('');
  readonly running = signal(false);
  readonly monthLabel = monthLabel;
  readonly accountLabel = accountLabel;

  constructor() {
    this.load();
  }

  load(): void {
    if (!this.month()) return;
    this.bank.statements(this.month()).subscribe({
      next: (list) => {
        this.statements.set(list);
        this.error.set('');
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  generate(): void {
    this.running.set(true);
    this.result.set(null);
    this.error.set('');
    this.bank.generateStatements(this.month()).subscribe({
      next: (r) => {
        this.running.set(false);
        this.result.set(r);
        this.load();
      },
      error: (e) => {
        this.running.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }
}
