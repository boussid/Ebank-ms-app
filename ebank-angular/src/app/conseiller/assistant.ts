import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { config } from '../config';
import { errorMessage } from '../core/credit.service';

@Component({
  selector: 'app-assistant',
  imports: [FormsModule],
  template: `
    <h1>Assistant</h1>
    <p class="muted">Posez une question sur les clients ou leurs comptes. L'assistant peut se tromper : vérifiez les chiffres dans « Clients et comptes ».</p>
    @for (m of messages(); track $index) {
      <article class="card">
        <strong>{{ m.author }}</strong>
        <p class="message">{{ m.text }}</p>
      </article>
    }
    @if (waiting()) {
      <p role="status">L'assistant prépare sa réponse. Cela peut prendre une minute.</p>
    }
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
    <form (ngSubmit)="ask()">
      <label for="question">Votre question</label>
      <input id="question" name="question" autocomplete="off" [ngModel]="question()" (ngModelChange)="question.set($event)" />
      <div class="actions"><button type="submit" [disabled]="waiting() || !question().trim()">Envoyer</button></div>
    </form>
  `,
})
export class Assistant {
  private readonly http = inject(HttpClient);
  private readonly conversationId = Math.random().toString(36).slice(2);
  readonly question = signal('');
  readonly messages = signal<{ author: string; text: string }[]>([]);
  readonly waiting = signal(false);
  readonly error = signal('');

  ask(): void {
    const query = this.question().trim();
    if (!query || this.waiting()) return;
    this.messages.update((m) => [...m, { author: 'Vous', text: query }]);
    this.question.set('');
    this.error.set('');
    this.waiting.set(true);
    this.http
      .get(`${config.gatewayUrl}/EBANK-BOT/chat`, { params: { query, conversationId: this.conversationId }, responseType: 'text' })
      .subscribe({
        next: (text) => {
          this.messages.update((m) => [...m, { author: 'Assistant', text }]);
          this.waiting.set(false);
        },
        error: (e) => {
          this.error.set(errorMessage(e));
          this.waiting.set(false);
        },
      });
  }
}
