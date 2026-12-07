import { useRef, useState } from 'react';
import { Link } from 'react-router';
import { KeyRound } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { Notice } from '@/components/ui/Notice';
import { Skeleton } from '@/components/ui/Skeleton';
import { ErrorState } from '@/components/ui/States';
import { useToast } from '@/components/ui/toastContext';
import { useAiKey, useAiProviders, useDeleteAiKey, useTestAiKey } from '@/hooks/useAiKey';
import { keySummary } from '@/lib/aiKey';
import { describeError } from '@/lib/errorCopy';
import { formatDateTime } from '@/lib/format';
import { AiKeyForm } from './AiKeyForm';

interface AiKeyManagerProps {
  /**
   * `compact`: the Ask AI tab (the setup card without a key; one line with Change and Remove with one; a banner while the key is
   * rejected). `settings`: Settings → AI provider key (the same actions, plus Test and the last checked and used times).
   */
  variant: 'compact' | 'settings';
}

/** The user's own provider key: add it, see which one is in use, change, test or remove it. The key itself is never shown. */
export function AiKeyManager({ variant }: AiKeyManagerProps) {
  const key = useAiKey();
  const providers = useAiProviders();
  const remove = useDeleteAiKey();
  const test = useTestAiKey();
  const { showToast } = useToast();
  const [changing, setChanging] = useState(false);
  const summaryRef = useRef<HTMLParagraphElement>(null);

  if (key.isPending || providers.isPending) {
    return (
      <div className="grid gap-xs" role="status" aria-label="Loading your AI provider key">
        <Skeleton className="h-6 w-64" />
        {variant === 'settings' ? <Skeleton className="h-10 w-full" /> : null}
      </div>
    );
  }
  if ((key.isError && !key.data) || (providers.isError && !providers.data)) {
    return <ErrorState compact error={key.error ?? providers.error} onRetry={() => void Promise.all([key.refetch(), providers.refetch()])} />;
  }
  const view = key.data;
  const list = providers.data ?? [];

  const afterSave = () => {
    setChanging(false);
    showToast('Key saved. Ask AI uses it from now on.', 'success');
    window.requestAnimationFrame(() => summaryRef.current?.focus());
  };

  if (!view?.configured || changing) {
    const form = (
      <AiKeyForm
        providers={list}
        current={view}
        titleAs={variant === 'settings' ? 'h3' : 'h2'}
        onSaved={afterSave}
        onCancel={view?.configured ? () => setChanging(false) : undefined}
      />
    );
    return variant === 'compact' ? <div className="rounded-card border border-rule p-md" data-key-setup>{form}</div> : form;
  }

  const summary = keySummary(view);
  const rejected = view.status === 'INVALID';
  const removeError = remove.error ? describeError(remove.error) : null;
  const testError = test.error ? describeError(test.error) : null;

  const actions = (
    <div className="flex flex-wrap items-center gap-xs">
      {variant === 'settings' ? (
        <Button size="sm" loading={test.isPending} onClick={() => test.mutate()}>
          Test key
        </Button>
      ) : null}
      <Button size="sm" variant={variant === 'settings' ? 'secondary' : 'quiet'} onClick={() => setChanging(true)}>
        Change
      </Button>
      <Button
        size="sm"
        variant="quiet"
        loading={remove.isPending}
        onClick={() =>
          remove.mutate(undefined, {
            onSuccess: () => showToast('Key removed. Ask AI is off until you add a key again.'),
          })
        }
      >
        Remove
      </Button>
    </div>
  );

  return (
    <div className="grid gap-sm" data-testid="ai-key-status">
      {rejected ? (
        <Notice
          tone="error"
          title="Your API key was rejected"
          action={
            <Button size="sm" variant="primary" onClick={() => setChanging(true)}>
              Update key
            </Button>
          }
        >
          Your provider refused the saved key (it may have been revoked or expired). Paste a new key to keep asking questions.
        </Notice>
      ) : null}
      <div className="flex flex-wrap items-center justify-between gap-sm">
        <p ref={summaryRef} tabIndex={-1} className="flex items-center gap-xs text-sm text-ink">
          <KeyRound size={16} aria-hidden="true" />
          <span>{summary}</span>
          {view.model ? <span className="text-muted">· model <span className="num">{view.model}</span></span> : null}
          {rejected ? <span className="chip" data-tone="warn">Rejected</span> : null}
        </p>
        {actions}
      </div>
      {variant === 'settings' ? (
        <dl className="grid grid-cols-[auto_1fr] gap-x-md gap-y-3xs text-sm">
          <dt className="text-muted">Last checked</dt>
          <dd className="text-ink-2">{view.lastCheckedAt ? formatDateTime(view.lastCheckedAt) : 'Never'}</dd>
          <dt className="text-muted">Last used</dt>
          <dd className="text-ink-2">{view.lastUsedAt ? formatDateTime(view.lastUsedAt) : 'Not used yet'}</dd>
        </dl>
      ) : null}
      {testError ? <Notice tone="error" title={testError.title}>{testError.message}</Notice> : null}
      {test.isSuccess && !test.isPending ? (
        <p className="text-sm text-ink-2" role="status">
          {test.data.status === 'VALID' ? 'The provider accepted your key.' : 'The provider rejected your key.'}
        </p>
      ) : null}
      {removeError ? <Notice tone="error" title={removeError.title}>{removeError.message}</Notice> : null}
      {variant === 'compact' ? (
        <p className="text-xs text-muted">
          Questions use your own provider quota.{' '}
          <Link className="link" to="/settings#ai-key">
            Manage in Settings
          </Link>
        </p>
      ) : null}
    </div>
  );
}
