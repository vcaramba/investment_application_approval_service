import { HttpClient, provideHttpClient, withInterceptors, withNoXsrfProtection } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from './auth.service';
import { authInterceptor } from '../interceptors/auth.interceptor';
import { csrfInterceptor } from '../interceptors/csrf.interceptor';

describe('Basic authentication and CSRF integration', () => {
  let auth: AuthService;
  let http: HttpTestingController;
  let client: HttpClient;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withNoXsrfProtection(), withInterceptors([authInterceptor, csrfInterceptor])),
        provideHttpClientTesting()
      ]
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
    client = TestBed.inject(HttpClient);
  });

  afterEach(() => http.verify());

  async function login(roles: ('REQUESTER' | 'APPROVER')[] = ['REQUESTER']) {
    const result = firstValueFrom(auth.login('test-user', 'test-password'));
    const request = http.expectOne('/api/v1/me');
    expect(request.request.headers.get('Authorization')).toBe('Basic ' + btoa('test-user:test-password'));
    expect(request.request.headers.get('X-Requested-With')).toBe('XMLHttpRequest');
    request.flush({ username: 'test-user', roles });
    await result;
  }

  it('stores the identity only after a successful server response and clears it on logout', async () => {
    const pending = firstValueFrom(auth.login('test-user', 'test-password'));
    expect(auth.authenticated()).toBe(false);
    expect(auth.authorizationHeader()).toBeNull();
    http.expectOne('/api/v1/me').flush({ username: 'test-user', roles: ['REQUESTER', 'APPROVER'] });
    await pending;
    expect(auth.authenticated()).toBe(true);
    expect(auth.hasRole('REQUESTER')).toBe(true);
    expect(auth.hasRole('APPROVER')).toBe(true);
    expect(localStorage.getItem('Authorization')).toBeNull();
    expect(sessionStorage.getItem('Authorization')).toBeNull();
    auth.clear();
    expect(auth.user()).toBeNull();
    expect(auth.authorizationHeader()).toBeNull();
  });

  it('rejects invalid credentials without retaining authentication', async () => {
    const pending = firstValueFrom(auth.login('test-user', 'wrong'));
    const rejection = expect(pending).rejects.toMatchObject({ status: 401 });
    http.expectOne('/api/v1/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    await rejection;
    expect(auth.user()).toBeNull();
    expect(auth.authorizationHeader()).toBeNull();
  });

  it('attaches credentials to business GET requests but does not request CSRF or leak auth to other origins', async () => {
    await login();
    const app = firstValueFrom(client.get('/api/v1/applications'));
    const request = http.expectOne('/api/v1/applications');
    expect(request.request.headers.get('Authorization')).toBe(auth.authorizationHeader());
    expect(request.request.withCredentials).toBe(true);
    expect(request.request.headers.has('X-CSRF-TOKEN')).toBe(false);
    http.expectNone('/api/v1/csrf');
    request.flush([]);
    await app;

    const other = firstValueFrom(client.get('https://example.test/api/v1/applications'));
    const external = http.expectOne('https://example.test/api/v1/applications');
    expect(external.request.headers.has('Authorization')).toBe(false);
    external.flush([]);
    await other;
  });

  it('fetches a fresh session-backed token before each POST and sends both security headers', async () => {
    await login(['REQUESTER', 'APPROVER']);
    for (const [url, token] of [
      ['/api/v1/applications', 'create-token'],
      ['/api/v1/applications/42/decisions', 'decision-token']
    ]) {
      const result = firstValueFrom(client.post(url, { sample: true }));
      const csrf = http.expectOne('/api/v1/csrf');
      expect(csrf.request.method).toBe('GET');
      expect(csrf.request.headers.get('Authorization')).toBe(auth.authorizationHeader());
      expect(csrf.request.withCredentials).toBe(true);
      http.expectNone(url);
      csrf.flush({ headerName: 'X-CSRF-TOKEN', token });
      const write = http.expectOne(url);
      expect(write.request.method).toBe('POST');
      expect(write.request.headers.get('Authorization')).toBe(auth.authorizationHeader());
      expect(write.request.headers.get('X-CSRF-TOKEN')).toBe(token);
      expect(write.request.withCredentials).toBe(true);
      write.flush({ id: 42 });
      await result;
    }
  });

  it('does not send a write when retrieving the security token fails', async () => {
    await login();
    const result = firstValueFrom(client.post('/api/v1/applications', {}));
    const rejection = expect(result).rejects.toMatchObject({ status: 403 });
    http.expectOne('/api/v1/csrf').flush(null, { status: 403, statusText: 'Forbidden' });
    http.expectNone('/api/v1/applications');
    await rejection;
  });

  it('does not send a write if the user has signed out while the token was being fetched', async () => {
    await login();
    const result = firstValueFrom(client.post('/api/v1/applications', {}));
    const rejection = expect(result).rejects.toThrow('Your sign-in changed');
    const csrf = http.expectOne('/api/v1/csrf');
    auth.clear();
    csrf.flush({ headerName: 'X-CSRF-TOKEN', token: 'token' });
    http.expectNone('/api/v1/applications');
    await rejection;
  });

  it('clears a previously authenticated identity on API 401 and redirects to login', async () => {
    await login();
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const result = firstValueFrom(client.get('/api/v1/applications'));
    const rejection = expect(result).rejects.toMatchObject({ status: 401 });
    http.expectOne('/api/v1/applications').flush(null, { status: 401, statusText: 'Unauthorized' });
    await rejection;
    expect(auth.authenticated()).toBe(false);
    expect(navigation).toHaveBeenCalledWith(['/login']);
  });
});
