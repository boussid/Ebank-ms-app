import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { config } from '../config';
import { errorMessage } from '../core/credit.service';

interface LinkStatus {
  linked: boolean;
  linkedAt: string | null;
}

interface LinkCode {
  code: string;
  expiresAt: string;
}

const url = `${config.gatewayUrl}/CREDIT-SERVICE/telegram`;

@Component({
  selector: 'app-telegram-link',
  imports: [DatePipe],
  template: `
    <h1>Telegram</h1>
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
    @if (status(); as s) {
      <section class="card">
        @if (s.linked) {
          <h2>Votre compte Telegram est associé</h2>
          <p class="muted">Depuis le {{ s.linkedAt | date: 'd MMMM y à HH:mm' }}</p>
          <p>Envoyez <strong>/credit</strong> au bot pour demander un crédit, ou <strong>/demandes</strong> pour suivre vos demandes.</p>
          <div class="actions"><button type="button" class="danger" (click)="unlink()">Dissocier Telegram</button></div>
        } @else if (code(); as c) {
          <h2>Envoyez ce message au bot E-Bank</h2>
          <p class="reference">/lier {{ c.code }}</p>
          <p class="muted">Ce code sert une seule fois et expire à {{ c.expiresAt | date: 'HH:mm' }}. Ne le donnez à personne.</p>
          <div class="actions">
            <button type="button" (click)="load()">J'ai envoyé le code</button>
            <button type="button" class="secondary" (click)="createCode()">Nouveau code</button>
          </div>
          @if (notYet()) {
            <p role="status">Le compte n'est pas encore associé. Envoyez le code au bot, puis réessayez.</p>
          }
        } @else {
          <h2>Associer votre compte Telegram</h2>
          <p>Vous pourrez demander un crédit et suivre vos demandes depuis Telegram.</p>
          <div class="actions"><button type="button" (click)="createCode()">Créer un code</button></div>
        }
      </section>
    }
  `,
})
export class TelegramLink {
  private readonly http = inject(HttpClient);
  readonly status = signal<LinkStatus | null>(null);
  readonly code = signal<LinkCode | null>(null);
  readonly notYet = signal(false);
  readonly error = signal('');

  constructor() {
    this.load();
  }

  load(): void {
    this.http.get<LinkStatus>(`${url}/link`).subscribe({
      next: (s) => {
        this.status.set(s);
        this.error.set('');
        this.notYet.set(!s.linked && this.code() !== null);
        if (s.linked) this.code.set(null);
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  createCode(): void {
    this.http.post<LinkCode>(`${url}/link-code`, null).subscribe({
      next: (c) => {
        this.code.set(c);
        this.notYet.set(false);
        this.error.set('');
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  unlink(): void {
    this.http.delete(`${url}/link`).subscribe({
      next: () => this.load(),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }
}
