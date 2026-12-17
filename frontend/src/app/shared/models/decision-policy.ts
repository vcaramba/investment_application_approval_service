import { ApplicationDetails, CurrentUser } from './api.models';

/** UI affordances only. The backend checks the same constraints independently. */
export function decisionRestriction(details: ApplicationDetails, user: CurrentUser | null): string | null {
  if (!user?.roles.includes('APPROVER')) return 'Only approvers can record decisions.';
  if (details.application.status !== 'PENDING') return 'This application is finalized.';
  if (details.application.requester === user.username) return 'You cannot decide on your own application.';
  if (details.decisions.some(decision => decision.approver === user.username)) {
    return 'You have already recorded a decision.';
  }
  return null;
}
