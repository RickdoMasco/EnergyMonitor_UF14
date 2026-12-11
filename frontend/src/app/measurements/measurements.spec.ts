import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { Measurements } from './measurements';
import { MeasurementsApiService } from './measurements-api.service';

const HISTORY = [
  {
    id: 1,
    simulatorId: 5,
    quantity: 'power',
    value: 1.5,
    unit: 'kW',
    measuredAt: '2026-01-10T08:00:00Z',
  },
  {
    id: 2,
    simulatorId: 5,
    quantity: 'power',
    value: 3,
    unit: 'kW',
    measuredAt: '2026-01-10T09:00:00Z',
  },
];

describe('Measurements', () => {
  let fixture: ComponentFixture<Measurements>;
  let api: Record<string, ReturnType<typeof vi.fn>>;

  beforeEach(async () => {
    api = {
      getSimulators: vi.fn().mockReturnValue(
        of([
          {
            id: 5,
            ipAddress: '10.0.0.5',
            macAddress: 'AA:BB:CC:DD:EE:05',
            functioning: true,
            lastContactAt: null,
            lastOutcome: null,
            lastOutcomeReason: null,
          },
        ]),
      ),
      getBuildings: vi.fn().mockReturnValue(of([{ id: 1, name: 'Sede nord', address: null }])),
      getGroups: vi.fn().mockReturnValue(of([{ id: 2, name: 'Climatizzazione' }])),
      getHistory: vi.fn().mockReturnValue(of(HISTORY)),
      getLatest: vi.fn().mockReturnValue(of([HISTORY[1]])),
    };
    await TestBed.configureTestingModule({
      imports: [Measurements],
      providers: [provideRouter([]), { provide: MeasurementsApiService, useValue: api }],
    }).compileComponents();
    fixture = TestBed.createComponent(Measurements);
    fixture.detectChanges();
  });

  it('mostra storico, numero di risultati e ultimi valori al caricamento', () => {
    const text = fixture.nativeElement.textContent;
    expect(text).toContain('2 misure trovate');
    expect(text).toContain('#5 (10.0.0.5)');
    expect(text).toContain('Sede nord');
    expect(fixture.componentInstance.latest().length).toBe(1);
  });

  it('invia i filtri convertendo le date in ISO e applica il perimetro agli ultimi valori', () => {
    const component = fixture.componentInstance;
    component.simulatorId = 5;
    component.buildingId = 1;
    component.groupId = 2;
    component.quantity = 'power';
    component.from = '2026-01-10T08:00';
    component.to = '';
    component.search();

    expect(api['getHistory']).toHaveBeenLastCalledWith({
      simulatorId: 5,
      buildingId: 1,
      groupId: 2,
      quantity: 'power',
      from: new Date('2026-01-10T08:00').toISOString(),
      to: null,
    });
    expect(api['getLatest']).toHaveBeenLastCalledWith({
      simulatorId: 5,
      buildingId: 1,
      groupId: 2,
    });
  });

  it("mostra l'andamento solo quando è selezionata una grandezza", () => {
    const component = fixture.componentInstance;
    expect(component.trend().length).toBe(0);

    component.quantity = 'power';
    component.search();
    fixture.detectChanges();

    expect(component.trend().length).toBe(2);
    expect(component.trendWidth(3)).toBe('100%');
    expect(component.trendWidth(1.5)).toBe('50%');
    expect(fixture.nativeElement.querySelectorAll('.trend-row').length).toBe(2);
  });

  it('segnala quando non ci sono misure', () => {
    api['getHistory'].mockReturnValue(of([]));
    api['getLatest'].mockReturnValue(of([]));
    fixture.componentInstance.search();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent;
    expect(text).toContain('0 misure trovate');
    expect(text).toContain('Nessuna misura per i filtri selezionati');
    expect(text).toContain('Nessun valore disponibile');
  });

  it("mostra il messaggio d'errore restituito dal backend", () => {
    api['getHistory'].mockReturnValue(
      throwError(() => ({ error: { errore: 'from non può essere successivo a to' } })),
    );
    fixture.componentInstance.search();
    fixture.detectChanges();

    expect(fixture.componentInstance.error()).toBe('from non può essere successivo a to');
    expect(fixture.componentInstance.history().length).toBe(0);
  });
});
