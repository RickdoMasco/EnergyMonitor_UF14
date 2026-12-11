import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { MessageService } from 'primeng/api';
import { of } from 'rxjs';
import { AddNewUser } from './add-new-user';

describe('AddNewUser', () => {
  let component: AddNewUser;
  let fixture: ComponentFixture<AddNewUser>;

  beforeEach(async () => {
    const httpMock = {
      post: vi.fn().mockReturnValue(of({})),
      get: vi.fn().mockReturnValue(of([])),
    };

    await TestBed.configureTestingModule({
      imports: [AddNewUser],
      providers: [
        MessageService,
        { provide: HttpClient, useValue: httpMock },
        { provide: Router, useValue: { navigate: vi.fn() } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(AddNewUser);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
