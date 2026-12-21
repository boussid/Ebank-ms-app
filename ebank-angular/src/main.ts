import { bootstrapApplication } from '@angular/platform-browser';
import { App } from './app/app';
import { appConfig } from './app/app.config';

bootstrapApplication(App, appConfig).catch((err) => {
  console.error(err);
  document.body.textContent = 'Connexion impossible : vérifiez que Keycloak est démarré sur http://localhost:8180.';
});
