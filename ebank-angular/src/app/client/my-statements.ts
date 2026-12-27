import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { accountLabel, BankService, monthLabel, Statement, StatementDetail, typeLabels } from '../core/bank.service';
import { errorMessage } from '../core/credit.service';

@Component({
  selector: 'app-my-statements',
  imports: [DatePipe, DecimalPipe],
  template: `
    <div class="heading">
      <h1>Mes relevés</h1>
      <button type="button" class="secondary" (click)="load()">Actualiser</button>
    </div>
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
    @if (statements(); as list) {
      @for (s of list; track s.id) {
        <article class="card">
          <div class="heading">
            <h2>{{ monthLabel(s.month) }} · {{ accountLabel(s.accountType) }}</h2>
            <span class="muted">Compte {{ s.accountId.slice(0, 8) }}</span>
          </div>
          <dl class="summary">
            <div><dt>Solde initial</dt><dd>{{ s.openingBalance | number: '1.2-2' }} DH</dd></div>
            <div><dt>Crédits</dt><dd>+{{ s.totalCredits | number: '1.2-2' }} DH</dd></div>
            <div><dt>Débits</dt><dd>−{{ s.totalDebits | number: '1.2-2' }} DH</dd></div>
            <div><dt>Solde final</dt><dd>{{ s.closingBalance | number: '1.2-2' }} DH</dd></div>
          </dl>
          <div class="actions">
            <button type="button" class="secondary" (click)="toggle(s)" [attr.aria-expanded]="openId() === s.id">
              {{ openId() === s.id ? 'Masquer les opérations' : 'Voir les ' + s.operationCount + ' opérations' }}
            </button>
            <button type="button" (click)="download(s)">Télécharger (CSV)</button>
          </div>
          @if (openId() === s.id) {
            @if (detail(); as d) {
              <table>
                <thead>
                  <tr><th scope="col">Date</th><th scope="col">Libellé</th>
                    <th scope="col" class="amount">Montant</th><th scope="col" class="amount">Solde</th></tr>
                </thead>
                <tbody>
                  @for (line of d.lines; track $index) {
                    <tr>
                      <td>{{ line.date | date: 'dd/MM' }}</td>
                      <td>{{ line.description || typeLabels[line.type] }}</td>
                      <td class="amount" [class.debit]="line.type === 'DEBIT'">
                        {{ line.type === 'DEBIT' ? '−' : '+' }}{{ line.amount | number: '1.2-2' }}
                      </td>
                      <td class="amount">{{ line.balanceAfter | number: '1.2-2' }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            } @else {
              <p class="muted">Chargement…</p>
            }
          }
        </article>
      } @empty {
        <section class="card"><p>Aucun relevé disponible pour l'instant. Ils sont produits au début de chaque mois.</p></section>
      }
    } @else if (!error()) {
      <p class="muted">Chargement…</p>
    }
  `,
})
export class MyStatements {
  private readonly bank = inject(BankService);
  readonly statements = signal<Statement[] | null>(null);
  readonly detail = signal<StatementDetail | null>(null);
  readonly openId = signal<number | null>(null);
  readonly error = signal('');
  readonly monthLabel = monthLabel;
  readonly accountLabel = accountLabel;
  readonly typeLabels = typeLabels;

  constructor() {
    this.load();
  }

  load(): void {
    this.bank.myStatements().subscribe({
      next: (list) => {
        this.statements.set(list);
        this.error.set('');
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  toggle(s: Statement): void {
    if (this.openId() === s.id) {
      this.openId.set(null);
      return;
    }
    this.openId.set(s.id);
    this.detail.set(null);
    this.bank.statement(s.id).subscribe({
      next: (d) => this.detail.set(d),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  download(s: Statement): void {
    this.bank.download(s).subscribe({ error: (e) => this.error.set(errorMessage(e)) });
  }
}
