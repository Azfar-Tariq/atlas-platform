'use client';

import { useCallback, useEffect, useState } from 'react';
import { Activity as ActivityIcon, ClipboardList, GitPullRequest, Users } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import {
  eligible,
  workspaceApi,
  type Ticket,
  type Workspace,
} from '@/lib/api/workspace';
import { MemberPanel } from './MemberPanel';
import { selectStyle, SubmissionForm, WorkflowEditor } from './WorkspaceForms';

const tabs = ['Requests', 'Workflows', 'Members', 'Activity'] as const;
const icons = [ClipboardList, GitPullRequest, Users, ActivityIcon];
const panel = 'min-w-0 rounded-xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6';
const heading = 'mb-4 text-lg font-semibold tracking-tight text-slate-900';
const label = (value: string) => value.toLowerCase().replace(/_/g, ' ');
const message = (err: unknown) =>
  err instanceof Error ? err.message : 'Could not reach the workspace';
const date = (value: string) =>
  new Date(value).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' });

export function WorkspaceBoard({ org, userId }: { org: number; userId: number }) {
  const [tab, setTab] = useState<(typeof tabs)[number]>('Requests');
  const [data, setData] = useState<Workspace | null>(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const [selected, setSelected] = useState(0);
  const [filter, setFilter] = useState('All');
  const [notes, setNotes] = useState<Record<number, string>>({});
  const load = useCallback(() => workspaceApi.read(org).then(
    workspace => {
      setData(workspace);
      setError('');
    },
    err => {
      setData(null);
      setError(message(err));
    },
  ), [org]);
  useEffect(() => {
    void load();
  }, [load]);
  async function mutate(action: () => Promise<number>, success: string) {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await action();
      await load();
      setNotice(success);
      return true;
    } catch (err) {
      const reason = message(err);
      await load();
      setError(reason);
      return false;
    } finally {
      setBusy(false);
    }
  }
  const definition = data?.definitions.find((d) => d.id === selected) || data?.definitions[0];
  const templates = new Map(data?.definitions.map((d) => [d.id, d]));
  const canReview = (t: Ticket) =>
    !!data &&
    !!templates.get(t.definitionId) &&
    eligible(data.role, userId, t, templates.get(t.definitionId)!);
  const visibleTickets = (data?.requests || []).filter(
    (t) => filter === 'All' || (filter === 'For review' ? canReview(t) : t.requesterId === userId),
  );
  const pending = data?.requests.filter((r) => r.status === 'PENDING').length || 0;
  const mine = data?.requests.filter((r) => r.requesterId === userId) || [];
  const updates =
    data?.events.filter(
      (e) =>
        e.requestId &&
        mine.some((r) => r.id === e.requestId) &&
        ['APPROVED', 'REJECTED', 'STAGE_APPROVED'].includes(e.action),
    ) || [];
  return (
    <div className="space-y-5">
      {error && (
        <div
          role="alert"
          className="rounded-lg border border-rose-200 bg-rose-50 p-3 text-rose-900"
        >
          {error}{' '}
          <Button variant="link" disabled={busy} onClick={load}>
            Refresh workspace
          </Button>
        </div>
      )}
      {notice && (
        <p role="status" className="rounded-lg bg-teal-50 p-3 text-teal-900">
          {notice}
        </p>
      )}
      {!data && !error && <p role="status">Loading workspace…</p>}
      {data && (
        <>
          <div className="grid grid-cols-3 gap-2 sm:gap-4">
            {[
              [pending, 'Pending'],
              [data.requests.filter(canReview).length, 'For your review'],
              [mine.length, 'Your requests'],
            ].map(([n, text]) => (
              <div key={text} className="rounded-xl border border-slate-200 bg-white p-3 sm:p-5">
                <strong className="block text-3xl text-teal-800">{n}</strong>
                <span className="text-sm text-slate-600">{text}</span>
              </div>
            ))}
          </div>
          {updates.length > 0 && (
            <details className="rounded-lg border border-teal-200 bg-teal-50 p-3">
              <summary className="cursor-pointer font-medium text-teal-900">
                Updates on your requests ({updates.length})
              </summary>
              {updates.map((e) => (
                <p key={e.id} className="mt-2 text-sm">
                  #{e.requestId} · {label(e.action)} · {e.detail}
                </p>
              ))}
            </details>
          )}
          <nav
            aria-label="Workspace sections"
            className="grid grid-cols-2 gap-1 rounded-lg bg-slate-200 p-1 sm:grid-cols-4"
          >
            {tabs.map((name, i) => {
              const Icon = icons[i];
              return (
                <button
                  key={name}
                  aria-current={tab === name ? 'page' : undefined}
                  className={
                    'flex items-center justify-center gap-2 rounded-md px-2 py-2 text-sm font-medium ' +
                    (tab === name ? 'bg-white text-teal-900 shadow-sm' : 'text-slate-700')
                  }
                  onClick={() => {
                    setTab(name);
                    setNotice('');
                  }}
                >
                  <Icon size={16} />
                  {name}
                </button>
              );
            })}
          </nav>
          {tab === 'Requests' && (
            <div className="grid items-start gap-5 lg:grid-cols-[minmax(0,1.65fr)_minmax(17rem,1fr)]">
              <section className={panel}>
                <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
                  <h2 className="text-lg font-semibold">Request queue</h2>
                  <select
                    aria-label="Filter requests"
                    className="rounded border p-2 text-sm"
                    value={filter}
                    onChange={(e) => setFilter(e.target.value)}
                  >
                    {['All', 'For review', 'My requests'].map((f) => (
                      <option key={f}>{f}</option>
                    ))}
                  </select>
                </div>
                {visibleTickets.length === 0 && (
                  <p className="text-sm text-slate-600">No requests in this view.</p>
                )}
                {visibleTickets.map((t) => {
                  const def = templates.get(t.definitionId)!;
                  return (
                    <details key={t.id} className="border-t py-3">
                      <summary className="cursor-pointer break-words text-sm">
                        <strong>
                          #{t.id} {def.title}
                        </strong>{' '}
                        <span
                          className={
                            'inline-block rounded px-2 py-1 text-xs font-semibold ' +
                            {
                              PENDING: 'bg-amber-100 text-amber-900',
                              APPROVED: 'bg-teal-100 text-teal-900',
                              REJECTED: 'bg-rose-100 text-rose-900',
                            }[t.status]
                          }
                        >
                          {label(t.status)}
                        </span>
                        <span className="mt-1 block text-slate-600">
                          {t.requester} · {date(t.createdAt)}
                        </span>
                      </summary>
                      <dl className="my-3 space-y-2 rounded-lg bg-slate-50 p-3 text-sm">
                        {def.fields.map((f) => (
                          <div key={f.label}>
                            <dt className="font-medium">{f.label}</dt>
                            <dd className="whitespace-pre-wrap break-words">
                              {t.answers[f.label] || '—'}
                            </dd>
                          </div>
                        ))}
                      </dl>
                      {t.status === 'PENDING' && (
                        <p className="mb-3 text-sm">
                          Stage {t.stage + 1} of {def.stages.length} · {label(def.stages[t.stage])}{' '}
                          approval
                        </p>
                      )}
                      {canReview(t) && (
                        <div className="space-y-2">
                          <label className="block text-sm">
                            Review note
                            <Input
                              maxLength={350}
                              value={notes[t.id] || ''}
                              onChange={(e) => setNotes({ ...notes, [t.id]: e.target.value })}
                            />
                          </label>
                          <div className="flex gap-2">
                            {(['APPROVE', 'REJECT'] as const).map((d) => (
                              <Button
                                key={d}
                                variant={d === 'APPROVE' ? 'default' : 'outline'}
                                disabled={busy || (d === 'REJECT' && !notes[t.id]?.trim())}
                                onClick={() =>
                                  mutate(
                                    () => workspaceApi.review(org, t, d, notes[t.id] || ''),
                                    'Decision recorded.',
                                  )
                                }
                              >
                                {d === 'APPROVE' ? 'Approve' : 'Reject'}
                              </Button>
                            ))}
                          </div>
                        </div>
                      )}
                    </details>
                  );
                })}
              </section>
              <section className={panel}>
                <h2 className={heading}>New request</h2>
                {data.role === 'VIEWER' ? (
                  <p>Viewer access is read-only.</p>
                ) : definition ? (
                  <div className="space-y-4">
                    <label className="block">
                      Workflow
                      <select
                        className={selectStyle}
                        value={definition.id}
                        onChange={(e) => setSelected(Number(e.target.value))}
                      >
                        {data.definitions.map((d) => (
                          <option value={d.id} key={d.id}>
                            {d.title}
                          </option>
                        ))}
                      </select>
                    </label>
                    <SubmissionForm
                      key={definition.id}
                      definition={definition}
                      busy={busy}
                      send={(a, k) =>
                        mutate(
                          () => workspaceApi.submit(org, definition.id, a, k),
                          'Request submitted.',
                        )
                      }
                    />
                  </div>
                ) : (
                  <p className="text-sm text-slate-600">
                    An owner or admin can publish the first request form in Workflows.
                  </p>
                )}
              </section>
            </div>
          )}
          {tab === 'Workflows' && (
            <div className="grid items-start gap-5 lg:grid-cols-2">
              <section className={panel}>
                <h2 className={heading}>Published workflows</h2>
                {!data.definitions.length && <p>No workflows published yet.</p>}
                {data.definitions.map((d) => (
                  <div key={d.id} className="border-t py-3">
                    <strong>{d.title}</strong>
                    <p className="text-sm">
                      {d.fields.length} fields · {d.stages.map(label).join(' → ')}
                    </p>
                  </div>
                ))}
              </section>
              {['OWNER', 'ADMIN'].includes(data.role) && (
                <section className={panel}>
                  <h2 className={heading}>Define a workflow</h2>
                  <WorkflowEditor
                    busy={busy}
                    publish={(d) =>
                      mutate(() => workspaceApi.publish(org, d), 'Workflow published.')
                    }
                  />
                </section>
              )}
            </div>
          )}
          {tab === 'Members' && (
            <MemberPanel org={org} workspace={data} userId={userId} busy={busy} mutate={mutate} />
          )}
          {tab === 'Activity' && (
            <section className={panel}>
              <h2 className={heading}>Recent audit events</h2>
              {!data.events.length && <p>No activity recorded yet.</p>}
              <ol>
                {data.events.map((e) => (
                  <li className="border-t py-3 text-sm" key={e.id}>
                    <strong className="capitalize">{label(e.action)}</strong>
                    {e.requestId && ' · #' + e.requestId}
                    <p className="break-words">{e.detail}</p>
                    <p className="text-slate-600">
                      {e.actor} · {date(e.createdAt)}
                    </p>
                  </li>
                ))}
              </ol>
            </section>
          )}
        </>
      )}
    </div>
  );
}
