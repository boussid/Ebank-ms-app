import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { channelLabels, Credit, CreditService, errorMessage, statusLabels } from '../core/credit.service';

@Component({
  selector: 'app-my-credits',
  imports: [DatePipe, DecimalPipe, RouterLink],
  template: `
    <div class="heading">
      <h1>Mes demandes</h1>
      <button type="button" class="secondary" (click)="load()">Actualiser</button>
    </div>
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    } @else if (credits(); as list) {
      @for (credit of list; track credit.reference) {
        <article class="card">
          <div class="heading">
            <h2>{{ credit.amount | number }} DH sur {{ credit.durationMonths }} mois</h2>
            <span class="status" [class]="credit.status">{{ statusLabels[credit.status] }}</span>
          </div>
          <p class="muted">
            {{ credit.reference }}, déposée le {{ credit.createdAt | date: 'd MMMM y à HH:mm' }} ({{ channelLabels[credit.channel] }})
          </p>
          @if (credit.decisionReason) {
            <p><strong>Motif :</strong> {{ credit.decisionReason }}</p>
          }
        </article>
      } @empty {
        <section class="card">
          <p>Vous n'avez pas encore de demande.</p>
          <a class="button" routerLink="/nouvelle">Demander un crédit</a>
        </section>
      }
    } @else {
      <p class="muted">Chargement…</p>
    }
  `,
})
export class MyCredits {
  private readonly service = inject(CreditService);
  readonly credits = signal<Credit[] | null>(null);
  readonly error = signal('');
  readonly statusLabels = statusLabels;
  readonly channelLabels = channelLabels;

  constructor() {
    this.load();
  }

  load(): void {
    this.service.mine().subscribe({
      next: (list) => {
        this.credits.set(list);
        this.error.set('');
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }
}
