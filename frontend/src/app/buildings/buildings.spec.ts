import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { Buildings } from './buildings';
import { BuildingsApiService } from './buildings-api.service';

describe('Buildings', () => {
  let fixture: ComponentFixture<Buildings>;
  let api: Record<string, ReturnType<typeof vi.fn>>;

  beforeEach(async () => {
    api = {
      getBuildings: vi.fn().mockReturnValue(of([{ id: 1, name: 'Sede nord', address: null }])),
      getGroups: vi.fn().mockReturnValue(of([{ id: 2, name: 'Climatizzazione' }])),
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
            buildingId: 1,
            groupId: null,
          },
        ]),
      ),
      getAudit: vi.fn().mockReturnValue(of([])),
      createBuilding: vi.fn().mockReturnValue(of({ id: 3, name: 'Sede sud', address: null })),
      assign: vi.fn().mockReturnValue(of({})),
      changeFunctioning: vi.fn().mockReturnValue(of({})),
    };
    await TestBed.configureTestingModule({
      imports: [Buildings],
      providers: [provideRouter([]), { provide: BuildingsApiService, useValue: api }],
    }).compileComponents();
    fixture = TestBed.createComponent(Buildings);
    fixture.detectChanges();
  });

  it('mostra edifici, gruppi e dispositivi letti dalle API', () => {
    const text = fixture.nativeElement.textContent;
    expect(text).toContain('Sede nord');
    expect(text).toContain('Climatizzazione');
    expect(text).toContain('10.0.0.5');
  });

  it("crea un edificio e ricarica l'elenco", () => {
    const component = fixture.componentInstance;
    component.newBuildingName = 'Sede sud';
    component.createBuilding();
    expect(api['createBuilding']).toHaveBeenCalledWith('Sede sud', '');
    expect(api['getBuildings']).toHaveBeenCalledTimes(2);
    expect(component.success()).toContain('Sede sud');
  });

  it('salva assegnazione e disattivazione di un dispositivo', () => {
    const component = fixture.componentInstance;
    const row = component.devices()[0];
    component.saveAssignment(row);
    component.toggleFunctioning(row);
    expect(api['assign']).toHaveBeenCalledWith(5, 1, null);
    expect(api['changeFunctioning']).toHaveBeenCalledWith(5, false);
  });

  it("mostra il messaggio d'errore restituito dal backend", () => {
    api['createBuilding'].mockReturnValue(
      throwError(() => ({ error: { errore: 'edificio già registrato con nome: Sede nord' } })),
    );
    fixture.componentInstance.createBuilding();
    expect(fixture.componentInstance.error()).toBe('edificio già registrato con nome: Sede nord');
  });
});
