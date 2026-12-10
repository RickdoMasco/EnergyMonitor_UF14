import { Component, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { ThresholdsApiService } from './thresholds-api.service';
import { AuthorService } from '../shared/author.service';
import { Building } from '../interfaces/building.interface';
import { Sensor } from '../interfaces/sensor.interface';
import { SaveThreshold, Threshold, ThresholdScope } from '../interfaces/threshold.interface';

/** Grandezze inviate dal simulatore, con l'unità usata nelle misure. */
export const KNOWN_QUANTITIES = [
  { name: 'energy_consumption', label: 'Consumo energetico (kWh)' },
  { name: 'power', label: 'Potenza (kW)' },
  { name: 'temperature', label: 'Temperatura (°C)' },
  { name: 'humidity', label: 'Umidità (%)' },
];

export const SCOPE_OPTIONS: { value: ThresholdScope; label: string }[] = [
  { value: 'ALL', label: 'Tutti i dispositivi' },
  { value: 'BUILDING', label: 'Edificio' },
  { value: 'DEVICE', label: 'Dispositivo' },
];

/** Riga della tabella soglie, con i limiti in modifica. */
interface ThresholdRow {
  threshold: Threshold;
  minValue: number | null;
  maxValue: number | null;
}

@Component({
  selector: 'energy-thresholds',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './thresholds.html',
  styleUrl: '../shared/management-page.css',
})
export class Thresholds implements OnInit {
  private readonly api = inject(ThresholdsApiService);
  readonly authorService = inject(AuthorService);

  readonly quantities = KNOWN_QUANTITIES;
  readonly scopes = SCOPE_OPTIONS;

  readonly rows = signal<ThresholdRow[]>([]);
  readonly buildings = signal<Building[]>([]);
  readonly devices = signal<Sensor[]>([]);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);

  author = this.authorService.author();
  newQuantity = KNOWN_QUANTITIES[0].name;
  newScopeType: ThresholdScope = 'ALL';
  newScopeId: number | null = null;
  newMinValue: number | null = null;
  newMaxValue: number | null = null;

  ngOnInit(): void {
    this.loadAll();
  }

  loadAll(): void {
    this.api.getThresholds().subscribe({
      next: (data) =>
        this.rows.set(
          data.map((threshold) => ({
            threshold,
            minValue: threshold.minValue,
            maxValue: threshold.maxValue,
          })),
        ),
      error: (err) => this.showError(err),
    });
    this.api.getBuildings().subscribe({
      next: (data) => this.buildings.set(data),
      error: (err) => this.showError(err),
    });
    this.api.getSimulators().subscribe({
      next: (data) => this.devices.set(data),
      error: (err) => this.showError(err),
    });
  }

  saveAuthor(): void {
    this.authorService.setAuthor(this.author);
  }

  changeScopeType(): void {
    this.newScopeId = null;
  }

  createThreshold(): void {
    this.saveAuthor();
    const body: SaveThreshold = {
      quantity: this.newQuantity,
      scopeType: this.newScopeType,
      scopeId: this.newScopeType === 'ALL' ? null : this.newScopeId,
      minValue: this.newMinValue,
      maxValue: this.newMaxValue,
    };
    this.api.createThreshold(body).subscribe({
      next: (threshold) => {
        this.newMinValue = null;
        this.newMaxValue = null;
        this.done(`Soglia su "${threshold.quantity}" creata.`);
      },
      error: (err) => this.showError(err),
    });
  }

  saveLimits(row: ThresholdRow): void {
    this.update(
      row.threshold,
      row.minValue,
      row.maxValue,
      row.threshold.active,
      `Limiti della soglia ${row.threshold.id} salvati.`,
    );
  }

  /** Cambia solo lo stato: invia i limiti già salvati, non quelli modificati nella riga. */
  toggleActive(row: ThresholdRow): void {
    const { threshold } = row;
    const next = !threshold.active;
    this.update(
      threshold,
      threshold.minValue,
      threshold.maxValue,
      next,
      `Soglia ${threshold.id} ${next ? 'attivata' : 'disattivata'}.`,
    );
  }

  scopeLabel(threshold: Threshold): string {
    if (threshold.scopeType === 'BUILDING') {
      const name = this.buildings().find((building) => building.id === threshold.scopeId)?.name;
      return `Edificio ${name ?? threshold.scopeId}`;
    }
    if (threshold.scopeType === 'DEVICE') {
      const ip = this.devices().find((device) => device.id === threshold.scopeId)?.ipAddress;
      return `Dispositivo ${ip ?? threshold.scopeId}`;
    }
    return 'Tutti i dispositivi';
  }

  private update(
    threshold: Threshold,
    minValue: number | null,
    maxValue: number | null,
    active: boolean,
    message: string,
  ): void {
    this.saveAuthor();
    const body: SaveThreshold = {
      quantity: threshold.quantity,
      scopeType: threshold.scopeType,
      scopeId: threshold.scopeId,
      minValue,
      maxValue,
      active,
    };
    this.api.updateThreshold(threshold.id, body).subscribe({
      next: () => this.done(message),
      error: (err) => this.showError(err),
    });
  }

  private done(message: string): void {
    this.error.set(null);
    this.success.set(message);
    this.loadAll();
  }

  private showError(err: HttpErrorResponse): void {
    this.success.set(null);
    this.error.set(err.error?.errore ?? 'Il servizio API non risponde. Riprova più tardi.');
  }
}
