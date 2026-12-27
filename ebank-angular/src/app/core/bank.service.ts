import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { config } from '../config';
import { AuthService } from './auth.service';

const ebankUrl = `${config.gatewayUrl}/EBANK-SERVICE`;
const analyticsUrl = `${config.gatewayUrl}/ANALYTICS-SERVICE`;
const statementsUrl = `${config.gatewayUrl}/STATEMENT-SERVICE/statements`;

export type OperationType = 'CREDIT' | 'DEBIT';

export interface Account {
  id: string;
  balance: number;
  type: string;
  customerId: number;
}

export interface Operation {
  id: number;
  accountId: string;
  type: OperationType;
  amount: number;
  balanceAfter: number;
  date: string;
  description: string | null;
}

export interface StatsLine {
  key: string;
  count: number;
  debitTotal: number;
  creditTotal: number;
}

export interface OperationStats {
  from: string | null;
  to: string | null;
  total: StatsLine;
  accounts: StatsLine[];
  days: StatsLine[];
}

export interface Statement {
  id: number;
  accountId: string;
  customerId: number;
  accountType: string;
  month: string;
  openingBalance: number;
  closingBalance: number;
  totalCredits: number;
  totalDebits: number;
  operationCount: number;
  generatedAt: string;
}

export interface StatementLine {
  date: string;
  type: OperationType;
  amount: number;
  balanceAfter: number;
  description: string | null;
}

export interface StatementDetail {
  statement: Statement;
  lines: StatementLine[];
}

export interface SimulationStatus {
  running: boolean;
  generated: number;
  stopsAt: string | null;
}

export interface JobResult {
  month: string;
  status: string;
  statements: number;
  created: number;
  updated: number;
}

export const typeLabels: Record<OperationType, string> = { CREDIT: 'Crédit', DEBIT: 'Débit' };

export function accountLabel(type: string): string {
  return type === 'SAVING-ACCOUNT' ? 'Épargne' : 'Courant';
}

/** « 2026-11 » devient « novembre 2026 ». */
export function monthLabel(month: string): string {
  const [year, m] = month.split('-').map(Number);
  return new Date(year, m - 1, 1).toLocaleDateString('fr-FR', { month: 'long', year: 'numeric' });
}

/** Mois précédent au format AAAA-MM : c'est le dernier mois complet. */
export function previousMonth(today = new Date()): string {
  const d = new Date(today.getFullYear(), today.getMonth() - 1, 1);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
}

@Injectable({ providedIn: 'root' })
export class BankService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);

  accounts(): Observable<Account[]> {
    return this.http.get<Account[]>(`${ebankUrl}/accounts`);
  }

  operations(accountId: string): Observable<Operation[]> {
    return this.http.get<Operation[]>(`${ebankUrl}/accounts/${encodeURIComponent(accountId)}/operations`);
  }

  record(accountId: string, type: OperationType, amount: number, description: string): Observable<Operation> {
    return this.http.post<Operation>(`${ebankUrl}/accounts/${encodeURIComponent(accountId)}/operations`, {
      type,
      amount,
      description: description || null,
    });
  }

  stats(from: string, to: string): Observable<OperationStats> {
    const params: Record<string, string> = {};
    if (from) params['from'] = from;
    if (to) params['to'] = to;
    return this.http.get<OperationStats>(`${analyticsUrl}/stats`, { params });
  }

  /**
   * Suit le flux SSE du service d'analyse. EventSource ne sait pas envoyer
   * d'en-tête Authorization : on lit donc le flux avec fetch. Chaque message
   * « update » (une opération vient d'être comptée) déclenche onUpdate.
   * Reconnexion automatique après une coupure. Renvoie la fonction d'arrêt.
   */
  followStats(onUpdate: () => void, onState: (live: boolean) => void): () => void {
    let stopped = false;
    let controller: AbortController | null = null;
    let retry: ReturnType<typeof setTimeout> | undefined;

    const connect = async () => {
      controller = new AbortController();
      try {
        const token = await this.auth.token();
        const response = await fetch(`${analyticsUrl}/stats/stream`, {
          headers: { Authorization: `Bearer ${token}`, Accept: 'text/event-stream' },
          signal: controller.signal,
        });
        if (!response.ok || !response.body) throw new Error(String(response.status));
        const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
        let buffer = '';
        for (;;) {
          const { value, done } = await reader.read();
          if (done) break;
          buffer += value;
          let end: number;
          while ((end = buffer.search(/\r?\n\r?\n/)) >= 0) {
            const block = buffer.slice(0, end);
            buffer = buffer.slice(end).replace(/^\r?\n\r?\n/, '');
            const event = /^event:\s*(.*)$/m.exec(block)?.[1]?.trim();
            if (event === 'ready') onState(true);
            if (event === 'update') onUpdate();
          }
        }
      } catch {
        // coupure réseau, service arrêté ou jeton refusé : on réessaie plus bas
      }
      if (!stopped) {
        onState(false);
        retry = setTimeout(connect, 5000);
      }
    };

    void connect();
    return () => {
      stopped = true;
      clearTimeout(retry);
      controller?.abort();
    };
  }

  simulation(): Observable<SimulationStatus> {
    return this.http.get<SimulationStatus>(`${ebankUrl}/simulation`);
  }

  setSimulation(running: boolean): Observable<SimulationStatus> {
    return this.http.post<SimulationStatus>(`${ebankUrl}/simulation/${running ? 'start' : 'stop'}`, null);
  }

  generateStatements(month: string): Observable<JobResult> {
    return this.http.post<JobResult>(`${statementsUrl}/generate`, null, { params: { month } });
  }

  statements(month: string): Observable<Statement[]> {
    return this.http.get<Statement[]>(statementsUrl, { params: { month } });
  }

  myStatements(): Observable<Statement[]> {
    return this.http.get<Statement[]>(`${statementsUrl}/mine`);
  }

  statement(id: number): Observable<StatementDetail> {
    return this.http.get<StatementDetail>(`${statementsUrl}/${id}`);
  }

  /** Télécharge le relevé en CSV (le jeton est ajouté par l'intercepteur). */
  download(statement: Statement): Observable<void> {
    return this.http.get(`${statementsUrl}/${statement.id}/download`, { responseType: 'blob' }).pipe(
      map((blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `releve-${statement.month}-${statement.accountId.slice(0, 8)}.csv`;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
      }),
    );
  }
}
