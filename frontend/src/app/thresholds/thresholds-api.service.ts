import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Building } from '../interfaces/building.interface';
import { Sensor } from '../interfaces/sensor.interface';
import { SaveThreshold, Threshold } from '../interfaces/threshold.interface';
import { AuthorService } from '../shared/author.service';

@Injectable({ providedIn: 'root' })
export class ThresholdsApiService {
  private readonly http = inject(HttpClient);
  private readonly author = inject(AuthorService);

  getThresholds(): Observable<Threshold[]> {
    return this.http.get<Threshold[]>('/api/thresholds');
  }

  createThreshold(body: SaveThreshold): Observable<Threshold> {
    return this.http.post<Threshold>('/api/thresholds', body, { headers: this.author.headers() });
  }

  updateThreshold(id: number, body: SaveThreshold): Observable<Threshold> {
    return this.http.put<Threshold>(`/api/thresholds/${id}`, body, {
      headers: this.author.headers(),
    });
  }

  getBuildings(): Observable<Building[]> {
    return this.http.get<Building[]>('/api/buildings');
  }

  getSimulators(): Observable<Sensor[]> {
    return this.http.get<Sensor[]>('/api/simulators');
  }
}
