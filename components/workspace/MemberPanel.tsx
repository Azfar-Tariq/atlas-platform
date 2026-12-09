import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { workspaceApi, type Role, type Workspace } from '@/lib/api/workspace';
import { selectStyle } from './WorkspaceForms';

type Action = { user: number; name: string; kind: 'remove' | 'transfer' };
type Props = {
  org: number;
  workspace: Workspace;
  userId: number;
  busy: boolean;
  mutate: (action: () => Promise<number>, success: string) => Promise<boolean>;
};
const panel = 'min-w-0 rounded-xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6';

export function MemberPanel({ org, workspace, userId, busy, mutate }: Props) {
  const [email, setEmail] = useState('');
  const [role, setRole] = useState<Role>('MEMBER');
  const [action, setAction] = useState<Action | null>(null);
  const owner = workspace.role === 'OWNER';

  return (
    <div className="grid items-start gap-5 lg:grid-cols-[3fr_2fr]">
      <section className={panel}>
        <h2 className="mb-4 text-lg font-semibold">Workspace members</h2>
        <ul className="divide-y">
          {workspace.members.map(member => (
            <li key={member.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
              <div className="min-w-0">
                <p className="break-words font-medium">{member.name}</p>
                <p className="text-sm capitalize text-slate-600">{member.role.toLowerCase()}</p>
              </div>
              {owner && member.id !== userId && (
                <div className="flex flex-wrap gap-2">
                  {member.role !== 'OWNER' && <Button size="sm" variant="outline" disabled={busy}
                    aria-label={`Transfer ownership to ${member.name}`}
                    onClick={() => setAction({ user: member.id, name: member.name, kind: 'transfer' })}>
                    Transfer ownership
                  </Button>}
                  <Button size="sm" variant="ghost" className="text-rose-700" disabled={busy}
                    aria-label={`Remove ${member.name}`}
                    onClick={() => setAction({ user: member.id, name: member.name, kind: 'remove' })}>
                    Remove
                  </Button>
                </div>
              )}
            </li>
          ))}
        </ul>
        {owner && action && (
          <div className="mt-4 space-y-3 rounded-lg border bg-slate-50 p-4">
            <p>{action.kind === 'remove'
              ? `Remove ${action.name} from this workspace? Their requests and activity will be retained.`
              : `Make ${action.name} the owner? Your role will change to administrator.`}</p>
            <div className="flex flex-wrap gap-2">
              <Button disabled={busy} onClick={async () => {
                if (await mutate(() => workspaceApi[action.kind](org, action.user),
                  action.kind === 'remove' ? 'Member removed.' : 'Ownership transferred.')) setAction(null);
              }}>{action.kind === 'remove' ? 'Confirm removal' : 'Confirm transfer'}</Button>
              <Button variant="outline" disabled={busy} onClick={() => setAction(null)}>Cancel</Button>
            </div>
          </div>
        )}
      </section>
      {owner && (
        <section className={panel}>
          <h2 className="text-lg font-semibold">Invite a member</h2>
          <p className="mb-4 mt-1 text-sm text-slate-600">The recipient has 48 hours to accept by email.
            Sending another invitation replaces the previous code.</p>
          <form className="space-y-3" onSubmit={async e => {
            e.preventDefault();
            if (await mutate(() => workspaceApi.invite(org, email, role), 'Invitation sent.')) setEmail('');
          }}>
            <label className="block">Account email<Input type="email" required maxLength={255}
              value={email} onChange={e => setEmail(e.target.value)} /></label>
            <label className="block">Membership role
              <select className={selectStyle} value={role} onChange={e => setRole(e.target.value as Role)}>
                <option value="MEMBER">Member</option><option value="ADMIN">Admin</option><option value="VIEWER">Viewer</option>
              </select>
            </label>
            <Button disabled={busy}>Send invitation</Button>
          </form>
        </section>
      )}
    </div>
  );
}
