import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import {
  ApplicationDetails, ApplicationStatus, CreateApplication, DecisionRequest,
  DecisionResult, InvestmentApplication, Page
} from '../../shared/models/api.models';

@Injectable({ providedIn: 'root' })
export class ApplicationService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/applications';

  list(status: ApplicationStatus | '', page: number, size: number) {
    let params = new HttpParams().set('page', page).set('size', size);
    if (status) params = params.set('status', status);
    return this.http.get<Page<InvestmentApplication>>(this.base, { params });
  }
  get(id: number) {
    return this.http.get<ApplicationDetails>(this.base + '/' + id);
  }
  create(request: CreateApplication) {
    return this.http.post<InvestmentApplication>(this.base, request);
  }
  decide(id: number, request: DecisionRequest) {
    return this.http.post<DecisionResult>(this.base + '/' + id + '/decisions', request);
  }
}
