import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiClient, SESSION_MARKER } from '@/lib/api/client';
import { ApiError } from '@/lib/api/errors';
import type { AuthResponse, User } from '@/lib/api/auth';

const BASE_URL = 'http://atlas.test/api/v1';

const user: User = {
  id: 1,
  email: 'owner@example.test',
  firstName: 'Owner',
  lastName: 'Tester',
  status: 'ACTIVE',
  emailVerified: true,
  organizations: [],
  createdAt: '2026-01-01T00:00:00Z',
};

function authResponse(overrides: Partial<AuthResponse> = {}): AuthResponse {
  return {
    accessToken: 'token-1',
    sessionId: 1,
    tokenType: 'Bearer',
    expiresIn: 900,
    user,
    ...overrides,
  };
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('ApiClient', () => {
  let client: ApiClient;
  let fetchMock: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    client = new ApiClient(BASE_URL);
    fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
  });

  async function signIn() {
    fetchMock.mockResolvedValueOnce(json(authResponse()));
    await client.signIn('/auth/login', { email: user.email, password: 'secret' });
  }

  it('keeps successful responses and session side effects unchanged', async () => {
    localStorage.setItem('accessToken', 'legacy-access');
    localStorage.setItem('refreshToken', 'legacy-refresh');
    fetchMock.mockResolvedValueOnce(json(authResponse()));

    const response = await client.signIn('/auth/login', {
      email: user.email,
      password: 'secret',
    });

    expect(response.accessToken).toBe('token-1');
    expect(localStorage.getItem(SESSION_MARKER)).toBe('1');
    expect(localStorage.getItem('accessToken')).toBeNull();
    expect(localStorage.getItem('refreshToken')).toBeNull();

    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe(`${BASE_URL}/auth/login`);
    expect(init.credentials).toBe('include');
    expect(new Headers(init.headers).get('X-Atlas-Session')).toBe('1');
  });

  it('sends the bearer token and parses successful payloads', async () => {
    await signIn();
    fetchMock.mockResolvedValueOnce(json({ ok: true }));

    await expect(client.get('/workspaces/1')).resolves.toEqual({ ok: true });

    const [, init] = fetchMock.mock.calls[1] as [string, RequestInit];
    expect(init.credentials).toBe('omit');
    expect(new Headers(init.headers).get('Authorization')).toBe('Bearer token-1');
  });

  it('preserves HTTP status and server messages for JSON errors', async () => {
    await signIn();
    fetchMock.mockResolvedValueOnce(
      json({ status: 409, message: 'This request moved to another stage' }, 409),
    );

    const error = await client.get('/workspaces/1').catch((caught: unknown) => caught);

    expect(error).toBeInstanceOf(ApiError);
    const apiError = error as ApiError;
    expect(apiError.isHttpError).toBe(true);
    expect(apiError.status).toBe(409);
    expect(apiError.isConflict).toBe(true);
    expect(apiError.message).toBe('This request moved to another stage');
  });

  it('classifies authentication, permission and rate-limit failures', async () => {
    await signIn();
    fetchMock
      .mockResolvedValueOnce(json({ message: 'Forbidden' }, 403))
      .mockResolvedValueOnce(json({ message: 'Slow down' }, 429));

    const forbidden = await client.get('/a').catch((caught: unknown) => caught);
    const limited = await client.get('/b').catch((caught: unknown) => caught);

    expect((forbidden as ApiError).isForbidden).toBe(true);
    expect((forbidden as ApiError).isRetryable).toBe(false);
    expect((limited as ApiError).isRateLimited).toBe(true);
    expect((limited as ApiError).isRetryable).toBe(true);
  });

  it('falls back gracefully when the error body is not JSON', async () => {
    await signIn();
    fetchMock.mockResolvedValueOnce(
      new Response('<html>Bad Gateway</html>', {
        status: 502,
        headers: { 'Content-Type': 'text/html' },
      }),
    );

    const error = await client.get('/workspaces/1').catch((caught: unknown) => caught);

    const apiError = error as ApiError;
    expect(apiError.status).toBe(502);
    expect(apiError.message).toBe('Request failed (HTTP 502)');
    expect(apiError.body).toBe('<html>Bad Gateway</html>');
    expect(apiError.isServerError).toBe(true);
    expect(apiError.isRetryable).toBe(true);
  });

  it('falls back gracefully when the error body is empty', async () => {
    await signIn();
    fetchMock.mockResolvedValueOnce(new Response(null, { status: 403 }));

    const error = await client.get('/workspaces/1').catch((caught: unknown) => caught);

    const apiError = error as ApiError;
    expect(apiError.status).toBe(403);
    expect(apiError.message).toBe('Request failed (HTTP 403)');
    expect(apiError.body).toBeNull();
  });

  it('distinguishes network failures from HTTP failures', async () => {
    await signIn();
    const cause = new TypeError('Failed to fetch');
    fetchMock.mockRejectedValueOnce(cause);

    const error = await client.get('/workspaces/1').catch((caught: unknown) => caught);

    const apiError = error as ApiError;
    expect(apiError).toBeInstanceOf(ApiError);
    expect(apiError.isNetworkError).toBe(true);
    expect(apiError.isHttpError).toBe(false);
    expect(apiError.status).toBeNull();
    expect(apiError.isRetryable).toBe(true);
    expect(apiError.cause).toBe(cause);
  });

  it('renews the session once after a 401 and retries with the new token', async () => {
    await signIn();
    fetchMock
      .mockResolvedValueOnce(json({ message: 'Unauthorized' }, 401))
      .mockResolvedValueOnce(json(authResponse({ accessToken: 'token-2' })))
      .mockResolvedValueOnce(json({ ok: true }));

    await expect(client.get('/workspaces/1')).resolves.toEqual({ ok: true });

    expect(fetchMock).toHaveBeenCalledTimes(4);
    expect(fetchMock.mock.calls[2][0]).toBe(`${BASE_URL}/auth/refresh`);
    const [, retryInit] = fetchMock.mock.calls[3] as [string, RequestInit];
    expect(new Headers(retryInit.headers).get('Authorization')).toBe('Bearer token-2');
  });

  it('shares one refresh request between concurrent renewals', async () => {
    await signIn();
    let resolveRefresh: (response: Response) => void = () => {};
    fetchMock.mockImplementationOnce(
      () => new Promise<Response>((resolve) => { resolveRefresh = resolve; }),
    );

    const first = client.renew();
    const second = client.renew();

    expect(fetchMock).toHaveBeenCalledTimes(2);
    resolveRefresh(json(authResponse({ accessToken: 'token-2' })));

    const [a, b] = await Promise.all([first, second]);
    expect(a?.accessToken).toBe('token-2');
    expect(b?.accessToken).toBe('token-2');
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it('clears the session when renewal is rejected', async () => {
    await signIn();
    localStorage.setItem(SESSION_MARKER, '1');
    fetchMock
      .mockResolvedValueOnce(json({ message: 'Unauthorized' }, 401))
      .mockResolvedValueOnce(json({ message: 'Session expired' }, 401));

    const error = await client.get('/workspaces/1').catch((caught: unknown) => caught);

    const apiError = error as ApiError;
    expect(apiError.isUnauthorized).toBe(true);
    expect(localStorage.getItem(SESSION_MARKER)).toBeNull();
  });

  it('returns undefined for 204 responses', async () => {
    await signIn();
    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }));

    await expect(client.delete('/workspaces/1/members/2')).resolves.toBeUndefined();
  });
});
