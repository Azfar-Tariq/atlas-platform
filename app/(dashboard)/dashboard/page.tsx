'use client';

import { useState } from 'react';
import { Layers3, LogOut } from 'lucide-react';
import { ProtectedRoute } from '@/components/auth/ProtectedRoute';
import { useAuth } from '@/contexts/AuthContext';
import { Button } from '@/components/ui/button';
import { JoinWorkspace } from '@/components/workspace/JoinWorkspace';
import { WorkspaceBoard } from '@/components/workspace/WorkspaceBoard';

function DashboardContent() {
  const { user, logout, refreshUser } = useAuth();
  const [selected, setSelected] = useState(0);
  const [signingOut, setSigningOut] = useState(false);
  const [signOutError, setSignOutError] = useState('');
  async function signOut() {
    setSigningOut(true);
    setSignOutError('');
    try {
      await logout();
    } catch {
      setSignOutError('Sign-out could not be confirmed. Check your connection and try again.');
    } finally {
      setSigningOut(false);
    }
  }
  const organizations = user?.organizations || [];
  const org = organizations.find((o) => o.organizationId === selected) || organizations[0];

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      <header className="border-b border-slate-800 bg-slate-950 text-white">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-4 px-4 py-4 sm:px-8">
          <span className="flex items-center gap-3 text-xl font-semibold tracking-tight">
            <Layers3 className="text-teal-300" />
            Atlas
          </span>
          <div className="flex items-center gap-3">
            <span className="hidden text-sm text-slate-300 sm:inline">
              {user?.firstName} {user?.lastName}
            </span>
            <Button variant="ghost" onClick={signOut} disabled={signingOut}>
              <LogOut size={16} className="mr-2" />
              Sign out
            </Button>
          </div>
        </div>
      </header>
      <main className="mx-auto max-w-6xl px-4 pb-12 sm:px-8">
        {signOutError && <p role="alert" className="pt-4 text-red-700">{signOutError}</p>}
        <div className="flex flex-wrap items-end justify-between gap-4 py-8">
          <div>
            <p className="mb-1 text-sm font-semibold text-teal-700">Organization workspace</p>
            <h1 className="break-words text-3xl font-semibold tracking-tight sm:text-4xl">
              {org?.organizationName || 'Workspace unavailable'}
            </h1>
          </div>
          {organizations.length > 1 && (
            <label className="max-w-full text-sm">
              Switch organization
              <select
                className="ml-2 max-w-full rounded-md border bg-white p-2"
                value={org?.organizationId}
                onChange={(e) => setSelected(Number(e.target.value))}
              >
                {organizations.map((o) => (
                  <option key={o.id} value={o.organizationId}>
                    {o.organizationName}
                  </option>
                ))}
              </select>
            </label>
          )}
        </div>
        {org && user ? (
          <WorkspaceBoard key={org.organizationId} org={org.organizationId} userId={user.id} />
        ) : (
          <p>Your account needs an active organization membership.</p>
        )}
        <JoinWorkspace joined={async organizationId => {
          await refreshUser();
          setSelected(organizationId);
        }} />
      </main>
    </div>
  );
}

export default function DashboardPage() {
  return (
    <ProtectedRoute>
      <DashboardContent />
    </ProtectedRoute>
  );
}
