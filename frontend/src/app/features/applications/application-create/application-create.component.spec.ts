import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../../core/auth/auth.service';
import { ApplicationCreateComponent } from './application-create.component';

describe('Create application form', () => {
  let fixture: ComponentFixture<ApplicationCreateComponent>;
  let component: ApplicationCreateComponent;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ApplicationCreateComponent],
      providers: [
        provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { hasRole: (role: string) => role === 'REQUESTER' } }
      ]
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ApplicationCreateComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    http.expectOne('/api/v1/categories').flush([{ id: 1, name: 'IT' }, { id: 2, name: 'Logistics' }]);
  });

  afterEach(() => http.verify());

  it('clears the selected cost center when category changes and cancels outdated requests', () => {
    component.form.controls.categoryId.setValue(1);
    http.expectOne('/api/v1/categories/1/cost-centers').flush([{ id: 11, name: 'Infrastructure', categoryId: 1 }]);
    component.form.controls.costCenterId.setValue(11);
    component.form.controls.categoryId.setValue(2);
    expect(component.form.controls.costCenterId.value).toBeNull();
    expect(component.form.controls.costCenterId.disabled).toBe(true);
    const outdated = http.expectOne('/api/v1/categories/2/cost-centers');
    component.form.controls.categoryId.setValue(1);
    expect(outdated.cancelled).toBe(true);
    http.expectOne('/api/v1/categories/1/cost-centers').flush([{ id: 11, name: 'Infrastructure', categoryId: 1 }]);
    expect(component.costCenters().map(center => center.id)).toEqual([11]);
    expect(component.form.controls.costCenterId.enabled).toBe(true);
  });

  it('does not submit invalid amounts or a missing cost center', () => {
    component.form.patchValue({ title: 'Test', description: 'Test request', amount: '1500.123', currency: 'EUR', categoryId: 1 });
    http.expectOne('/api/v1/categories/1/cost-centers').flush([{ id: 11, name: 'Infrastructure', categoryId: 1 }]);
    component.form.controls.costCenterId.setValue(11);
    component.submit();
    http.expectNone('/api/v1/applications');
    expect(component.form.controls.amount.invalid).toBe(true);
    component.form.controls.amount.setValue('1500.00');
    component.form.controls.costCenterId.setValue(null);
    component.submit();
    http.expectNone('/api/v1/applications');
    expect(component.error()).not.toBe('');
  });

  it('submits only allowed client fields and navigates to the server-assigned application ID', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    component.form.patchValue({ title: ' Laptop ', description: 'Replacement', amount: '1500.01', currency: 'eur', categoryId: 1 });
    http.expectOne('/api/v1/categories/1/cost-centers').flush([{ id: 11, name: 'Infrastructure', categoryId: 1 }]);
    component.form.controls.costCenterId.setValue(11);
    component.submit();
    const request = http.expectOne('/api/v1/applications');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ title: 'Laptop', description: 'Replacement', amount: 1500.01, currency: 'EUR', categoryId: 1, costCenterId: 11 });
    request.flush({ id: 42 });
    expect(navigate).toHaveBeenCalledWith(['/applications', 42]);
  });
});
