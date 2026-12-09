import { apiClient } from './client';

export type Role = 'OWNER' | 'ADMIN' | 'MEMBER' | 'VIEWER';
export type Status = 'PENDING' | 'APPROVED' | 'REJECTED';
export type Field = { label: string; type: 'TEXT' | 'NUMBER' | 'DATE'; required: boolean };
export type Definition = { id: number; title: string; fields: Field[]; stages: Role[] };
export type Ticket = {
  id: number;
  definitionId: number;
  requesterId: number;
  requester: string;
  status: Status;
  stage: number;
  answers: Record<string, string>;
  createdAt: string;
};
export type Activity = {
  id: number;
  actor: string;
  requestId: number | null;
  action: string;
  detail: string;
  createdAt: string;
};
export type Workspace = {
  role: Role;
  definitions: Definition[];
  requests: Ticket[];
  events: Activity[];
  members: { id: number; name: string; role: Role }[];
};
export function eligible(role: Role, userId: number, ticket: Ticket, definition: Definition) {
  return (
    ticket.status === 'PENDING' &&
    ticket.requesterId !== userId &&
    (role === 'OWNER' || role === definition.stages[ticket.stage])
  );
}
export const workspaceApi = {
  read: (org: number) => apiClient.get<Workspace>(`/workspaces/${org}`),
  publish: (org: number, data: Omit<Definition, 'id'>) =>
    apiClient.post<number>(`/workspaces/${org}/definitions`, data),
  submit: (
    org: number,
    definitionId: number,
    answers: Record<string, string>,
    submissionKey: string,
  ) =>
    apiClient.post<number>(`/workspaces/${org}/requests`, { definitionId, answers, submissionKey }),
  review: (org: number, ticket: Ticket, decision: 'APPROVE' | 'REJECT', note: string) =>
    apiClient.post<number>(`/workspaces/${org}/requests/${ticket.id}/decisions`, {
      stage: ticket.stage,
      decision,
      note,
    }),
  invite: (org: number, email: string, role: Role) =>
    apiClient.post<number>(`/workspaces/${org}/invitations`, { email, role }),
  accept: (code: string) => apiClient.post<number>('/invitations/accept', { code }),
  remove: (org: number, user: number) => apiClient.delete<number>(`/workspaces/${org}/members/${user}`),
  transfer: (org: number, user: number) =>
    apiClient.post<number>(`/workspaces/${org}/members/${user}/ownership`),
};
