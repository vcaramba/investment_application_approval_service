import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription } from 'rxjs';
import { ApplicationService } from '../../../core/api/application.service';
import { AuthService } from '../../../core/auth/auth.service';
import { apiError } from '../../../shared/models/api-error';
import { ApplicationStatus, InvestmentApplication, Page } from '../../../shared/models/api.models';
import { StatusBadgeComponent } from '../../../shared/components/status-badge.component';

@Component({
  selector: 'app-application-list',
  imports: [RouterLink, DatePipe, DecimalPipe, StatusBadgeComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './application-list.component.html'
})
export class ApplicationListComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(ApplicationService);
  private readonly destroyRef = inject(DestroyRef);
  private request?: Subscription;

  readonly status = signal<ApplicationStatus | ''>('');
  readonly page = signal(0);
  readonly size = signal(20);
  readonly result = signal<Page<InvestmentApplication> | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');

  ngOnInit(): void { this.load(); }

  changeStatus(status: string): void {
    this.status.set(status as ApplicationStatus | '');
    this.page.set(0);
    this.load();
  }

  changeSize(size: string): void {
    this.size.set(Number(size));
    this.page.set(0);
    this.load();
  }

  movePage(delta: number): void {
    const next = this.page() + delta;
    if (this.loading() || next < 0 || next >= (this.result()?.totalPages ?? 0)) return;
    this.page.set(next);
    this.load();
  }

  load(): void {
    // Cancel previous reads when filters change; a stale response cannot overwrite a newer page.
    this.request?.unsubscribe();
    this.loading.set(true);
    this.error.set('');
    this.result.set(null);
    this.request = this.api.list(this.status(), this.page(), this.size()).pipe(
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({
      next: result => {
        if (result.page > 0 && result.page >= result.totalPages) {
          this.page.set(Math.max(0, result.totalPages - 1));
          this.load();
          return;
        }
        this.result.set(result);
        this.loading.set(false);
      },
      error: error => {
        this.error.set(apiError(error));
        this.loading.set(false);
      }
    });
  }
}
