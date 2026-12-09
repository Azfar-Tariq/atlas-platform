'use client';

import { useState, type FormEvent } from 'react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { type Definition, type Field, type Role } from '@/lib/api/workspace';

export const selectStyle = 'w-full rounded-md border border-slate-300 bg-white px-3 py-2 text-sm';
const initialField = (): Field => ({ label: '', type: 'TEXT', required: true });

export function WorkflowEditor({
  publish,
  busy,
}: {
  publish: (form: Omit<Definition, 'id'>) => Promise<boolean>;
  busy: boolean;
}) {
  const [title, setTitle] = useState('');
  const [fields, setFields] = useState([initialField()]);
  const [stages, setStages] = useState<Role[]>(['ADMIN']);
  const update = (index: number, changes: Partial<Field>) =>
    setFields(fields.map((field, i) => (i === index ? { ...field, ...changes } : field)));
  async function submit(e: FormEvent) {
    e.preventDefault();
    if (
      await publish({
        title: title.trim(),
        fields: fields.map((f) => ({ ...f, label: f.label.trim() })),
        stages,
      })
    ) {
      setTitle('');
      setFields([initialField()]);
      setStages(['ADMIN']);
    }
  }
  return (
    <form onSubmit={submit} className="space-y-5">
      <label className="block">
        Workflow name
        <Input required maxLength={100} value={title} onChange={(e) => setTitle(e.target.value)} />
      </label>
      <fieldset className="space-y-3">
        <legend className="font-semibold">Request fields</legend>
        {fields.map((field, i) => (
          <div key={i} className="grid gap-3 rounded-lg bg-slate-50 p-3 sm:grid-cols-2">
            <label>
              Field {i + 1} label
              <Input
                required
                maxLength={80}
                value={field.label}
                onChange={(e) => update(i, { label: e.target.value })}
              />
            </label>
            <label>
              Field type
              <select
                className={selectStyle}
                value={field.type}
                onChange={(e) => update(i, { type: e.target.value as Field['type'] })}
              >
                <option value="TEXT">Text</option>
                <option value="NUMBER">Number</option>
                <option value="DATE">Date</option>
              </select>
            </label>
            <label className="flex items-center gap-2">
              <input
                type="checkbox"
                checked={field.required}
                onChange={(e) => update(i, { required: e.target.checked })}
              />
              Required
            </label>
            {fields.length > 1 && (
              <Button
                type="button"
                variant="ghost"
                onClick={() => setFields(fields.filter((_, n) => n !== i))}
              >
                Remove field {i + 1}
              </Button>
            )}
          </div>
        ))}
        <Button
          type="button"
          variant="outline"
          disabled={fields.length >= 16}
          onClick={() => setFields([...fields, initialField()])}
        >
          Add field
        </Button>
      </fieldset>
      <fieldset className="space-y-3">
        <legend className="font-semibold">Approval sequence</legend>
        {stages.map((stage, i) => (
          <div className="flex items-end gap-2" key={i}>
            <label className="flex-1">
              Stage {i + 1}
              <select
                className={selectStyle}
                value={stage}
                onChange={(e) =>
                  setStages(stages.map((r, n) => (n === i ? (e.target.value as Role) : r)))
                }
              >
                <option value="ADMIN">Admin or owner</option>
                <option value="OWNER">Owner</option>
              </select>
            </label>
            {stages.length > 1 && (
              <Button
                type="button"
                variant="ghost"
                onClick={() => setStages(stages.filter((_, n) => n !== i))}
              >
                Remove stage {i + 1}
              </Button>
            )}
          </div>
        ))}
        <Button
          type="button"
          variant="outline"
          disabled={stages.length >= 8}
          onClick={() => setStages([...stages, 'OWNER'])}
        >
          Add stage
        </Button>
      </fieldset>
      <Button disabled={busy}>Publish workflow</Button>
    </form>
  );
}

export function SubmissionForm({
  definition,
  send,
  busy,
}: {
  definition: Definition;
  send: (answers: Record<string, string>, key: string) => Promise<boolean>;
  busy: boolean;
}) {
  const [answers, setAnswers] = useState<Record<string, string>>({});
  const [key, setKey] = useState(() => crypto.randomUUID());
  async function submit(e: FormEvent) {
    e.preventDefault();
    if (await send(answers, key)) {
      setKey(crypto.randomUUID());
      setAnswers({});
    }
  }
  return (
    <form className="space-y-4" onSubmit={submit}>
      {definition.fields.map((f) => (
        <label className="block" key={f.label}>
          {f.label}
          {f.required ? '' : ' (optional)'}
          <Input
            required={f.required}
            maxLength={2000}
            type={{ TEXT: 'text', NUMBER: 'number', DATE: 'date' }[f.type]}
            step={f.type === 'NUMBER' ? 'any' : undefined}
            value={answers[f.label] || ''}
            onChange={(e) => {
              setKey(crypto.randomUUID());
              setAnswers({ ...answers, [f.label]: e.target.value });
            }}
          />
        </label>
      ))}
      <Button disabled={busy}>Submit request</Button>
    </form>
  );
}
