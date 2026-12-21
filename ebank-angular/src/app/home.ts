import { Component, inject } from '@angular/core';
import { Router } from '@angular/router';
import { AuthService } from './core/auth.service';

/** Envoie chaque utilisateur vers l'espace qui correspond à son rôle. */
@Component({
  selector: 'app-home',
  template: `<p class="error">Votre compte n'a accès à aucun espace E-Bank.</p>`,
})
export class Home {
  constructor() {
    const auth = inject(AuthService);
    const router = inject(Router);
    if (auth.hasRole('CONSEILLER')) void router.navigate(['/conseiller'], { replaceUrl: true });
    else if (auth.hasRole('CLIENT')) void router.navigate(['/demandes'], { replaceUrl: true });
  }
}
