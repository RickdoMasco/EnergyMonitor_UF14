import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { SourcesStatusReport } from '../interfaces/source-status.interface';

@Injectable({ providedIn: 'root' })
export class SourceStatusApiService {
  private readonly http = inject(HttpClient);

  getStatus(): Observable<SourcesStatusReport> {
    return this.http.get<SourcesStatusReport>('/api/sources/status');
  }
}
