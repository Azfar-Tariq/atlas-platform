import { apiClient } from './client';

export interface User {
  id: number;
  email: string;
  firstName: string;
  lastName: string;
  status: string;
  emailVerified: boolean;
  organizations: Organization[];
  createdAt: string;
}

export interface Organization {
  id: number;
  organizationId: number;
  organizationName: string;
  organizationSlug: string;
  role: string;
  status: string;
  joinedAt: string;
}

export interface AuthResponse {
  accessToken: string;
  sessionId: number;
  tokenType: string;
  expiresIn: number;
  user: User;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface RegisterRequest {
  email: string;
  password: string;
  firstName: string;
  lastName: string;
  organizationName?: string;
}

export const authApi = {
  login: (data: LoginRequest) => apiClient.signIn('/auth/login', data),
  register: (data: RegisterRequest) => apiClient.signIn('/auth/register', data),
  restore: () => apiClient.renew(),
  logout: () => apiClient.logout(),
};
