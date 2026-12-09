export type AnomalyType = 'BELOW_MIN' | 'ABOVE_MAX';

/** Filtro per stato accettato da `GET /api/anomalies`. */
export type AnomalyStatus = 'open' | 'acknowledged' | 'all';

export interface Anomaly {
  id: number;
  measurementId: number;
  simulatorId: number;
  buildingId: number | null;
  thresholdId: number;
  quantity: string;
  measuredValue: number;
  unit: string;
  limitValue: number;
  type: AnomalyType;
  occurredAt: string;
  createdAt: string;
  acknowledged: boolean;
  acknowledgedBy: string | null;
  acknowledgedAt: string | null;
}
