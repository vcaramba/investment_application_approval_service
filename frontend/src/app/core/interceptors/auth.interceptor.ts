import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from '../auth/auth.service';

export const isBusinessApi = (url: string): boolean => url.startsWith('/api/v1/');

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  // Never send the Basic header to arbitrary origins or assets.
  if (!isBusinessApi(request.url)) return next(request);

  const auth = inject(AuthService);
  const router = inject(Router);
  const header = request.headers.get('Authorization') ?? auth.authorizationHeader();
  const authenticatedRequest = request.clone({
    withCredentials: true,
    // Spring Security suppresses the native browser Basic challenge for AJAX.
    setHeaders: {
      'X-Requested-With': 'XMLHttpRequest',
      ...(header ? { Authorization: header } : {})
    }
  });

  return next(authenticatedRequest).pipe(catchError((error: unknown) => {
    // Don't turn an initial invalid login into a redirect, and don't clear a
    // newly signed-in account on a late response from a previous identity.
    if (error instanceof HttpErrorResponse && error.status === 401 &&
        header !== null && header === auth.authorizationHeader()) {
      auth.clear();
      void router.navigate(['/login']);
    }
    return throwError(() => error);
  }));
};
