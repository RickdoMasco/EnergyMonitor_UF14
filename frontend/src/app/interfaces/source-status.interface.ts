import { IngestionOutcome } from './sensor.interface';

export type SourceStatus = 'ONLINE' | 'OFFLINE' | 'NEVER_SEEN' | 'DISABLED';

export interface SourceState {
  simulatorId: number;
  ipAddress: string;
  macAddress: string;
  buildingId: number | null;
  groupId: number | null;
  status: SourceStatus;
  lastContactAt: string | null;
  lastOutcome: IngestionOutcome | null;
  lastOutcomeReason: string | null;
  secondsSinceLastContact: number | null;
}

export interface SourcesStatusReport {
  checkedAt: string;
  offlineAfterSeconds: number;
  online: number;
  offline: number;
  neverSeen: number;
  disabled: number;
  sources: SourceState[];
}
