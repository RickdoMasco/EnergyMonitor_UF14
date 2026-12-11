export interface Building {
  id: number;
  name: string;
  address: string | null;
}

export interface DeviceGroup {
  id: number;
  name: string;
}

export interface AuditEntry {
  id: number;
  occurredAt: string;
  author: string;
  action: string;
  entityType: string;
  entityId: number | null;
  previousValue: string | null;
  newValue: string | null;
}
