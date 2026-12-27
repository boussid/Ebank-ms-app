import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Account, accountLabel, BankService, Operation, OperationType, typeLabels } from '../core/bank.service';
import { errorMessage } from '../core/credit.service';

@Component({
  selector: 'app-operations',
  imports: [DatePipe, DecimalPipe, FormsModule],
  template: `
    <h1>Opérations</h1>
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
    <label for="account">Compte</label>
    <select id="account" [ngModel]="accountId()" (ngModelChange)="select($event)">
      <option value="" disabled>Choisir un compte</option>
      @for (account of accounts(); track account.id) {
        <option [value]="account.id">
          Client n° {{ account.customerId }} · {{ accountLabel(account.type) }} · {{ account.id.slice(0, 8) }}
        </option>
      }
    </select>

    @if (account(); as a) {
      <dl class="stats">
        <div><dt>Solde actuel</dt><dd>{{ a.balance | number: '1.2-2' }} DH</dd></div>
        <div><dt>Type</dt><dd>{{ accountLabel(a.type) }}</dd></div>
        <div><dt>Client</dt><dd>n° {{ a.customerId }}</dd></div>
      </dl>

      <form class="card" (ngSubmit)="submit()">
        <h2>Nouvelle opération</h2>
        <fieldset>
          <legend>Type</legend>
          <label class="inline"><input type="radio" name="type" value="CREDIT" [ngModel]="type()" (ngModelChange)="type.set($event)" /> Crédit (dépôt)</label>
          <label class="inline"><input type="radio" name="type" value="DEBIT" [ngModel]="type()" (ngModelChange)="type.set($event)" /> Débit (retrait)</label>
        </fieldset>
        <label for="amount">Montant (DH)</label>
        <input id="amount" name="amount" type="number" min="0.01" max="1000000" step="0.01" required
               [ngModel]="amount()" (ngModelChange)="amount.set($event)" />
        <label for="description">Libellé (facultatif)</label>
        <input id="description" name="description" maxlength="140" [ngModel]="description()" (ngModelChange)="description.set($event)" />
        @if (formError()) {
          <p class="error" role="alert">{{ formError() }}</p>
        }
        @if (done()) {
          <p class="ok" role="status">{{ done() }}</p>
        }
        <div class="actions">
          <button type="submit" [disabled]="sending() || !(amount() > 0)">Enregistrer</button>
        </div>
      </form>

      <h2>Historique</h2>
      <table>
        <thead>
          <tr>
            <th scope="col">Date</th><th scope="col">Libellé</th><th scope="col">Type</th>
            <th scope="col" class="amount">Montant</th><th scope="col" class="amount">Solde après</th>
          </tr>
        </thead>
        <tbody>
          @for (op of history(); track op.id) {
            <tr>
              <td>{{ op.date | date: 'dd/MM/y HH:mm' }}</td>
              <td>{{ op.description || '–' }}</td>
              <td>{{ typeLabels[op.type] }}</td>
              <td class="amount" [class.debit]="op.type === 'DEBIT'">{{ op.type === 'DEBIT' ? '−' : '+' }}{{ op.amount | number: '1.2-2' }}</td>
              <td class="amount">{{ op.balanceAfter | number: '1.2-2' }}</td>
            </tr>
          } @empty {
            <tr><td colspan="5" class="muted">Aucune opération sur ce compte.</td></tr>
          }
        </tbody>
      </table>
    }
  `,
})
export class Operations {
  private readonly bank = inject(BankService);
  readonly accounts = signal<Account[]>([]);
  readonly accountId = signal('');
  readonly history = signal<Operation[]>([]);
  readonly type = signal<OperationType>('CREDIT');
  readonly amount = signal<number>(0);
  readonly description = signal('');
  readonly error = signal('');
  readonly formError = signal('');
  readonly done = signal('');
  readonly sending = signal(false);
  readonly typeLabels = typeLabels;
  readonly accountLabel = accountLabel;
  readonly account = computed(() => this.accounts().find((a) => a.id === this.accountId()));

  constructor() {
    this.loadAccounts();
  }

  private loadAccounts(): void {
    this.bank.accounts().subscribe({
      next: (list) => this.accounts.set([...list].sort((a, b) => a.customerId - b.customerId || a.type.localeCompare(b.type))),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  select(id: string): void {
    this.accountId.set(id);
    this.done.set('');
    this.formError.set('');
    this.bank.operations(id).subscribe({
      next: (ops) => this.history.set(ops),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  submit(): void {
    const id = this.accountId();
    this.sending.set(true);
    this.formError.set('');
    this.done.set('');
    this.bank.record(id, this.type(), Number(this.amount()), this.description().trim()).subscribe({
      next: (op) => {
        this.sending.set(false);
        this.amount.set(0);
        this.description.set('');
        this.done.set(`${typeLabels[op.type]} de ${op.amount} DH enregistré. Nouveau solde : ${op.balanceAfter} DH.`);
        this.history.update((list) => [op, ...list]);
        this.accounts.update((list) => list.map((a) => (a.id === id ? { ...a, balance: op.balanceAfter } : a)));
      },
      error: (e) => {
        this.sending.set(false);
        this.formError.set(errorMessage(e));
      },
    });
  }
}
