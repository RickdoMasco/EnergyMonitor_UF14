export interface Measurement {
  id: number;
  simulatorId: number;
  quantity: string;
  value: number;
  unit: string;
  measuredAt: string;
}

/** Filtri comuni a storico e ultimi valori; i campi nulli non filtrano. */
export interface MeasurementScope {
  simulatorId: number | null;
  buildingId: number | null;
  groupId: number | null;
}

export interface MeasurementFilter extends MeasurementScope {
  quantity: string | null;
  from: string | null;
  to: string | null;
}
