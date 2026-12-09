import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { SOURCE_STATUS_REFRESH_MS, SourceStatusPage } from './source-status';
import { SourceStatusApiService } from './source-status-api.service';
import { SourcesStatusReport } from '../interfaces/source-status.interface';

const REPORT: SourcesStatusReport = {
  checkedAt: '2026-12-03T10:00:00Z',
  offlineAfterSeconds: 300,
  online: 1,
  offline: 1,
  neverSeen: 1,
  disabled: 1,
  sources: [
    {
      simulatorId: 1,
      ipAddress: '10.0.0.1',
      macAddress: 'AA:BB:CC:00:00:01',
      buildingId: 7,
      groupId: null,
      status: 'ONLINE',
      lastContactAt: '2026-12-03T09:59:50Z',
      lastOutcome: 'REJECTED',
      lastOutcomeReason: 'valore fuori intervallo',
      secondsSinceLastContact: 10,
    },
    {
      simulatorId: 2,
      ipAddress: '10.0.0.2',
      macAddress: 'AA:BB:CC:00:00:02',
      buildingId: null,
      groupId: null,
      status: 'OFFLINE',
      lastContactAt: '2026-12-03T09:00:00Z',
      lastOutcome: 'ACCEPTED',
      lastOutcomeReason: null,
      secondsSinceLastContact: 3600,
    },
    {
      simulatorId: 3,
      ipAddress: '10.0.0.3',
      macAddress: 'AA:BB:CC:00:00:03',
      buildingId: null,
      groupId: null,
      status: 'NEVER_SEEN',
      lastContactAt: null,
      lastOutcome: null,
      lastOutcomeReason: null,
      secondsSinceLastContact: null,
    },
    {
      simulatorId: 4,
      ipAddress: '10.0.0.4',
      macAddress: 'AA:BB:CC:00:00:04',
      buildingId: null,
      groupId: null,
      status: 'DISABLED',
      lastContactAt: null,
      lastOutcome: null,
      lastOutcomeReason: null,
      secondsSinceLastContact: null,
    },
  ],
};

describe('SourceStatusPage', () => {
  let fixture: ComponentFixture<SourceStatusPage>;
  let api: Record<string, ReturnType<typeof vi.fn>>;

  beforeEach(async () => {
    vi.useFakeTimers();
    api = { getStatus: vi.fn().mockReturnValue(of(REPORT)) };
    await TestBed.configureTestingModule({
      imports: [SourceStatusPage],
      providers: [provideRouter([]), { provide: SourceStatusApiService, useValue: api }],
    }).compileComponents();
    fixture = TestBed.createComponent(SourceStatusPage);
    fixture.detectChanges();
  });

  afterEach(() => {
    fixture.destroy();
    vi.useRealTimers();
  });

  it('mostra i contatori e le sorgenti con il badge del loro stato', () => {
    const element: HTMLElement = fixture.nativeElement;
    const text = element.textContent ?? '';
    expect(text).toContain('se questa pagina risponde, il backend è attivo');
    expect(text).toContain('10.0.0.1');
    expect(text).toContain('valore fuori intervallo');
    expect(text).toContain('3600');

    const rows = element.querySelectorAll('tbody tr');
    expect(rows.length).toBe(4);
    const badges = Array.from(rows).map((row) => row.querySelector('.badge')!.className);
    expect(badges[0]).toContain('ok');
    expect(badges[1]).toContain('ko');
    expect(badges[2]).toContain('warn');
    expect(badges[3]).toContain('warn');
  });

  it('ricarica con il pulsante Aggiorna', () => {
    const button: HTMLButtonElement = fixture.nativeElement.querySelector('button');
    button.click();
    expect(api['getStatus']).toHaveBeenCalledTimes(2);
  });

  it('si aggiorna da solo e ferma il timer quando la pagina viene chiusa', () => {
    vi.advanceTimersByTime(SOURCE_STATUS_REFRESH_MS);
    expect(api['getStatus']).toHaveBeenCalledTimes(2);

    fixture.destroy();
    vi.advanceTimersByTime(SOURCE_STATUS_REFRESH_MS * 2);
    expect(api['getStatus']).toHaveBeenCalledTimes(2);
  });

  it('se il backend non risponde mostra un errore della piattaforma', () => {
    api['getStatus'].mockReturnValue(throwError(() => ({ error: null })));
    fixture.componentInstance.refresh();
    expect(fixture.componentInstance.error()).toContain('piattaforma');
  });
});
