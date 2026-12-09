import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { workspaceApi } from '@/lib/api/workspace';

export function JoinWorkspace({ joined }: { joined: (org: number) => Promise<void> }) {
  const [code, setCode] = useState('');
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  return (
    <details className="mt-6 rounded-lg border bg-white px-4 py-3">
      <summary className="cursor-pointer font-medium">Join a workspace</summary>
      <form className="mt-3 max-w-lg space-y-3" onSubmit={async e => {
        e.preventDefault();
        setBusy(true);
        setMessage('');
        try {
          const org = await workspaceApi.accept(code.trim());
          setCode('');
          setMessage('Invitation accepted.');
          await joined(org);
        } catch (error) {
          setMessage(error instanceof Error ? error.message : 'Could not join the workspace.');
        } finally { setBusy(false); }
      }}>
        <label className="block">Invitation code<Input required autoComplete="off" spellCheck={false}
          value={code} onChange={e => setCode(e.target.value)} /></label>
        <Button disabled={busy}>Accept invitation</Button>
        {message && <p role="status">{message}</p>}
      </form>
    </details>
  );
}
