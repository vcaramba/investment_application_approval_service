import { HttpErrorResponse } from '@angular/common/http';

export function apiError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0 || error.status === 502 || error.status === 503) {
      return 'Cannot reach the service. Check that the backend is running and try again.';
    }
    if (error.status === 401) return 'Invalid credentials or authentication expired. Please sign in.';
    // ProblemDetail business errors have a detail field; filter errors may not.
    const detail: unknown = error.error?.detail;
    if (typeof detail === 'string' && detail.trim() && error.status < 500) return detail;
    if (error.status === 400) return 'Invalid input. Check the form and try again.';
    if (error.status === 403) return 'Action not permitted or security token rejected. Refresh and try again.';
    if (error.status === 404) return 'The application was not found or is outside your access scope.';
    if (error.status === 409) return 'The application changed or this decision already exists. Refresh the details.';
    return 'The service could not complete the request. Please try again.';
  }
  return error instanceof Error ? error.message : 'Something went wrong.';
}
