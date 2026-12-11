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

/** Fonte della spiegazione restituita da `GET /api/anomalies/{id}/explanation`. */
export type ExplanationSource = 'regole' | 'ai';

export interface AnomalyExplanation {
  anomalyId: number;
  text: string;
  source: ExplanationSource;
  model: string | null;
  generatedAt: string;
}
