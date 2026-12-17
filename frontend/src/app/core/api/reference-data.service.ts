import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Category, CostCenter } from '../../shared/models/api.models';

@Injectable({ providedIn: 'root' })
export class ReferenceDataService {
  private readonly http = inject(HttpClient);

  categories() {
    return this.http.get<Category[]>('/api/v1/categories');
  }
  costCenters(categoryId: number) {
    return this.http.get<CostCenter[]>('/api/v1/categories/' + categoryId + '/cost-centers');
  }
}
