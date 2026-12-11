import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { AuditEntry, Building, DeviceGroup } from '../interfaces/building.interface';
import { Sensor } from '../interfaces/sensor.interface';
import { AuthorService } from '../shared/author.service';

@Injectable({ providedIn: 'root' })
export class BuildingsApiService {
  private readonly http = inject(HttpClient);
  private readonly author = inject(AuthorService);

  getBuildings(): Observable<Building[]> {
    return this.http.get<Building[]>('/api/buildings');
  }

  createBuilding(name: string, address: string): Observable<Building> {
    return this.http.post<Building>(
      '/api/buildings',
      { name, address },
      { headers: this.author.headers() },
    );
  }

  getGroups(): Observable<DeviceGroup[]> {
    return this.http.get<DeviceGroup[]>('/api/groups');
  }

  createGroup(name: string): Observable<DeviceGroup> {
    return this.http.post<DeviceGroup>('/api/groups', { name }, { headers: this.author.headers() });
  }

  getSimulators(): Observable<Sensor[]> {
    return this.http.get<Sensor[]>('/api/simulators');
  }

  assign(
    simulatorId: number,
    buildingId: number | null,
    groupId: number | null,
  ): Observable<Sensor> {
    return this.http.put<Sensor>(
      `/api/simulators/${simulatorId}/assignment`,
      { buildingId, groupId },
      { headers: this.author.headers() },
    );
  }

  changeFunctioning(simulatorId: number, functioning: boolean): Observable<Sensor> {
    return this.http.put<Sensor>(
      `/api/simulators/${simulatorId}/functioning`,
      { functioning },
      { headers: this.author.headers() },
    );
  }

  getAudit(): Observable<AuditEntry[]> {
    return this.http.get<AuditEntry[]>('/api/audit');
  }
}
