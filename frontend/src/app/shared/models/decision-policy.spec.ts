import { describe, expect, it } from 'vitest';
import { ApplicationDetails, CurrentUser } from './api.models';
import { decisionRestriction } from './decision-policy';

const user: CurrentUser = { username: 'dual', roles: ['APPROVER', 'REQUESTER'] };
const fixture: ApplicationDetails = {
  application: {
    id: 1, title: 'Investment', description: 'Test fixture', amount: 1500, currency: 'EUR',
    category: { id: 1, name: 'IT' }, costCenter: { id: 1, name: 'Infrastructure', categoryId: 1 },
    requester: 'requester1', status: 'PENDING', requiredApprovals: 2, createdAt: '2026-12-16T08:30:00Z'
  },
  decisions: [],
  receivedApprovals: 0
};

describe('Decision action policy (UI only)', () => {
  it('allows an approver or dual-role user to decide on a pending application by another user', () => {
    expect(decisionRestriction(fixture, user)).toBeNull();
    expect(decisionRestriction(fixture, { username: 'approver2', roles: ['APPROVER'] })).toBeNull();
  });

  it('denies a requester-only user and self-decisions by a dual-role user', () => {
    expect(decisionRestriction(fixture, { username: 'requester1', roles: ['REQUESTER'] })).not.toBeNull();
    expect(decisionRestriction({ ...fixture, application: { ...fixture.application, requester: 'dual' } }, user))
      .toContain('own application');
  });

  it('denies a repeat decision and either final status', () => {
    const decided: ApplicationDetails = {
      ...fixture, receivedApprovals: 1,
      decisions: [{ id: 2, approver: 'dual', decision: 'APPROVE', comment: null, createdAt: '2026-12-16T08:31:00Z' }]
    };
    expect(decisionRestriction(decided, user)).toContain('already recorded');
    for (const status of ['APPROVED', 'REJECTED'] as const) {
      expect(decisionRestriction({ ...fixture, application: { ...fixture.application, status } }, user)).toContain('finalized');
    }
  });
});
