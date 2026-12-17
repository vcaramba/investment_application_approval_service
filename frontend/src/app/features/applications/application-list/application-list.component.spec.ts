import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it } from 'vitest';
import { AuthService } from '../../../core/auth/auth.service';
import { ApplicationListComponent } from './application-list.component';

describe('Application list', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('uses server-side filters and changes pages; resets the page when the filter changes', () => {
    TestBed.configureTestingModule({
      imports: [ApplicationListComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { hasRole: () => true } }]
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ApplicationListComponent);
    const component = fixture.componentInstance;
    fixture.detectChanges();
    const page = { content: [], page: 0, size: 20, totalElements: 41, totalPages: 3, first: true, last: false };
    const initial = http.expectOne(req => req.url === '/api/v1/applications' && req.params.get('page') === '0');
    expect(initial.request.params.has('status')).toBe(false);
    initial.flush(page);
    component.movePage(1);
    http.expectOne(req => req.url === '/api/v1/applications' && req.params.get('page') === '1')
      .flush({ ...page, page: 1, first: false });
    component.changeStatus('PENDING');
    const filtered = http.expectOne(req => req.url === '/api/v1/applications' && req.params.get('status') === 'PENDING');
    expect(filtered.request.params.get('page')).toBe('0');
    filtered.flush({ ...page, totalElements: 2, totalPages: 1, last: true });
    expect(component.result()?.totalElements).toBe(2);
  });
});
