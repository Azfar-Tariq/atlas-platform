'use client';

import React, { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { SESSION_MARKER } from '@/lib/api/client';
import { isApiError, isRetryableApiError } from '@/lib/api/errors';
import { useRouter } from 'next/navigation';
import { authApi, User, LoginRequest, RegisterRequest } from '@/lib/api/auth';

/**
 * - restoring: the session has not been verified yet.
 * - authenticated: the server confirmed a live session for `user`.
 * - unauthenticated: the server confirmed there is no usable session.
 * - reconnecting: verification failed transiently and retries are scheduled.
 * - recovering: verification failed and the user must retry manually.
 */
export type SessionStatus =
  | 'restoring'
  | 'authenticated'
  | 'unauthenticated'
  | 'reconnecting'
  | 'recovering';

/** Bounded retry schedule for transient session-restoration failures. */
export const RESTORE_RETRY_DELAYS_MS = [1000, 2000, 4000] as const;

export interface AuthContextType {
  user: User | null;
  loading: boolean;
  status: SessionStatus;
  sessionError: string;
  retryRestore: () => Promise<void>;
  login: (data: LoginRequest) => Promise<void>;
  register: (data: RegisterRequest) => Promise<void>;
  logout: () => Promise<void>;
  refreshUser: () => Promise<void>;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

function wait(ms: number) {
  return new Promise<void>((resolve) => {
    setTimeout(resolve, ms);
  });
}

function restoreFailureMessage(error: unknown): string {
  if (isApiError(error)) return error.message;
  return 'Your session could not be verified. Try again.';
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [status, setStatus] = useState<SessionStatus>('restoring');
  const [sessionError, setSessionError] = useState('');
  const router = useRouter();
  const attemptToken = useRef(0);

  const restoreSession = useCallback(async (isCancelled: () => boolean = () => false) => {
    const attemptId = ++attemptToken.current;
    const isCurrent = () => !isCancelled() && attemptId === attemptToken.current;
    for (let attempt = 0; ; attempt += 1) {
      if (!isCurrent()) return;
      try {
        const session = await authApi.restore();
        if (!isCurrent()) return;
        setUser(session?.user ?? null);
        setSessionError('');
        setStatus(session?.user ? 'authenticated' : 'unauthenticated');
        return;
      } catch (error) {
        if (!isCurrent()) return;
        setSessionError(restoreFailureMessage(error));
        if (!isRetryableApiError(error) || attempt >= RESTORE_RETRY_DELAYS_MS.length) {
          setStatus('recovering');
          return;
        }
        setStatus('reconnecting');
        await wait(RESTORE_RETRY_DELAYS_MS[attempt]);
      }
    }
  }, []);

  useEffect(() => {
    let cancelled = false;
    function onStorage(event: StorageEvent) {
      if (event.storageArea === localStorage && event.key === SESSION_MARKER) window.location.reload();
    }
    function onSessionEnded() {
      attemptToken.current += 1;
      setUser(null);
      setStatus('unauthenticated');
      setSessionError('');
    }
    window.addEventListener('storage', onStorage);
    window.addEventListener('atlas-session-ended', onSessionEnded);
    queueMicrotask(() => { void restoreSession(() => cancelled); });
    return () => {
      cancelled = true;
      window.removeEventListener('storage', onStorage);
      window.removeEventListener('atlas-session-ended', onSessionEnded);
    };
  }, [restoreSession]);

  const retryRestore = useCallback(async () => {
    setUser(null);
    setSessionError('');
    setStatus('restoring');
    await restoreSession();
  }, [restoreSession]);

  const refreshUser = async () => {
    attemptToken.current += 1;
    const session = await authApi.restore();
    setUser(session?.user ?? null);
    setStatus(session?.user ? 'authenticated' : 'unauthenticated');
    setSessionError('');
  };

  const login = async (data: LoginRequest) => {
    const response = await authApi.login(data);
    attemptToken.current += 1;
    setUser(response.user);
    setStatus('authenticated');
    setSessionError('');
    router.push('/dashboard');
  };

  const register = async (data: RegisterRequest) => {
    const response = await authApi.register(data);
    attemptToken.current += 1;
    setUser(response.user);
    setStatus('authenticated');
    setSessionError('');
    router.push('/dashboard');
  };

  const logout = async () => {
    await authApi.logout();
    attemptToken.current += 1;
    setUser(null);
    setStatus('unauthenticated');
    setSessionError('');
    router.push('/login');
  };

  return (
    <AuthContext.Provider value={{
      user,
      loading: status === 'restoring',
      status,
      sessionError,
      retryRestore,
      login,
      register,
      logout,
      refreshUser,
    }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (context === undefined) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
}
