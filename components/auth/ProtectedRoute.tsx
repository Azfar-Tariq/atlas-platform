'use client';

import { useEffect } from 'react';
import { useRouter } from 'next/navigation';
import { useAuth } from '@/contexts/AuthContext';
import { Button } from '@/components/ui/button';

export function ProtectedRoute({ children }: { children: React.ReactNode }) {
  const { user, loading, status, sessionError, retryRestore } = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (status === 'unauthenticated') {
      router.push('/login');
    }
  }, [status, router]);

  if (loading || status === 'restoring') {
    return (
      <div className="flex items-center justify-center min-h-screen">
        <div className="text-center">
          <div className="animate-spin rounded-full h-12 w-12 border-b-2 border-gray-900 mx-auto"></div>
          <p className="mt-4 text-gray-600">Checking your session…</p>
        </div>
      </div>
    );
  }

  if (status === 'reconnecting' || status === 'recovering') {
    const autoRetrying = status === 'reconnecting';
    return (
      <div className="flex items-center justify-center min-h-screen px-4">
        <div
          role="alert"
          className="w-full max-w-md rounded-xl border border-amber-200 bg-amber-50 p-6 text-amber-950"
        >
          <h1 className="text-lg font-semibold">Reconnecting to Atlas</h1>
          <p className="mt-2 text-sm">{sessionError || 'Your session could not be verified yet.'}</p>
          <p className="mt-3 text-sm">
            {autoRetrying
              ? 'Retrying automatically…'
              : 'Your sign-in is not affected. Try again when the connection recovers.'}
          </p>
          <Button
            className="mt-4"
            disabled={autoRetrying}
            onClick={() => { void retryRestore(); }}
          >
            {autoRetrying ? 'Retrying…' : 'Try again'}
          </Button>
        </div>
      </div>
    );
  }

  if (!user) {
    return null;
  }

  return <>{children}</>;
}
