import { HttpClient, HttpHeaders } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';
import { Observable, tap, throwError } from 'rxjs';
import { CurrentUser, Role } from '../../shared/models/api.models';

/** Encode UTF-8 rather than assuming credentials contain only ASCII characters. */
function basicHeader(username: string, password: string): string {
  const bytes = new TextEncoder().encode(username + ':' + password);
  return 'Basic ' + btoa(Array.from(bytes, byte => String.fromCharCode(byte)).join(''));
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly identity = signal<CurrentUser | null>(null);
  // Private, memory only. Never persist credentials in browser storage or logs.
  private credentials: string | null = null;

  readonly user = this.identity.asReadonly();
  readonly authenticated = computed(() => this.user() !== null);

  hasRole(role: Role): boolean {
    return this.user()?.roles.includes(role) ?? false;
  }

  authorizationHeader(): string | null {
    return this.credentials;
  }

  login(username: string, password: string): Observable<CurrentUser> {
    this.clear();
    if (!username.trim() || username.includes(':') || !password) {
      return throwError(() => new Error('Enter a valid username and password.'));
    }
    const header = basicHeader(username, password);
    // Initial request carries explicit credentials; store only after server validation.
    return this.http.get<CurrentUser>('/api/v1/me', {
      headers: new HttpHeaders({ Authorization: header })
    }).pipe(tap(user => {
      this.credentials = header;
      this.identity.set(user);
    }));
  }

  clear(): void {
    this.credentials = null;
    this.identity.set(null);
  }
}
