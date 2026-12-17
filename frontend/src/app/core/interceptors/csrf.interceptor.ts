import { HttpClient, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { switchMap, throwError } from 'rxjs';
import { CsrfToken } from '../../shared/models/api.models';
import { AuthService } from '../auth/auth.service';
import { isBusinessApi } from './auth.interceptor';

const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS', 'TRACE']);

export const csrfInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isBusinessApi(request.url) || SAFE_METHODS.has(request.method)) {
    return next(request);
  }

  const http = inject(HttpClient);
  const auth = inject(AuthService);
  const originalAuthorization = request.headers.get('Authorization');
  // The token is fetched with Basic Auth and the same browser session cookie.
  // GET is safe, so this call goes through the interceptor chain without recursion.
  return http.get<CsrfToken>('/api/v1/csrf').pipe(switchMap(csrf => {
    if (!originalAuthorization || originalAuthorization !== auth.authorizationHeader()) {
      return throwError(() => new Error('Your sign-in changed. Please try again.'));
    }
    if (csrf.headerName !== 'X-CSRF-TOKEN' || !csrf.token) {
      return throwError(() => new Error('The server did not return a valid CSRF token.'));
    }
    return next(request.clone({ setHeaders: { [csrf.headerName]: csrf.token } }));
  }));
};
