import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './core/auth.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <header>
      <span class="brand">E-Bank</span>
      <nav>
        @if (auth.hasRole('CLIENT')) {
          <a routerLink="/demandes" routerLinkActive="active">Mes demandes</a>
          <a routerLink="/nouvelle" routerLinkActive="active">Demander un crédit</a>
          <a routerLink="/releves" routerLinkActive="active">Mes relevés</a>
          <a routerLink="/telegram" routerLinkActive="active">Telegram</a>
        }
        @if (auth.hasRole('CONSEILLER')) {
          <a routerLink="/conseiller" routerLinkActive="active">Crédits</a>
          <a routerLink="/clients" routerLinkActive="active">Clients et comptes</a>
          <a routerLink="/operations" routerLinkActive="active">Opérations</a>
          <a routerLink="/activite" routerLinkActive="active">Activité</a>
          <a routerLink="/releves-mensuels" routerLinkActive="active">Relevés</a>
          <a routerLink="/assistant" routerLinkActive="active">Assistant</a>
        }
      </nav>
      <span class="user">{{ auth.name }}</span>
      <button type="button" class="secondary" (click)="auth.logout()">Se déconnecter</button>
    </header>
    <main><router-outlet /></main>
  `,
})
export class App {
  readonly auth = inject(AuthService);
}
