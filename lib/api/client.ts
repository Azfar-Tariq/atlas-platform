import type { AuthResponse } from './auth';
import { ApiError } from './errors';

const API_BASE_URL = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8081/api/v1';
export const SESSION_MARKER = 'atlas.session';

async function withSessionLock<T>(operation: () => Promise<T>): Promise<T> {
  if (navigator.locks) return await navigator.locks.request(SESSION_MARKER, operation);
  return operation();
}

function discardLegacyTokens() {
  localStorage.removeItem('accessToken');
  localStorage.removeItem('refreshToken');
}

async function readErrorBody(response: Response): Promise<unknown> {
  let text: string;
  try {
    text = await response.text();
  } catch {
    return null;
  }
  if (text.trim() === '') return null;
  try {
    return JSON.parse(text);
  } catch {
    return text;
  }
}

async function result<T>(response: Response): Promise<T> {
  if (!response.ok) {
    throw ApiError.fromHttp(response.status, await readErrorBody(response));
  }
  return response.status === 204 ? undefined as T : response.json();
}

export class ApiClient {
  private session: AuthResponse | null = null;
  private renewal?: Promise<AuthResponse | null>;

  constructor(private readonly baseUrl: string) {}

  private async send(url: string, init: RequestInit): Promise<Response> {
    try {
      return await fetch(url, init);
    } catch (error) {
      throw ApiError.network(error);
    }
  }

  private sessionRequest(endpoint: string, data?: unknown) {
    return this.send(this.baseUrl + endpoint, {
      method: 'POST',
      credentials: 'include',
      cache: 'no-store',
      headers: { 'Content-Type': 'application/json', 'X-Atlas-Session': '1' },
      body: JSON.stringify(data),
    });
  }

  private remember(session: AuthResponse) {
    discardLegacyTokens();
    this.session = session;
    localStorage.setItem(SESSION_MARKER, String(session.sessionId));
    return session;
  }

  signIn(endpoint: '/auth/login' | '/auth/register', data: unknown) {
    return withSessionLock(async () => {
      const response = await this.sessionRequest(endpoint, data);
      return this.remember(await result<AuthResponse>(response));
    });
  }

  renew() {
    this.renewal ??= withSessionLock(async () => {
      const legacy = localStorage.getItem('refreshToken');
      const response = await this.sessionRequest('/auth/refresh', legacy ? { refreshToken: legacy } : undefined);
      if (response.status === 401) {
        const hadSession = this.session !== null;
        this.session = null;
        discardLegacyTokens();
        localStorage.removeItem(SESSION_MARKER);
        if (hadSession) window.dispatchEvent(new Event('atlas-session-ended'));
        return null;
      }
      const updated = await result<AuthResponse>(response);
      if (this.session && this.session.sessionId !== updated.sessionId) {
        window.location.reload();
        throw new Error('The signed-in account has changed.');
      }
      return this.remember(updated);
    }).finally(() => { this.renewal = undefined; });
    return this.renewal;
  }

  logout() {
    return withSessionLock(async () => {
      if (this.session && localStorage.getItem(SESSION_MARKER) !== String(this.session.sessionId)) {
        window.location.reload();
        return;
      }
      await result<void>(await this.sessionRequest('/auth/logout'));
      this.session = null;
      discardLegacyTokens();
      localStorage.removeItem(SESSION_MARKER);
    });
  }

  private async request<T>(endpoint: string, options: RequestInit): Promise<T> {
    const original = this.session;
    const send = (token: string) => {
      const headers = new Headers(options.headers);
      headers.set('Content-Type', 'application/json');
      headers.set('Authorization', 'Bearer ' + token);
      return this.send(this.baseUrl + endpoint, { ...options, credentials: 'omit', headers });
    };
    if (!original || String(original.sessionId) !== localStorage.getItem(SESSION_MARKER)) {
      throw new Error('Your session has changed. Sign in again.');
    }
    let response = await send(original.accessToken);
    if (response.status === 401 && this.session?.sessionId === original.sessionId &&
        localStorage.getItem(SESSION_MARKER) === String(original.sessionId)) {
      const current = original === this.session ? await this.renew() : this.session;
      if (current?.sessionId === original.sessionId) response = await send(current.accessToken);
    }
    return result<T>(response);
  }

  async get<T>(endpoint: string, options?: RequestInit): Promise<T> {
    return this.request<T>(endpoint, { ...options, method: 'GET' });
  }

  async post<T>(
    endpoint: string,
    data?: unknown,
    options?: RequestInit
  ): Promise<T> {
    return this.request<T>(endpoint, {
      ...options,
      method: 'POST',
      body: JSON.stringify(data),
    });
  }

  async put<T>(
    endpoint: string,
    data?: unknown,
    options?: RequestInit
  ): Promise<T> {
    return this.request<T>(endpoint, {
      ...options,
      method: 'PUT',
      body: JSON.stringify(data),
    });
  }

  async delete<T>(endpoint: string, options?: RequestInit): Promise<T> {
    return this.request<T>(endpoint, { ...options, method: 'DELETE' });
  }
}

export const apiClient = new ApiClient(API_BASE_URL);
