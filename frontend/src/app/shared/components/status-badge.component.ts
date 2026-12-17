import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { ApplicationStatus } from '../models/api.models';

@Component({
  selector: 'app-status-badge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: '<span class="status-badge" [class]="\'status-badge \' + status().toLowerCase()">{{ status() }}</span>'
})
export class StatusBadgeComponent {
  readonly status = input.required<ApplicationStatus>();
}
