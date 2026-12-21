import { DatePipe, DecimalPipe, formatDate } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { channelLabels, Credit, CreditService, CreditStats, CreditStatus, errorMessage, statusLabels } from '../core/credit.service';

export function formatDelay(seconds: number | null): string {
  if (seconds === null) return '–';
  if (seconds < 60) return `${Math.round(seconds)} s`;
  const minutes = Math.round(seconds / 60);
  if (minutes < 60) return `${minutes} min`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours} h ${minutes % 60} min`;
  return `${Math.floor(hours / 24)} j ${hours % 24} h`;
}

@Component({
  selector: 'app-dashboard',
  imports: [DatePipe, DecimalPipe, FormsModule],
  template: `
    <div class="heading">
      <h1>Tableau de bord</h1>
      <button type="button" class="secondary" (click)="load()">Actualiser</button>
    </div>
    <div class="filters">
      <label>Déposées du <input type="date" [ngModel]="from()" (ngModelChange)="from.set($event ?? ''); load()" /></label>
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
        <div><dt>En attente</dt><dd>{{ s.pending }}</dd></div>
        <div><dt>Acceptées</dt><dd>{{ s.accepted }}</dd></div>
        <div><dt>Refusées</dt><dd>{{ s.refused }}</dd></div>
        <div><dt>Délai moyen de décision</dt><dd>{{ formatDelay(s.averageDecisionSeconds) }}</dd></div>
      </dl>
    }
    <div class="heading">
      <h2>Demandes</h2>
      <label>
        Statut
        <select [ngModel]="status()" (ngModelChange)="status.set($event)">
          <option value="">Tous</option>
          <option value="EN_ATTENTE">En attente</option>
          <option value="ACCEPTEE">Acceptées</option>
          <option value="REFUSEE">Refusées</option>
        </select>
      </label>
    </div>
    @for (credit of visible(); track credit.reference) {
      <article class="card">
        <div class="heading">
          <h3>{{ credit.amount | number }} DH sur {{ credit.durationMonths }} mois</h3>
          <span class="status" [class]="credit.status">{{ statusLabels[credit.status] }}</span>
        </div>
        <p class="muted">
          Client n° {{ credit.customerId }}, {{ credit.reference }}, déposée le
          {{ credit.createdAt | date: 'd MMMM y à HH:mm' }} ({{ channelLabels[credit.channel] }})
        </p>
        @if (credit.decisionReason) {
          <p><strong>Motif :</strong> {{ credit.decisionReason }}</p>
        }
        @if (credit.status === 'EN_ATTENTE') {
          @if (selected() === credit.reference) {
            <label [for]="credit.reference">Motif de la décision (obligatoire)</label>
            <textarea [id]="credit.reference" rows="3" maxlength="500" [ngModel]="reason()" (ngModelChange)="reason.set($event)"></textarea>
            @if (decisionError()) {
              <p class="error" role="alert">{{ decisionError() }}</p>
            }
            <div class="actions">
              <button type="button" (click)="decide(credit, 'ACCEPTEE')" [disabled]="sending() || !reason().trim()">Accepter</button>
              <button type="button" class="danger" (click)="decide(credit, 'REFUSEE')" [disabled]="sending() || !reason().trim()">Refuser</button>
              <button type="button" class="secondary" (click)="open('')" [disabled]="sending()">Annuler</button>
            </div>
          } @else {
            <div class="actions"><button type="button" class="secondary" (click)="open(credit.reference)">Traiter</button></div>
          }
        }
      </article>
    } @empty {
      <p class="muted">{{ credits() ? 'Aucune demande ne correspond à ces filtres.' : 'Chargement…' }}</p>
    }
  `,
})
export class Dashboard {
  private readonly service = inject(CreditService);
  readonly from = signal('');
  readonly to = signal('');
  readonly status = signal<CreditStatus | ''>('');
  readonly credits = signal<Credit[] | null>(null);
  readonly stats = signal<CreditStats | null>(null);
  readonly error = signal('');
  readonly selected = signal('');
  readonly reason = signal('');
  readonly decisionError = signal('');
  readonly sending = signal(false);
  readonly statusLabels = statusLabels;
  readonly channelLabels = channelLabels;
  readonly formatDelay = formatDelay;

  readonly visible = computed(() =>
    (this.credits() ?? []).filter((c) => {
      const day = formatDate(c.createdAt, 'yyyy-MM-dd', 'fr');
      return (
        (!this.status() || c.status === this.status()) &&
        (!this.from() || day >= this.from()) &&
        (!this.to() || day <= this.to())
      );
    }),
  );

  constructor() {
    this.load();
  }

  load(): void {
    forkJoin({ credits: this.service.all(), stats: this.service.stats(this.from(), this.to()) }).subscribe({
      next: ({ credits, stats }) => {
        this.credits.set(credits);
        this.stats.set(stats);
        this.error.set('');
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  open(reference: string): void {
    this.selected.set(reference);
    this.reason.set('');
    this.decisionError.set('');
  }

  decide(credit: Credit, status: CreditStatus): void {
    this.sending.set(true);
    this.decisionError.set('');
    this.service.decide(credit.reference, status, this.reason().trim()).subscribe({
      next: () => {
        this.sending.set(false);
        this.open('');
        this.load();
      },
      error: (e) => {
        this.sending.set(false);
        this.decisionError.set(errorMessage(e));
      },
    });
  }
}
