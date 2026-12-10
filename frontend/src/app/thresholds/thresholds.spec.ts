import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { Thresholds } from './thresholds';
import { ThresholdsApiService } from './thresholds-api.service';

const BUILDING_THRESHOLD = {
  id: 1,
  quantity: 'power',
  scopeType: 'BUILDING',
  scopeId: 3,
  minValue: null,
  maxValue: 5,
  active: true,
  createdAt: '2026-12-01T09:00:00Z',
  updatedAt: '2026-12-01T09:00:00Z',
};

const DEVICE_THRESHOLD = {
  ...BUILDING_THRESHOLD,
  id: 2,
  quantity: 'temperature',
  scopeType: 'DEVICE',
  scopeId: 5,
  minValue: 15,
  maxValue: 28,
  active: false,
};

describe('Thresholds', () => {
  let fixture: ComponentFixture<Thresholds>;
  let api: Record<string, ReturnType<typeof vi.fn>>;

  beforeEach(async () => {
    api = {
      getThresholds: vi.fn().mockReturnValue(of([BUILDING_THRESHOLD, DEVICE_THRESHOLD])),
      getBuildings: vi.fn().mockReturnValue(of([{ id: 3, name: 'Sede nord', address: null }])),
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
      createThreshold: vi.fn().mockReturnValue(of({ ...BUILDING_THRESHOLD, id: 9 })),
      updateThreshold: vi.fn().mockReturnValue(of(BUILDING_THRESHOLD)),
    };
    await TestBed.configureTestingModule({
      imports: [Thresholds],
      providers: [provideRouter([]), { provide: ThresholdsApiService, useValue: api }],
    }).compileComponents();
    fixture = TestBed.createComponent(Thresholds);
    fixture.detectChanges();
  });

  it("mostra le soglie con l'ambito leggibile e lo stato", () => {
    const text = fixture.nativeElement.textContent;
    expect(text).toContain('Edificio Sede nord');
    expect(text).toContain('Dispositivo 10.0.0.5');
    expect(text).toContain('attiva');
    expect(text).toContain('disattivata');
  });

  it("crea una soglia sull'edificio scelto e ricarica l'elenco", () => {
    const component = fixture.componentInstance;
    component.newQuantity = 'power';
    component.newScopeType = 'BUILDING';
    component.newScopeId = 3;
    component.newMaxValue = 5;
    component.createThreshold();
    expect(api['createThreshold']).toHaveBeenCalledWith({
      quantity: 'power',
      scopeType: 'BUILDING',
      scopeId: 3,
      minValue: null,
      maxValue: 5,
    });
    expect(api['getThresholds']).toHaveBeenCalledTimes(2);
    expect(component.success()).toContain('power');
  });

  it("non invia il bersaglio quando l'ambito è tutti i dispositivi", () => {
    const component = fixture.componentInstance;
    component.newScopeType = 'ALL';
    component.newScopeId = 3;
    component.newMinValue = 1;
    component.createThreshold();
    expect(api['createThreshold']).toHaveBeenCalledWith(
      expect.objectContaining({ scopeType: 'ALL', scopeId: null, minValue: 1 }),
    );
  });

  it('salva i nuovi limiti e cambia lo stato di una soglia', () => {
    const component = fixture.componentInstance;
    const [first, second] = component.rows();
    first.maxValue = 8;
    component.saveLimits(first);
    component.toggleActive(second);
    expect(api['updateThreshold']).toHaveBeenCalledWith(1, {
      quantity: 'power',
      scopeType: 'BUILDING',
      scopeId: 3,
      minValue: null,
      maxValue: 8,
      active: true,
    });
    expect(api['updateThreshold']).toHaveBeenCalledWith(
      2,
      expect.objectContaining({ active: true, minValue: 15, maxValue: 28 }),
    );
  });

  it('attiva o disattiva una soglia senza salvare i limiti modificati nella riga', () => {
    const component = fixture.componentInstance;
    const second = component.rows()[1];
    second.maxValue = 99;
    component.toggleActive(second);
    expect(api['updateThreshold']).toHaveBeenCalledWith(
      2,
      expect.objectContaining({ active: true, minValue: 15, maxValue: 28 }),
    );
  });

  it("mostra il messaggio d'errore restituito dal backend", () => {
    api['createThreshold'].mockReturnValue(
      throwError(() => ({ error: { errore: 'minValue deve essere minore di maxValue' } })),
    );
    fixture.componentInstance.createThreshold();
    expect(fixture.componentInstance.error()).toBe('minValue deve essere minore di maxValue');
  });
});
