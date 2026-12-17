import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize, Subscription } from 'rxjs';
import { ApplicationService } from '../../../core/api/application.service';
import { AuthService } from '../../../core/auth/auth.service';
import { StatusBadgeComponent } from '../../../shared/components/status-badge.component';
import { apiError } from '../../../shared/models/api-error';
import { ApplicationDetails, DecisionType } from '../../../shared/models/api.models';
import { decisionRestriction } from '../../../shared/models/decision-policy';

@Component({
  selector: 'app-application-details',
  imports: [RouterLink, DatePipe, DecimalPipe, ReactiveFormsModule, StatusBadgeComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './application-details.component.html'
})
export class ApplicationDetailsComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly api = inject(ApplicationService);
  private readonly destroyRef = inject(DestroyRef);
  private request?: Subscription;
  private id = 0;

  readonly details = signal<ApplicationDetails | null>(null);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly message = signal('');
  readonly pendingDecision = signal<DecisionType | null>(null);
  readonly comment = new FormControl('', { nonNullable: true, validators: [Validators.maxLength(2000)] });
  readonly restriction = computed(() => {
    const details = this.details();
    return details ? decisionRestriction(details, this.auth.user()) : 'Application unavailable.';
  });
  readonly progress = computed(() => {
    const detail = this.details();
    return detail ? Math.min(100, 100 * detail.receivedApprovals / detail.application.requiredApprovals) : 0;
  });

  ngOnInit(): void {
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(params => {
      this.id = Number(params.get('id'));
      this.message.set('');
      this.comment.reset();
      this.reload();
    });
  }

  reload(): void {
    if (this.busy()) return;
    this.request?.unsubscribe();
    this.pendingDecision.set(null);
    this.details.set(null);
    this.error.set('');
    if (!Number.isSafeInteger(this.id) || this.id <= 0) {
      this.error.set('Invalid application ID.');
      this.loading.set(false);
      return;
    }
    this.loading.set(true);
    this.request = this.api.get(this.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: details => {
        this.details.set(details);
        this.loading.set(false);
      },
      error: error => {
        this.error.set(apiError(error));
        this.loading.set(false);
      }
    });
  }

  confirm(decision: DecisionType): void {
    if (this.restriction() !== null || this.busy()) return;
    if (this.comment.invalid) {
      this.comment.markAsTouched();
      return;
    }
    this.pendingDecision.set(decision);
  }

  cancelConfirmation(): void {
    this.pendingDecision.set(null);
  }

  recordDecision(): void {
    const decision = this.pendingDecision();
    if (decision === null || this.busy() || this.restriction() !== null || this.comment.invalid) return;
    this.error.set('');
    this.message.set('');
    this.busy.set(true);
    const id = this.id;
    this.api.decide(id, { decision, comment: this.comment.value.trim() || null }).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.busy.set(false))
    ).subscribe({
      next: result => {
        this.busy.set(false);
        this.pendingDecision.set(null);
        this.comment.reset();
        this.message.set('Decision recorded. Application status: ' + result.status + '.');
        // Query the authoritative status and history instead of updating counts locally.
        this.reload();
      },
      error: error => {
        this.pendingDecision.set(null);
        this.error.set(apiError(error));
      }
    });
  }
}
