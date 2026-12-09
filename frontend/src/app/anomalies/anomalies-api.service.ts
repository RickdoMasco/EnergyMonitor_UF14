import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Anomaly, AnomalyStatus } from '../interfaces/anomaly.interface';
import { AuthorService } from '../shared/author.service';

@Injectable({ providedIn: 'root' })
export class AnomaliesApiService {
  private readonly http = inject(HttpClient);
  private readonly author = inject(AuthorService);

  getAnomalies(status: AnomalyStatus): Observable<Anomaly[]> {
    return this.http.get<Anomaly[]>('/api/anomalies', { params: { status } });
  }

  acknowledge(id: number): Observable<Anomaly> {
    return this.http.post<Anomaly>(`/api/anomalies/${id}/acknowledgement`, null, {
      headers: this.author.headers(),
    });
  }
}
