import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { config } from '../config';

const creditsUrl = `${config.gatewayUrl}/CREDIT-SERVICE/credits`;

export type CreditStatus = 'EN_ATTENTE' | 'ACCEPTEE' | 'REFUSEE';

export interface Credit {
  reference: string;
  customerId: number;
  amount: number;
  durationMonths: number;
  channel: 'ANGULAR' | 'TELEGRAM';
  status: CreditStatus;
  createdAt: string;
  decidedAt: string | null;
  decisionReason: string | null;
}

export interface CreditStats {
  pending: number;
  accepted: number;
  refused: number;
  averageDecisionSeconds: number | null;
}

export const statusLabels: Record<CreditStatus, string> = {
  EN_ATTENTE: 'En attente',
  ACCEPTEE: 'Acceptée',
  REFUSEE: 'Refusée',
};

export const channelLabels = { ANGULAR: 'Site web', TELEGRAM: 'Telegram' };

@Injectable({ providedIn: 'root' })
export class CreditService {
  private readonly http = inject(HttpClient);

  submit(amount: number, durationMonths: number): Observable<Credit> {
    return this.http.post<Credit>(creditsUrl, { amount, durationMonths });
  }

  mine(): Observable<Credit[]> {
    return this.http.get<Credit[]>(`${creditsUrl}/mine`);
  }

  all(): Observable<Credit[]> {
    return this.http.get<Credit[]>(creditsUrl);
  }

  decide(reference: string, status: CreditStatus, reason: string): Observable<Credit> {
    return this.http.post<Credit>(`${creditsUrl}/${encodeURIComponent(reference)}/decision`, { status, reason });
  }

  stats(from: string, to: string): Observable<CreditStats> {
    const params: Record<string, string> = {};
    if (from) params['from'] = from;
    if (to) params['to'] = to;
    return this.http.get<CreditStats>(`${creditsUrl}/stats`, { params });
  }
}

export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0 || error.status >= 500) {
      return 'Le service est indisponible. Réessayez dans un instant.';
    }
    if (error.status === 403) return "Vous n'avez pas le droit d'effectuer cette action.";
    if (typeof error.error?.detail === 'string') return error.error.detail;
  }
  return 'Une erreur est survenue. Réessayez.';
}
