import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NEVER, of, throwError } from 'rxjs';
import { Anomalies } from './anomalies';
import { AnomaliesApiService } from './anomalies-api.service';
import { Anomaly, AnomalyExplanation } from '../interfaces/anomaly.interface';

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

const RULES_EXPLANATION: AnomalyExplanation = {
  anomalyId: 11,
  text: 'Il valore 7,5 kW supera il massimo di 5 kW.',
  source: 'regole',
  model: null,
  generatedAt: '2026-12-03T09:00:00Z',
};

describe('Anomalies', () => {
  let fixture: ComponentFixture<Anomalies>;
  let api: Record<string, ReturnType<typeof vi.fn>>;

  beforeEach(async () => {
    api = {
      getAnomalies: vi.fn().mockReturnValue(of([OPEN, ACKNOWLEDGED])),
      acknowledge: vi.fn().mockReturnValue(of({ ...OPEN, acknowledged: true })),
      explain: vi.fn().mockReturnValue(of(RULES_EXPLANATION)),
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
    const buttons = fixture.nativeElement.querySelectorAll('tbody .acknowledge-button');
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

  it('mostra il pulsante "Spiega" su ogni riga', () => {
    const buttons = fixture.nativeElement.querySelectorAll('tbody .explain-button');
    expect(buttons.length).toBe(2);
    expect(buttons[0].textContent).toContain('Spiega');
  });

  it('mostra sotto la riga la spiegazione a regole con la fonte', () => {
    fixture.nativeElement.querySelector('tbody .explain-button').click();
    fixture.detectChanges();
    expect(api['explain']).toHaveBeenCalledWith(11);
    const row = fixture.nativeElement.querySelector('.explanation-row');
    expect(row.textContent).toContain('Spiegazione automatica a regole');
    expect(row.textContent).toContain("supporto all'interpretazione, non modifica i dati");
    expect(row.textContent).toContain('7,5 kW');
  });

  it("indica il modello quando la spiegazione è generata con l'AI", () => {
    api['explain'].mockReturnValue(
      of({ ...RULES_EXPLANATION, source: 'ai', model: 'claude-opus-5-5', text: 'Testo AI.' }),
    );
    fixture.componentInstance.explain(OPEN);
    fixture.detectChanges();
    const row = fixture.nativeElement.querySelector('.explanation-row');
    expect(row.textContent).toContain('Spiegazione generata con AI (modello claude-opus-5-5)');
    expect(row.textContent).toContain('Testo AI.');
  });

  it('mostra il caricamento mentre la spiegazione è in preparazione', () => {
    api['explain'].mockReturnValue(NEVER);
    fixture.componentInstance.explain(OPEN);
    fixture.detectChanges();
    expect(fixture.componentInstance.explanationOf(11)?.loading).toBe(true);
    expect(fixture.nativeElement.querySelector('.explanation-row').textContent).toContain(
      'Preparazione della spiegazione',
    );
    expect(fixture.nativeElement.querySelector('tbody .explain-button').disabled).toBe(true);
  });

  it("mostra l'errore se la spiegazione non è disponibile", () => {
    api['explain'].mockReturnValue(
      throwError(() => ({ error: { errore: 'anomalia non trovata: 11' } })),
    );
    fixture.componentInstance.explain(OPEN);
    fixture.detectChanges();
    expect(fixture.componentInstance.explanationOf(11)?.error).toBe('anomalia non trovata: 11');
    expect(fixture.nativeElement.querySelector('.explanation-row').textContent).toContain(
      'anomalia non trovata: 11',
    );
  });
});
