import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '@/lib/api/errors';
import { AuthProvider, useAuth } from '@/contexts/AuthContext';
import type { AuthResponse, User } from '@/lib/api/auth';

const { push } = vi.hoisted(() => ({ push: vi.fn() }));

vi.mock('next/navigation', () => ({
  useRouter: () => ({ push }),
}));

vi.mock('@/lib/api/auth', () => ({
  authApi: {
    restore: vi.fn(),
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
  },
}));

import { authApi } from '@/lib/api/auth';

const restore = vi.mocked(authApi.restore);
const login = vi.mocked(authApi.login);

const user: User = {
  id: 7,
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
    sessionId: 11,
    tokenType: 'Bearer',
    expiresIn: 900,
    user,
    ...overrides,
  };
}

function Probe() {
  const { status, user: current, sessionError, retryRestore, login } = useAuth();
  return (
    <div>
      <span data-testid="status">{status}</span>
      <span data-testid="user">{current?.email ?? 'none'}</span>
      <span data-testid="error">{sessionError}</span>
      <button onClick={() => { void retryRestore(); }}>retry</button>
      <button onClick={() => { void login({ email: user.email, password: 'secret' }); }}>login</button>
    </div>
  );
}

function renderProvider() {
  return render(
    <AuthProvider>
      <Probe />
    </AuthProvider>,
  );
}

async function flushMicrotasks() {
  await act(async () => {
    await Promise.resolve();
    await Promise.resolve();
    await Promise.resolve();
  });
}

async function elapse(ms: number) {
  await act(async () => {
    await vi.advanceTimersByTimeAsync(ms);
  });
}

describe('AuthProvider session restoration', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    restore.mockReset();
    login.mockReset();
    push.mockReset();
    localStorage.clear();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('verifies the session and exposes the authenticated user', async () => {
    restore.mockResolvedValueOnce(authResponse());

    renderProvider();
    await flushMicrotasks();

    expect(screen.getByTestId('status')).toHaveTextContent('authenticated');
    expect(screen.getByTestId('user')).toHaveTextContent('owner@example.test');
    expect(restore).toHaveBeenCalledTimes(1);
    expect(localStorage.getItem('accessToken')).toBeNull();
    expect(localStorage.getItem('refreshToken')).toBeNull();
  });

  it('treats a confirmed invalid session as unauthenticated', async () => {
    restore.mockResolvedValueOnce(null);

    renderProvider();
    await flushMicrotasks();

    expect(screen.getByTestId('status')).toHaveTextContent('unauthenticated');
    expect(screen.getByTestId('user')).toHaveTextContent('none');
    expect(restore).toHaveBeenCalledTimes(1);
  });

  it('retries a network failure and recovers without signing the user out', async () => {
    restore
      .mockRejectedValueOnce(ApiError.network())
      .mockResolvedValueOnce(authResponse());

    renderProvider();
    await flushMicrotasks();

    expect(screen.getByTestId('status')).toHaveTextContent('reconnecting');
    expect(screen.getByTestId('error')).toHaveTextContent('Network request failed');

    await elapse(1000);

    expect(screen.getByTestId('status')).toHaveTextContent('authenticated');
    expect(screen.getByTestId('user')).toHaveTextContent('owner@example.test');
    expect(restore).toHaveBeenCalledTimes(2);
  });

  it('retries temporary server failures with backoff', async () => {
    restore
      .mockRejectedValueOnce(ApiError.fromHttp(503, { message: 'Service unavailable' }))
      .mockRejectedValueOnce(ApiError.fromHttp(500, { message: 'Server error' }))
      .mockResolvedValueOnce(authResponse());

    renderProvider();
    await flushMicrotasks();
    expect(screen.getByTestId('status')).toHaveTextContent('reconnecting');

    await elapse(1000);
    expect(screen.getByTestId('status')).toHaveTextContent('reconnecting');

    await elapse(2000);
    expect(screen.getByTestId('status')).toHaveTextContent('authenticated');
    expect(restore).toHaveBeenCalledTimes(3);
  });

  it('stops after the bounded retries and offers a manual retry', async () => {
    restore.mockRejectedValue(ApiError.network());

    renderProvider();
    await flushMicrotasks();
    await elapse(1000);
    await elapse(2000);
    await elapse(4000);

    expect(screen.getByTestId('status')).toHaveTextContent('recovering');
    expect(screen.getByTestId('error')).toHaveTextContent('Network request failed');
    expect(restore).toHaveBeenCalledTimes(4);

    restore.mockResolvedValueOnce(authResponse());
    fireEvent.click(screen.getByRole('button', { name: 'retry' }));
    await flushMicrotasks();

    expect(screen.getByTestId('status')).toHaveTextContent('authenticated');
    expect(restore).toHaveBeenCalledTimes(5);
  });

  it('recovers immediately from a non-retryable failure without claiming logout', async () => {
    restore.mockRejectedValueOnce(ApiError.fromHttp(403, { message: 'Forbidden' }));

    renderProvider();
    await flushMicrotasks();

    expect(screen.getByTestId('status')).toHaveTextContent('recovering');
    expect(screen.getByTestId('error')).toHaveTextContent('Forbidden');
    expect(restore).toHaveBeenCalledTimes(1);
    expect(push).not.toHaveBeenCalled();
  });

  it('does not redirect to login while verification is failing', async () => {
    restore.mockRejectedValue(ApiError.network());

    renderProvider();
    await flushMicrotasks();
    await elapse(1000);

    expect(push).not.toHaveBeenCalled();
  });

  it('reflects cross-tab session termination', async () => {
    restore.mockResolvedValueOnce(authResponse());

    renderProvider();
    await flushMicrotasks();
    expect(screen.getByTestId('status')).toHaveTextContent('authenticated');

    act(() => {
      window.dispatchEvent(new Event('atlas-session-ended'));
    });

    expect(screen.getByTestId('status')).toHaveTextContent('unauthenticated');
    expect(screen.getByTestId('user')).toHaveTextContent('none');
  });

  it('lets a fresh login supersede a pending restoration retry', async () => {
    restore.mockRejectedValueOnce(ApiError.network());
    login.mockResolvedValueOnce(authResponse());

    renderProvider();
    await flushMicrotasks();
    expect(screen.getByTestId('status')).toHaveTextContent('reconnecting');

    fireEvent.click(screen.getByRole('button', { name: 'login' }));
    await flushMicrotasks();
    expect(screen.getByTestId('status')).toHaveTextContent('authenticated');
    expect(push).toHaveBeenCalledWith('/dashboard');

    await elapse(1000);
    expect(screen.getByTestId('status')).toHaveTextContent('authenticated');
    expect(restore).toHaveBeenCalledTimes(1);
  });
});
