import { DecimalPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { forkJoin } from 'rxjs';
import { config } from '../config';
import { errorMessage } from '../core/credit.service';

interface Customer {
  id: number;
  name: string;
  email: string;
}

interface Account {
  id: string;
  balance: number;
  type: string;
  customerId: number;
}

@Component({
  selector: 'app-customers',
  imports: [DecimalPipe],
  template: `
    <h1>Clients et comptes</h1>
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
    @for (customer of customers(); track customer.id) {
      <article class="card">
        <h2>{{ customer.name }}</h2>
        <p class="muted">Client n° {{ customer.id }}, {{ customer.email }}</p>
        <table>
          <thead>
            <tr><th scope="col">Compte</th><th scope="col">Type</th><th scope="col" class="amount">Solde</th></tr>
          </thead>
          <tbody>
            @for (account of customer.accounts; track account.id) {
              <tr>
                <td>{{ account.id }}</td>
                <td>{{ account.type === 'SAVING-ACCOUNT' ? 'Épargne' : 'Courant' }}</td>
                <td class="amount">{{ account.balance | number: '1.2-2' }} DH</td>
              </tr>
            }
          </tbody>
        </table>
      </article>
    }
  `,
})
export class Customers {
  readonly customers = signal<(Customer & { accounts: Account[] })[]>([]);
  readonly error = signal('');

  constructor() {
    const http = inject(HttpClient);
    forkJoin({
      customers: http.get<Customer[]>(`${config.gatewayUrl}/CUSTOMER-SERVICE/customers`),
      accounts: http.get<Account[]>(`${config.gatewayUrl}/EBANK-SERVICE/accounts`),
    }).subscribe({
      next: ({ customers, accounts }) =>
        this.customers.set(customers.map((c) => ({ ...c, accounts: accounts.filter((a) => a.customerId === c.id) }))),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }
}
