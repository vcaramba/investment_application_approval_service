import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, finalize, of, switchMap } from 'rxjs';
import { ApplicationService } from '../../../core/api/application.service';
import { ReferenceDataService } from '../../../core/api/reference-data.service';
import { AuthService } from '../../../core/auth/auth.service';
import { apiError } from '../../../shared/models/api-error';
import { Category, CostCenter } from '../../../shared/models/api.models';

function nonBlank(control: AbstractControl): ValidationErrors | null {
  return typeof control.value === 'string' && control.value.trim().length > 0 ? null : { blank: true };
}

@Component({
  selector: 'app-application-create',
  imports: [RouterLink, ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './application-create.component.html'
})
export class ApplicationCreateComponent implements OnInit {
  private readonly reference = inject(ReferenceDataService);
  private readonly api = inject(ApplicationService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly categories = signal<Category[]>([]);
  readonly costCenters = signal<CostCenter[]>([]);
  readonly loadingCategories = signal(true);
  readonly loadingCenters = signal(false);
  readonly error = signal('');
  readonly referenceError = signal('');
  readonly busy = signal(false);

  readonly form = this.fb.group({
    title: ['', [nonBlank, Validators.maxLength(200)]],
    description: ['', [nonBlank, Validators.maxLength(10000)]],
    amount: ['', [Validators.required, Validators.pattern(/^(?:0|[1-9]\d{0,9})(?:\.\d{1,2})?$/), Validators.min(0.01)]],
    currency: ['EUR', [Validators.required, Validators.pattern(/^[A-Z]{3}$/)]],
    categoryId: this.fb.control<number | null>(null, Validators.required),
    costCenterId: this.fb.control<number | null>({ value: null, disabled: true }, Validators.required)
  });

  ngOnInit(): void {
    this.loadCategories();
    // A changed category invalidates the previously selected cost center immediately.
    // switchMap cancels stale cost center requests when the user changes categories quickly.
    this.form.controls.categoryId.valueChanges.pipe(
      switchMap(categoryId => {
        this.form.controls.costCenterId.reset(null);
        this.form.controls.costCenterId.disable();
        this.costCenters.set([]);
        this.referenceError.set('');
        if (categoryId === null) {
          this.loadingCenters.set(false);
          return of([]);
        }
        this.loadingCenters.set(true);
        return this.reference.costCenters(categoryId).pipe(
          catchError(error => {
            this.referenceError.set(apiError(error));
            return of([]);
          })
        );
      }),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(centers => {
      this.costCenters.set(centers);
      this.loadingCenters.set(false);
      if (centers.length > 0 && !this.busy()) this.form.controls.costCenterId.enable();
    });
  }

  loadCategories(): void {
    this.loadingCategories.set(true);
    this.referenceError.set('');
    this.reference.categories().pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loadingCategories.set(false))
    ).subscribe({
      next: categories => this.categories.set(categories),
      error: error => this.referenceError.set(apiError(error))
    });
  }

  fieldInvalid(name: keyof typeof this.form.controls): boolean {
    const control = this.form.controls[name];
    return control.touched && control.invalid;
  }

  submit(): void {
    if (this.busy() || !this.auth.hasRole('REQUESTER')) return;
    this.form.controls.currency.setValue(this.form.controls.currency.value.trim().toUpperCase());
    const body = this.form.getRawValue();
    if (this.form.invalid || body.categoryId === null || body.costCenterId === null ||
        !this.costCenters().some(center => center.id === body.costCenterId && center.categoryId === body.categoryId)) {
      this.form.markAllAsTouched();
      this.error.set('Complete every required field and select a cost center from the selected category.');
      return;
    }

    this.error.set('');
    this.busy.set(true);
    const request = {
      title: body.title.trim(),
      description: body.description.trim(),
      amount: Number(body.amount),
      currency: body.currency,
      categoryId: body.categoryId,
      costCenterId: body.costCenterId
    };
    this.api.create(request).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.busy.set(false))
    ).subscribe({
      next: application => void this.router.navigate(['/applications', application.id]),
      error: error => this.error.set(apiError(error))
    });
  }
}
