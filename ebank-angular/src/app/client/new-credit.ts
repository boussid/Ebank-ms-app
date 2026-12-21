import { DecimalPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Credit, CreditService, errorMessage } from '../core/credit.service';

@Component({
  selector: 'app-new-credit',
  imports: [ReactiveFormsModule, DecimalPipe, RouterLink],
  template: `
    <h1>Demander un crédit</h1>
    @if (created(); as credit) {
      <section class="card" role="status">
        <h2>Votre demande est enregistrée</h2>
        <p>Référence de votre demande :</p>
        <p class="reference">{{ credit.reference }}</p>
        <p>Un conseiller va l'étudier. Elle est pour l'instant en attente.</p>
        <a class="button" routerLink="/demandes">Voir mes demandes</a>
      </section>
    } @else if (confirming()) {
      <section class="card">
        <h2>Vérifiez avant d'envoyer</h2>
        <dl>
          <dt>Montant</dt>
          <dd>{{ form.value.amount | number }} DH</dd>
          <dt>Durée</dt>
          <dd>{{ form.value.durationMonths }} mois</dd>
        </dl>
        @if (error()) {
          <p class="error" role="alert">{{ error() }}</p>
        }
        <div class="actions">
          <button type="button" (click)="submit()" [disabled]="sending()">Confirmer la demande</button>
          <button type="button" class="secondary" (click)="confirming.set(false)" [disabled]="sending()">Modifier</button>
        </div>
      </section>
    } @else {
      <form class="card" [formGroup]="form" (ngSubmit)="review()">
        <label for="amount">Montant (DH)</label>
        <input id="amount" type="number" formControlName="amount" min="1000" max="1000000" step="0.01" />
        @if (form.controls.amount.touched && form.controls.amount.invalid) {
          <p class="error" role="alert">Entrez un montant entre 1 000 et 1 000 000 DH, avec deux décimales au plus.</p>
        }
        <label for="duration">Durée (mois)</label>
        <input id="duration" type="number" formControlName="durationMonths" min="6" max="360" step="1" />
        @if (form.controls.durationMonths.touched && form.controls.durationMonths.invalid) {
          <p class="error" role="alert">Entrez une durée entre 6 et 360 mois.</p>
        }
        <div class="actions"><button type="submit">Continuer</button></div>
      </form>
    }
  `,
})
export class NewCredit {
  private readonly credits = inject(CreditService);
  // Mêmes limites que credit-service, qui les vérifie de nouveau
  readonly form = inject(FormBuilder).group({
    amount: [null as number | null, [Validators.required, Validators.min(1000), Validators.max(1000000), Validators.pattern(/^\d+(\.\d{1,2})?$/)]],
    durationMonths: [null as number | null, [Validators.required, Validators.min(6), Validators.max(360), Validators.pattern(/^\d+$/)]],
  });
  readonly confirming = signal(false);
  readonly sending = signal(false);
  readonly error = signal('');
  readonly created = signal<Credit | null>(null);

  review(): void {
    this.form.markAllAsTouched();
    this.error.set('');
    if (this.form.valid) this.confirming.set(true);
  }

  submit(): void {
    const { amount, durationMonths } = this.form.getRawValue();
    this.sending.set(true);
    this.error.set('');
    this.credits.submit(amount!, durationMonths!).subscribe({
      next: (credit) => this.created.set(credit),
      error: (e) => {
        this.error.set(errorMessage(e));
        this.sending.set(false);
      },
    });
  }
}
