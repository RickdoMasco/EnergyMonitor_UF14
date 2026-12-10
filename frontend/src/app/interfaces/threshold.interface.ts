export type ThresholdScope = 'ALL' | 'BUILDING' | 'DEVICE';

export interface Threshold {
  id: number;
  quantity: string;
  scopeType: ThresholdScope;
  scopeId: number | null;
  minValue: number | null;
  maxValue: number | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

/** Corpo di creazione e modifica: `active` assente vale `true`. */
export interface SaveThreshold {
  quantity: string;
  scopeType: ThresholdScope;
  scopeId: number | null;
  minValue: number | null;
  maxValue: number | null;
  active?: boolean;
}
