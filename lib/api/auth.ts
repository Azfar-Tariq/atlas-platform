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
  refreshToken: string;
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
  async login(data: LoginRequest): Promise<AuthResponse> {
    const response = await apiClient.post<AuthResponse>('/auth/login', data, {
      requiresAuth: false,
    });
    apiClient.setTokens(response.accessToken, response.refreshToken);
    return response;
  },

  async register(data: RegisterRequest): Promise<AuthResponse> {
    const response = await apiClient.post<AuthResponse>('/auth/register', data, {
      requiresAuth: false,
    });
    apiClient.setTokens(response.accessToken, response.refreshToken);
    return response;
  },

  async getCurrentUser(): Promise<User> {
    return apiClient.get<User>('/users/me');
  },

  async refreshToken(refreshToken: string): Promise<AuthResponse> {
    const response = await apiClient.post<AuthResponse>(
      '/auth/refresh',
      { refreshToken },
      { requiresAuth: false }
    );
    apiClient.setTokens(response.accessToken, response.refreshToken);
    return response;
  },

  logout(): void {
    apiClient.clearTokens();
  },
};
