import { Injectable } from '@angular/core';
import Keycloak from 'keycloak-js';
import { config } from '../config';

export type Role = 'CLIENT' | 'CONSEILLER';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly keycloak = new Keycloak(config.keycloak);

  /** Redirige vers la page de connexion Keycloak si personne n'est connecté. */
  init(): Promise<boolean> {
    return this.keycloak.init({ onLoad: 'login-required', pkceMethod: 'S256', checkLoginIframe: false });
  }

  /** Sert à adapter l'affichage. Les droits réels sont contrôlés par credit-service. */
  hasRole(role: Role): boolean {
    return this.keycloak.hasRealmRole(role);
  }

  get name(): string {
    return this.keycloak.tokenParsed?.['name'] ?? this.keycloak.tokenParsed?.['preferred_username'] ?? '';
  }

  /** Renvoie un jeton valide, renouvelé s'il expire dans moins de 30 secondes. */
  async token(): Promise<string> {
    try {
      await this.keycloak.updateToken(30);
    } catch {
      await this.keycloak.login();
    }
    return this.keycloak.token ?? '';
  }

  logout(): void {
    void this.keycloak.logout({ redirectUri: window.location.origin + '/' });
  }
}
