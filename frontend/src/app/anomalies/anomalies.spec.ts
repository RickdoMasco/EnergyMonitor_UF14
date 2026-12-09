import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { Anomalies } from './anomalies';
import { AnomaliesApiService } from './anomalies-api.service';
import { Anomaly } from '../interfaces/anomaly.interface';

const OPEN: Anomaly = {
  id: 11,
  measurementId: 40,
  simulatorId: 5,
  buildingId: 1,
  thresholdId: 7,
  quantity: 'power',
  measuredValue: 7.5,
  unit: 'kW',
  limitValue: 5,
  type: 'ABOVE_MAX',
  occurredAt: '2026-12-03T08:00:00Z',
  createdAt: '2026-12-03T08:00:01Z',
  acknowledged: false,
  acknowledgedBy: null,
  acknowledgedAt: null,
};

const ACKNOWLEDGED: Anomaly = {
  ...OPEN,
  id: 12,
  type: 'BELOW_MIN',
  measuredValue: 0.5,
  limitValue: 1,
  acknowledged: true,
  acknowledgedBy: 'giulia.verdi',
  acknowledgedAt: '2026-12-03T09:00:00Z',
};

describe('Anomalies', () => {
  let fixture: ComponentFixture<Anomalies>;
  let api: Record<string, ReturnType<typeof vi.fn>>;

  beforeEach(async () => {
    api = {
      getAnomalies: vi.fn().mockReturnValue(of([OPEN, ACKNOWLEDGED])),
      acknowledge: vi.fn().mockReturnValue(of({ ...OPEN, acknowledged: true })),
    };
    await TestBed.configureTestingModule({
      imports: [Anomalies],
      providers: [provideRouter([]), { provide: AnomaliesApiService, useValue: api }],
    }).compileComponents();
    fixture = TestBed.createComponent(Anomalies);
    fixture.detectChanges();
  });

  it('carica le anomalie da gestire e le mostra con tipo e stato leggibili', () => {
    expect(api['getAnomalies']).toHaveBeenCalledWith('open');
    const text = fixture.nativeElement.textContent;
    expect(text).toContain('7.5 kW');
    expect(text).toContain('sopra il massimo');
    expect(text).toContain('sotto il minimo');
    expect(text).toContain('da gestire');
    expect(text).toContain('presa in visione da giulia.verdi');
  });

  it('mostra il pulsante "Prendi visione" solo sulle anomalie aperte', () => {
    const buttons = fixture.nativeElement.querySelectorAll('tbody button');
    expect(buttons.length).toBe(1);
    expect(buttons[0].textContent).toContain('Prendi visione');
  });

  it("prende visione di un'anomalia e ricarica l'elenco", () => {
    const component = fixture.componentInstance;
    component.acknowledge(OPEN);
    expect(api['acknowledge']).toHaveBeenCalledWith(11);
    expect(api['getAnomalies']).toHaveBeenCalledTimes(2);
    expect(component.success()).toContain('11');
  });

  it('ricarica con il filtro di stato scelto', () => {
    const component = fixture.componentInstance;
    component.status = 'all';
    component.load();
    expect(api['getAnomalies']).toHaveBeenLastCalledWith('all');
  });

  it("mostra il messaggio d'errore restituito dal backend", () => {
    api['acknowledge'].mockReturnValue(
      throwError(() => ({ error: { errore: 'anomalia già presa in visione da giulia.verdi' } })),
    );
    fixture.componentInstance.acknowledge(OPEN);
    expect(fixture.componentInstance.error()).toBe('anomalia già presa in visione da giulia.verdi');
  });
});
