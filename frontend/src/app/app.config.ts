import { ApplicationConfig } from '@angular/core';
import { provideHttpClient, withInterceptors, withNoXsrfProtection } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { routes } from './app.routes';
import { authInterceptor } from './core/interceptors/auth.interceptor';
import { csrfInterceptor } from './core/interceptors/csrf.interceptor';

export const appConfig: ApplicationConfig = {
  providers: [
    provideRouter(routes),
    // Angular's default cookie-based XSRF strategy is replaced by the explicit
    // session-backed token interceptor. Spring Security CSRF stays enabled.
    provideHttpClient(withNoXsrfProtection(), withInterceptors([authInterceptor, csrfInterceptor]))
  ]
};
