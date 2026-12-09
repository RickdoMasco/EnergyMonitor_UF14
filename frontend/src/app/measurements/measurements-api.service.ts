import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Building, DeviceGroup } from '../interfaces/building.interface';
import {
  Measurement,
  MeasurementFilter,
  MeasurementScope,
} from '../interfaces/measurement.interface';
import { Sensor } from '../interfaces/sensor.interface';

@Injectable({ providedIn: 'root' })
export class MeasurementsApiService {
  private readonly http = inject(HttpClient);

  getHistory(filter: MeasurementFilter): Observable<Measurement[]> {
    return this.http.get<Measurement[]>('/api/measurements', { params: toParams(filter) });
  }

  getLatest(scope: MeasurementScope): Observable<Measurement[]> {
    return this.http.get<Measurement[]>('/api/measurements/latest', {
      params: toParams(scope),
    });
  }

  getSimulators(): Observable<Sensor[]> {
    return this.http.get<Sensor[]>('/api/simulators');
  }

  getBuildings(): Observable<Building[]> {
    return this.http.get<Building[]>('/api/buildings');
  }

  getGroups(): Observable<DeviceGroup[]> {
    return this.http.get<DeviceGroup[]>('/api/groups');
  }
}

/** Invia solo i filtri valorizzati. */
function toParams(filter: object): HttpParams {
  let params = new HttpParams();
  for (const [key, value] of Object.entries(filter)) {
    if (value !== null && value !== undefined && value !== '') {
      params = params.set(key, String(value));
    }
  }
  return params;
}
