import { Routes } from '@angular/router';
import { MyCredits } from './client/my-credits';
import { MyStatements } from './client/my-statements';
import { NewCredit } from './client/new-credit';
import { TelegramLink } from './client/telegram-link';
import { Activity } from './conseiller/activity';
import { Assistant } from './conseiller/assistant';
import { Customers } from './conseiller/customers';
import { Dashboard } from './conseiller/dashboard';
import { Operations } from './conseiller/operations';
import { StatementsAdmin } from './conseiller/statements-admin';
import { roleGuard } from './core/role.guard';
import { Home } from './home';

export const routes: Routes = [
  { path: '', pathMatch: 'full', component: Home },
  { path: 'demandes', component: MyCredits, canActivate: [roleGuard('CLIENT')] },
  { path: 'nouvelle', component: NewCredit, canActivate: [roleGuard('CLIENT')] },
  { path: 'releves', component: MyStatements, canActivate: [roleGuard('CLIENT')] },
  { path: 'telegram', component: TelegramLink, canActivate: [roleGuard('CLIENT')] },
  { path: 'conseiller', component: Dashboard, canActivate: [roleGuard('CONSEILLER')] },
  { path: 'clients', component: Customers, canActivate: [roleGuard('CONSEILLER')] },
  { path: 'operations', component: Operations, canActivate: [roleGuard('CONSEILLER')] },
  { path: 'activite', component: Activity, canActivate: [roleGuard('CONSEILLER')] },
  { path: 'releves-mensuels', component: StatementsAdmin, canActivate: [roleGuard('CONSEILLER')] },
  { path: 'assistant', component: Assistant, canActivate: [roleGuard('CONSEILLER')] },
  { path: '**', redirectTo: '' },
];
