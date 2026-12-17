import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { afterEach, describe, expect, it } from 'vitest';
import { AuthService } from '../../../core/auth/auth.service';
import { ApplicationDetails, CurrentUser } from '../../../shared/models/api.models';
import { ApplicationDetailsComponent } from './application-details.component';

describe('Application details', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('records a confirmed decision and refreshes the authoritative status and history', () => {
    const user = signal<CurrentUser>({ username: 'approver2', roles: ['APPROVER'] });
    TestBed.configureTestingModule({
      imports: [ApplicationDetailsComponent],
      providers: [
        provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ id: '42' })) } },
        { provide: AuthService, useValue: { user, hasRole: () => true } }
      ]
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ApplicationDetailsComponent);
    const component = fixture.componentInstance;
    fixture.detectChanges();
    const data: ApplicationDetails = {
      application: {
        id: 42, title: 'Test', description: 'Test', amount: 500, currency: 'EUR', category: { id: 1, name: 'IT' },
        costCenter: { id: 1, name: 'Infrastructure', categoryId: 1 }, requester: 'requester1', status: 'PENDING',
        requiredApprovals: 1, createdAt: '2026-12-16T08:00:00Z'
      },
      decisions: [], receivedApprovals: 0
    };
    http.expectOne('/api/v1/applications/42').flush(data);
    component.comment.setValue('Budget confirmed');
    component.recordDecision();
    http.expectNone('/api/v1/applications/42/decisions');
    component.confirm('APPROVE');
    component.recordDecision();
    const decisionRequest = http.expectOne('/api/v1/applications/42/decisions');
    expect(decisionRequest.request.body).toEqual({ decision: 'APPROVE', comment: 'Budget confirmed' });
    decisionRequest.flush({ applicationId: 42, status: 'APPROVED', requiredApprovals: 1, receivedApprovals: 1 });
    http.expectOne('/api/v1/applications/42').flush({
      ...data, application: { ...data.application, status: 'APPROVED' }, receivedApprovals: 1,
      decisions: [{ id: 1, approver: 'approver2', decision: 'APPROVE', comment: 'Budget confirmed', createdAt: '2026-12-16T08:01:00Z' }]
    });
    expect(component.details()?.receivedApprovals).toBe(1);
    expect(component.details()?.decisions[0].comment).toBe('Budget confirmed');
    expect(component.restriction()).toContain('finalized');
  });
});
