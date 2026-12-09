import { Component, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { BuildingsApiService } from './buildings-api.service';
import { AuthorService } from '../shared/author.service';
import { AuditEntry, Building, DeviceGroup } from '../interfaces/building.interface';
import { Sensor } from '../interfaces/sensor.interface';

/** Riga della tabella dispositivi, con l'assegnazione in modifica. */
interface DeviceRow {
  sensor: Sensor;
  buildingId: number | null;
  groupId: number | null;
}

@Component({
  selector: 'energy-buildings',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './buildings.html',
  styleUrl: '../shared/management-page.css',
})
export class Buildings implements OnInit {
  private readonly api = inject(BuildingsApiService);
  private readonly authorService = inject(AuthorService);

  readonly buildings = signal<Building[]>([]);
  readonly groups = signal<DeviceGroup[]>([]);
  readonly devices = signal<DeviceRow[]>([]);
  readonly audit = signal<AuditEntry[]>([]);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);

  author = this.authorService.author();
  newBuildingName = '';
  newBuildingAddress = '';
  newGroupName = '';

  ngOnInit(): void {
    this.loadAll();
  }

  loadAll(): void {
    this.api.getBuildings().subscribe({
      next: (data) => this.buildings.set(data),
      error: (err) => this.showError(err),
    });
    this.api.getGroups().subscribe({
      next: (data) => this.groups.set(data),
      error: (err) => this.showError(err),
    });
    this.api.getSimulators().subscribe({
      next: (data) =>
        this.devices.set(
          data.map((sensor) => ({
            sensor,
            buildingId: sensor.buildingId ?? null,
            groupId: sensor.groupId ?? null,
          })),
        ),
      error: (err) => this.showError(err),
    });
    this.api.getAudit().subscribe({
      next: (data) => this.audit.set(data),
      error: (err) => this.showError(err),
    });
  }

  saveAuthor(): void {
    this.authorService.setAuthor(this.author);
  }

  createBuilding(): void {
    this.saveAuthor();
    this.api.createBuilding(this.newBuildingName, this.newBuildingAddress).subscribe({
      next: (building) => {
        this.newBuildingName = '';
        this.newBuildingAddress = '';
        this.done(`Edificio "${building.name}" creato.`);
      },
      error: (err) => this.showError(err),
    });
  }

  createGroup(): void {
    this.saveAuthor();
    this.api.createGroup(this.newGroupName).subscribe({
      next: (group) => {
        this.newGroupName = '';
        this.done(`Gruppo "${group.name}" creato.`);
      },
      error: (err) => this.showError(err),
    });
  }

  saveAssignment(row: DeviceRow): void {
    this.saveAuthor();
    this.api.assign(row.sensor.id, row.buildingId, row.groupId).subscribe({
      next: () => this.done(`Assegnazione del dispositivo ${row.sensor.id} salvata.`),
      error: (err) => this.showError(err),
    });
  }

  toggleFunctioning(row: DeviceRow): void {
    this.saveAuthor();
    const next = !row.sensor.functioning;
    this.api.changeFunctioning(row.sensor.id, next).subscribe({
      next: () => this.done(`Dispositivo ${row.sensor.id} ${next ? 'attivato' : 'disattivato'}.`),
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
