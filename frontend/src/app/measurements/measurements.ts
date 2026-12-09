import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { MeasurementsApiService } from './measurements-api.service';
import { Building, DeviceGroup } from '../interfaces/building.interface';
import {
  Measurement,
  MeasurementFilter,
  MeasurementScope,
} from '../interfaces/measurement.interface';
import { Sensor } from '../interfaces/sensor.interface';
import { TREND_MIN_WIDTH_PERCENT } from '../shared/ui.constants';

/** Grandezze inviate dai simulatori, con la loro etichetta. */
export const KNOWN_QUANTITIES = [
  { name: 'energy_consumption', label: 'Consumo energetico (kWh)' },
  { name: 'power', label: 'Potenza (kW)' },
  { name: 'temperature', label: 'Temperatura (Cel)' },
  { name: 'humidity', label: 'Umidità (%)' },
];

/** Numero massimo di barre mostrate nell'andamento: le misure più recenti. */
export const TREND_MAX_POINTS = 30;

const API_UNAVAILABLE_MESSAGE = 'Il servizio API non risponde. Riprova più tardi.';

@Component({
  selector: 'energy-measurements',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './measurements.html',
  styleUrls: ['../shared/management-page.css', './measurements.css'],
})
export class Measurements implements OnInit {
  private readonly api = inject(MeasurementsApiService);

  readonly quantities = KNOWN_QUANTITIES;
  readonly simulators = signal<Sensor[]>([]);
  readonly buildings = signal<Building[]>([]);
  readonly groups = signal<DeviceGroup[]>([]);
  readonly history = signal<Measurement[]>([]);
  readonly latest = signal<Measurement[]>([]);
  readonly error = signal<string | null>(null);
  readonly searched = signal(false);
  /** Grandezza usata nell'ultima ricerca: l'andamento ha senso solo per una grandezza. */
  readonly trendQuantity = signal<string | null>(null);

  simulatorId: number | null = null;
  buildingId: number | null = null;
  groupId: number | null = null;
  quantity: string | null = null;
  from = '';
  to = '';

  readonly trend = computed(() =>
    this.trendQuantity() ? this.history().slice(-TREND_MAX_POINTS) : [],
  );

  private readonly maxTrendValue = computed(() =>
    Math.max(...this.trend().map((point) => Math.abs(point.value)), 1),
  );

  ngOnInit(): void {
    this.api.getSimulators().subscribe({
      next: (data) => this.simulators.set(data),
      error: (err) => this.showError(err),
    });
    this.api.getBuildings().subscribe({
      next: (data) => this.buildings.set(data),
      error: (err) => this.showError(err),
    });
    this.api.getGroups().subscribe({
      next: (data) => this.groups.set(data),
      error: (err) => this.showError(err),
    });
    this.search();
  }

  search(): void {
    const scope: MeasurementScope = {
      simulatorId: this.simulatorId,
      buildingId: this.buildingId,
      groupId: this.groupId,
    };
    const filter: MeasurementFilter = {
      ...scope,
      quantity: this.quantity,
      from: toIso(this.from),
      to: toIso(this.to),
    };
    this.error.set(null);
    this.api.getHistory(filter).subscribe({
      next: (data) => {
        this.history.set(data);
        this.trendQuantity.set(this.quantity);
        this.searched.set(true);
      },
      error: (err) => {
        this.history.set([]);
        this.showError(err);
      },
    });
    this.api.getLatest(scope).subscribe({
      next: (data) => this.latest.set(data),
      error: (err) => {
        this.latest.set([]);
        this.showError(err);
      },
    });
  }

  trendWidth(value: number): string {
    return `${Math.max((Math.abs(value) / this.maxTrendValue()) * 100, TREND_MIN_WIDTH_PERCENT)}%`;
  }

  simulatorLabel(id: number): string {
    const simulator = this.simulators().find((item) => item.id === id);
    return simulator ? `#${id} (${simulator.ipAddress})` : `#${id}`;
  }

  quantityLabel(name: string | null): string {
    return this.quantities.find((item) => item.name === name)?.label ?? name ?? '';
  }

  private showError(err: HttpErrorResponse): void {
    this.error.set(err.error?.errore ?? API_UNAVAILABLE_MESSAGE);
  }
}

/** Converte il valore di un input datetime-local (ora locale) in ISO 8601 UTC. */
function toIso(localValue: string): string | null {
  return localValue ? new Date(localValue).toISOString() : null;
}
