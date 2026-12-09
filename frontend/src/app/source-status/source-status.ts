import { Component, inject, OnDestroy, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { SourceStatusApiService } from './source-status-api.service';
import { SourceStatus, SourcesStatusReport } from '../interfaces/source-status.interface';

/** Intervallo dell'aggiornamento automatico della pagina. */
export const SOURCE_STATUS_REFRESH_MS = 30_000;
const MS_PER_SECOND = 1000;

const STATUS_BADGE: Record<SourceStatus, string> = {
  ONLINE: 'ok',
  OFFLINE: 'ko',
  NEVER_SEEN: 'warn',
  DISABLED: 'warn',
};

const STATUS_LABEL: Record<SourceStatus, string> = {
  ONLINE: 'online',
  OFFLINE: 'offline',
  NEVER_SEEN: 'mai visto',
  DISABLED: 'disattivato',
};

@Component({
  selector: 'energy-source-status',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './source-status.html',
  styleUrl: '../shared/management-page.css',
  styles: `
    .counters {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
      gap: 12px;
    }
    .counter {
      display: flex;
      flex-direction: column;
      gap: 4px;
    }
    .counter strong {
      font-size: 1.6rem;
    }
  `,
})
export class SourceStatusPage implements OnInit, OnDestroy {
  private readonly api = inject(SourceStatusApiService);
  private timer: ReturnType<typeof setInterval> | undefined;

  readonly report = signal<SourcesStatusReport | null>(null);
  readonly error = signal<string | null>(null);
  readonly refreshSeconds = SOURCE_STATUS_REFRESH_MS / MS_PER_SECOND;

  ngOnInit(): void {
    this.refresh();
    this.timer = setInterval(() => this.refresh(), SOURCE_STATUS_REFRESH_MS);
  }

  ngOnDestroy(): void {
    clearInterval(this.timer);
  }

  refresh(): void {
    this.api.getStatus().subscribe({
      next: (data) => {
        this.error.set(null);
        this.report.set(data);
      },
      error: (err: HttpErrorResponse) =>
        this.error.set(
          err.error?.errore ?? 'Il servizio API non risponde: il problema è della piattaforma.',
        ),
    });
  }

  badgeClass(status: SourceStatus): string {
    return STATUS_BADGE[status];
  }

  statusLabel(status: SourceStatus): string {
    return STATUS_LABEL[status];
  }
}
