import { useEffect, useId, useReducer, useRef, useState } from 'react';
import { ChevronDown, ExternalLink, KeyRound } from 'lucide-react';
import type { AiKeyView, AiProviderInfo } from '@/api/types';
import { Button } from '@/components/ui/Button';
import { PasswordField, TextField } from '@/components/ui/Field';
import { Notice } from '@/components/ui/Notice';
import { useSaveAiKey } from '@/hooks/useAiKey';
import {
  buildKeyRequest,
  checkingAnnouncement,
  initialProvider,
  INITIAL_SETUP,
  KEY_STORAGE_NOTE,
  keyProblem,
  modelProblem,
  safeKeyUrl,
  setupReducer,
} from '@/lib/aiKey';
import { describeError } from '@/lib/errorCopy';

interface AiKeyFormProps {
  providers: readonly AiProviderInfo[];
  /** The stored key, to preselect its provider when changing it. */
  current: AiKeyView | undefined;
  /** Called with the stored view once the provider accepted the key and it was saved. */
  onSaved?: (view: AiKeyView) => void;
  onCancel?: () => void;
  /** The heading level of the form's title, for where it is placed. */
  titleAs?: 'h2' | 'h3';
}

/**
 * Paste a key for one of the server's providers. The key lives only in this form's state until it is submitted, and is cleared
 * the moment it is: it is never put in storage, the URL, the query cache or a log, and the field is a password field with
 * autocomplete off. The server checks it with the provider before it stores anything; the live region says so meanwhile.
 */
export function AiKeyForm({ providers, current, onSaved, onCancel, titleAs: Title = 'h3' }: AiKeyFormProps) {
  const ids = useId();
  const [provider, setProvider] = useState(() => initialProvider(providers, current));
  const [key, setKey] = useState('');
  const [model, setModel] = useState(() => (current?.configured && current.provider === provider ? (current.model ?? '') : ''));
  const [advanced, setAdvanced] = useState(Boolean(model));
  const [touched, setTouched] = useState(false);
  const [state, dispatch] = useReducer(setupReducer, INITIAL_SETUP);
  const save = useSaveAiKey();
  const keyField = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!providers.some((p) => p.id === provider)) setProvider(initialProvider(providers, current));
  }, [providers, provider, current]);

  const chosen = providers.find((p) => p.id === provider);
  const keyUrl = safeKeyUrl(chosen?.keyUrl);
  const keyError = touched ? keyProblem(key) : null;
  const modelError = modelProblem(model);
  const checking = state.phase === 'checking';
  const failure = state.phase === 'failed' ? describeError(state.error) : null;

  const submit = async () => {
    setTouched(true);
    const request = buildKeyRequest(provider, key, model);
    if (!request) {
      keyField.current?.focus();
      return;
    }
    dispatch({ type: 'submit' });
    setKey(''); // the key leaves the page's state the moment it is sent
    setTouched(false);
    const outcome = await save.save(request);
    if ('view' in outcome) {
      dispatch({ type: 'saved' });
      onSaved?.(outcome.view);
    } else {
      dispatch({ type: 'failed', error: outcome.error });
      keyField.current?.focus();
    }
  };

  return (
    <form
      className="grid gap-md"
      noValidate
      aria-labelledby={`${ids}-title`}
      onSubmit={(event) => {
        event.preventDefault();
        void submit();
      }}
    >
      <div className="grid gap-2xs">
        <Title id={`${ids}-title`} className="flex items-center gap-xs text-lg">
          <KeyRound size={18} aria-hidden="true" /> Add your AI provider key
        </Title>
        <p className="max-w-[60ch] text-sm text-ink-2">Ask AI answers with your own API key, so your questions use your provider&rsquo;s quota, not ours.</p>
      </div>

      <div className="grid gap-2xs">
        <label htmlFor={`${ids}-provider`} className="field-label">Provider</label>
        <div className="select-wrap max-w-[24rem]">
          <select
            id={`${ids}-provider`}
            className="input"
            value={provider}
            disabled={checking}
            aria-describedby={`${ids}-provider-help`}
            onChange={(event) => {
              setProvider(event.target.value);
              setModel('');
              dispatch({ type: 'edit' });
            }}
          >
            {providers.map((p) => (
              <option key={p.id} value={p.id}>
                {p.displayName}
              </option>
            ))}
          </select>
          <ChevronDown size={16} aria-hidden="true" />
        </div>
        <p id={`${ids}-provider-help`} className="field-help">
          {chosen?.freeTierNote ?? ''}
          {keyUrl ? (
            <>
              {chosen?.freeTierNote ? ' ' : null}
              <a className="link inline-flex items-center gap-3xs" href={keyUrl} target="_blank" rel="noopener noreferrer">
                Get a key<span className="sr-only"> from {chosen?.displayName} (opens in a new tab)</span>
                <ExternalLink size={12} aria-hidden="true" />
              </a>
            </>
          ) : null}
        </p>
      </div>

      <PasswordField
        ref={keyField}
        label="API key"
        name="ai-api-key"
        className="max-w-[32rem]"
        autoComplete="off"
        value={key}
        disabled={checking}
        error={keyError}
        help="Paste the whole key. It is checked with the provider before it is saved."
        onChange={(event) => {
          setKey(event.target.value);
          dispatch({ type: 'edit' });
        }}
        onBlur={() => setTouched(key !== '')}
      />

      <div className="grid gap-xs">
        <div>
          <Button
            type="button"
            size="sm"
            variant="quiet"
            aria-expanded={advanced}
            aria-controls={`${ids}-advanced`}
            icon={<ChevronDown size={14} aria-hidden="true" />}
            onClick={() => setAdvanced((open) => !open)}
          >
            Advanced
          </Button>
        </div>
        <div id={`${ids}-advanced`} hidden={!advanced}>
          <TextField
            label="Model (optional)"
            name="ai-model"
            className="max-w-[24rem]"
            autoComplete="off"
            spellCheck={false}
            autoCapitalize="none"
            value={model}
            disabled={checking}
            placeholder={chosen?.defaultModel ?? ''}
            error={model ? modelError : null}
            help={chosen ? `Leave empty to use ${chosen.defaultModel}.` : 'Leave empty to use the default model.'}
            onChange={(event) => {
              setModel(event.target.value);
              dispatch({ type: 'edit' });
            }}
          />
        </div>
      </div>

      {failure ? (
        <Notice tone="error" title={failure.title}>
          {failure.message}
        </Notice>
      ) : null}

      <p className="max-w-[70ch] text-xs text-muted">{KEY_STORAGE_NOTE}</p>

      <div className="flex flex-wrap items-center gap-sm">
        <Button type="submit" variant="primary" loading={checking} disabled={checking || providers.length === 0}>
          Save and test
        </Button>
        {onCancel ? (
          <Button type="button" variant="quiet" disabled={checking} onClick={onCancel}>
            Cancel
          </Button>
        ) : null}
        <span className="text-sm text-muted" role="status" aria-live="polite">
          {checkingAnnouncement(state, chosen?.displayName ?? null)}
        </span>
      </div>
    </form>
  );
}
