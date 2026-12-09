import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { AuthContextType } from '@/contexts/AuthContext';
import type { User } from '@/lib/api/auth';

const { push, retryRestore } = vi.hoisted(() => ({
  push: vi.fn(),
  retryRestore: vi.fn(),
}));

vi.mock('next/navigation', () => ({
  useRouter: () => ({ push }),
}));

vi.mock('@/contexts/AuthContext', () => ({
  useAuth: vi.fn(),
}));

import { useAuth } from '@/contexts/AuthContext';
import { ProtectedRoute } from '@/components/auth/ProtectedRoute';

const mockedUseAuth = vi.mocked(useAuth);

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

function auth(overrides: Partial<AuthContextType> = {}): AuthContextType {
  return {
    user: null,
    loading: false,
    status: 'unauthenticated',
    sessionError: '',
    retryRestore,
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
    refreshUser: vi.fn(),
    ...overrides,
  };
}

function renderProtected() {
  return render(
    <ProtectedRoute>
      <p>protected content</p>
    </ProtectedRoute>,
  );
}

describe('ProtectedRoute', () => {
  beforeEach(() => {
    push.mockReset();
    retryRestore.mockReset();
    mockedUseAuth.mockReset();
  });

  it('renders content once the session is verified', () => {
    mockedUseAuth.mockReturnValue(auth({ user, status: 'authenticated' }));

    renderProtected();

    expect(screen.getByText('protected content')).toBeInTheDocument();
    expect(push).not.toHaveBeenCalled();
  });

  it('redirects a confirmed unauthenticated visitor to login', () => {
    mockedUseAuth.mockReturnValue(auth({ status: 'unauthenticated' }));

    renderProtected();

    expect(push).toHaveBeenCalledWith('/login');
    expect(screen.queryByText('protected content')).not.toBeInTheDocument();
  });

  it('shows a verification state while the session is being restored', () => {
    mockedUseAuth.mockReturnValue(auth({ loading: true, status: 'restoring' }));

    renderProtected();

    expect(screen.getByText('Checking your session…')).toBeInTheDocument();
    expect(screen.queryByText('protected content')).not.toBeInTheDocument();
    expect(push).not.toHaveBeenCalled();
  });

  it('shows an automatic retry state for transient failures without redirecting', () => {
    mockedUseAuth.mockReturnValue(auth({
      status: 'reconnecting',
      sessionError: 'Network request failed. Check your connection and try again.',
    }));

    renderProtected();

    expect(screen.getByRole('alert')).toHaveTextContent('Reconnecting to Atlas');
    expect(screen.getByRole('alert')).toHaveTextContent('Network request failed');
    expect(screen.getByRole('button', { name: 'Retrying…' })).toBeDisabled();
    expect(screen.queryByText('protected content')).not.toBeInTheDocument();
    expect(push).not.toHaveBeenCalled();
  });

  it('offers a manual retry after the automatic retries are exhausted', () => {
    mockedUseAuth.mockReturnValue(auth({
      status: 'recovering',
      sessionError: 'Cannot reach the Atlas service.',
    }));

    renderProtected();

    const retry = screen.getByRole('button', { name: 'Try again' });
    expect(retry).toBeEnabled();
    expect(push).not.toHaveBeenCalled();

    fireEvent.click(retry);
    expect(retryRestore).toHaveBeenCalledTimes(1);
  });
});
