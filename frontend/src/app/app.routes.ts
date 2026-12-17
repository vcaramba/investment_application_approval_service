import { Routes } from '@angular/router';
import { authenticatedGuard, guestGuard, requesterGuard } from './core/auth/auth.guard';
import { LoginComponent } from './features/login/login.component';
import { ApplicationListComponent } from './features/applications/application-list/application-list.component';
import { ApplicationCreateComponent } from './features/applications/application-create/application-create.component';
import { ApplicationDetailsComponent } from './features/applications/application-details/application-details.component';

export const routes: Routes = [
  { path: 'login', component: LoginComponent, canActivate: [guestGuard], title: 'Sign in | Investment Approval' },
  { path: 'applications', component: ApplicationListComponent, canActivate: [authenticatedGuard], title: 'Applications | Investment Approval' },
  { path: 'applications/new', component: ApplicationCreateComponent, canActivate: [requesterGuard], title: 'New application | Investment Approval' },
  { path: 'applications/:id', component: ApplicationDetailsComponent, canActivate: [authenticatedGuard], title: 'Application details | Investment Approval' },
  { path: '', pathMatch: 'full', redirectTo: 'applications' },
  { path: '**', redirectTo: 'applications' }
];
