import { Injectable, signal } from '@angular/core';
import { HttpHeaders } from '@angular/common/http';

/** Header letto dal backend per registrare chi ha fatto una modifica (audit). */
export const AUTHOR_HEADER = 'X-Autore';
const STORAGE_KEY = 'energy-monitor-autore';

/**
 * Nome di chi sta usando l'applicazione, inviato nelle modifiche per l'audit.
 * Temporaneo: con l'RBAC l'autore sarà preso dal token dell'utente autenticato.
 */
@Injectable({ providedIn: 'root' })
export class AuthorService {
  readonly author = signal(this.readStored());

  setAuthor(value: string): void {
    const trimmed = value.trim();
    this.author.set(trimmed);
    try {
      localStorage.setItem(STORAGE_KEY, trimmed);
    } catch {
      // localStorage non disponibile (es. navigazione privata): il nome resta solo in memoria
    }
  }

  headers(): HttpHeaders {
    const author = this.author();
    return author ? new HttpHeaders({ [AUTHOR_HEADER]: author }) : new HttpHeaders();
  }

  private readStored(): string {
    try {
      return localStorage.getItem(STORAGE_KEY) ?? '';
    } catch {
      return '';
    }
  }
}
