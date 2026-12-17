export type Role = 'REQUESTER' | 'APPROVER';
export type ApplicationStatus = 'PENDING' | 'APPROVED' | 'REJECTED';
export type DecisionType = 'APPROVE' | 'REJECT';

export interface CurrentUser {
  username: string;
  roles: Role[];
}
export interface CsrfToken {
  headerName: string;
  token: string;
}
export interface Category {
  id: number;
  name: string;
}
export interface CostCenter {
  id: number;
  name: string;
  categoryId: number;
}
export interface InvestmentApplication {
  id: number;
  title: string;
  description: string;
  amount: number;
  currency: string;
  category: Category;
  costCenter: CostCenter;
  requester: string;
  status: ApplicationStatus;
  requiredApprovals: number;
  createdAt: string;
}
export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}
export interface Decision {
  id: number;
  approver: string;
  decision: DecisionType;
  comment: string | null;
  createdAt: string;
}
export interface ApplicationDetails {
  application: InvestmentApplication;
  receivedApprovals: number;
  decisions: Decision[];
}
export interface CreateApplication {
  title: string;
  description: string;
  amount: number;
  currency: string;
  categoryId: number;
  costCenterId: number;
}
export interface DecisionRequest {
  decision: DecisionType;
  comment: string | null;
}
export interface DecisionResult {
  applicationId: number;
  status: ApplicationStatus;
  requiredApprovals: number;
  receivedApprovals: number;
  decision: Decision;
}
