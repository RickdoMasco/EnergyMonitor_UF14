import { Component, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { AnomaliesApiService } from './anomalies-api.service';
import { AuthorService } from '../shared/author.service';
import { Anomaly, AnomalyStatus, AnomalyType } from '../interfaces/anomaly.interface';

const TYPE_LABELS: Record<AnomalyType, string> = {
  ABOVE_MAX: 'sopra il massimo',
  BELOW_MIN: 'sotto il minimo',
};

@Component({
  selector: 'energy-anomalies',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './anomalies.html',
  styleUrl: '../shared/management-page.css',
})
export class Anomalies implements OnInit {
  private readonly api = inject(AnomaliesApiService);
  readonly authorService = inject(AuthorService);

  readonly statusOptions: { value: AnomalyStatus; label: string }[] = [
    { value: 'open', label: 'Da gestire' },
    { value: 'acknowledged', label: 'Prese in visione' },
    { value: 'all', label: 'Tutte' },
  ];

  readonly anomalies = signal<Anomaly[]>([]);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);

  author = this.authorService.author();
  status: AnomalyStatus = 'open';

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.getAnomalies(this.status).subscribe({
      next: (data) => this.anomalies.set(data),
      error: (err) => this.showError(err),
    });
  }

  saveAuthor(): void {
    this.authorService.setAuthor(this.author);
  }

  acknowledge(anomaly: Anomaly): void {
    this.saveAuthor();
    this.api.acknowledge(anomaly.id).subscribe({
      next: () => {
        this.error.set(null);
        this.success.set(`Anomalia ${anomaly.id} presa in visione.`);
        this.load();
      },
      error: (err) => this.showError(err),
    });
  }

  typeLabel(type: AnomalyType): string {
    return TYPE_LABELS[type];
  }

  private showError(err: HttpErrorResponse): void {
    this.success.set(null);
    this.error.set(err.error?.errore ?? 'Il servizio API non risponde. Riprova più tardi.');
  }
}
