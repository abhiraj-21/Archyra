import type { AiKeyView, AiProviderInfo, SaveAiKeyRequest } from '@/api/types';

/**
 * "Bring your own key": the pure parts of the setup flow, shared by the Ask AI tab and Settings. Nothing here names a provider
 * or a link; those come from `GET /ai/providers`. The key itself is only ever a function argument here, never kept.
 */

/** The same bounds the server checks (printable characters, no spaces); the server decides. */
export const KEY_MIN = 8;
export const KEY_MAX = 512;
const KEY_CHARS = /^[\x21-\x7E]+$/;
/** A model id as the server accepts it: letters, digits and . _ : / @ + -, starting with a letter or digit, at most 100. */
const MODEL = /^[A-Za-z0-9][A-Za-z0-9._:/@+-]{0,99}$/;

export const KEY_STORAGE_NOTE =
  'Your key is stored encrypted on our server and is only used to answer your questions. You can delete it any time. Questions use your own provider quota.';

/** Why a pasted key cannot be sent yet, or null. Says nothing about any provider's key format. */
export function keyProblem(raw: string): string | null {
  const key = raw.trim();
  if (key.length === 0) return 'Paste your API key.';
  if (key.length < KEY_MIN || key.length > KEY_MAX || !KEY_CHARS.test(key)) {
    return `An API key is ${KEY_MIN} to ${KEY_MAX} characters with no spaces. Paste the whole key.`;
  }
  return null;
}

/** Why a typed model id is not accepted, or null (an empty field means the provider's default). */
export function modelProblem(raw: string): string | null {
  const model = raw.trim();
  if (model === '') return null;
  return MODEL.test(model) ? null : 'Use the model id exactly as the provider writes it (letters, digits and . _ : / @ + -).';
}

/** The request to send, or null while the form is not complete. */
export function buildKeyRequest(provider: string, key: string, model: string): SaveAiKeyRequest | null {
  if (!provider || keyProblem(key) !== null || modelProblem(model) !== null) return null;
  const trimmedModel = model.trim();
  return trimmedModel ? { provider, apiKey: key.trim(), model: trimmedModel } : { provider, apiKey: key.trim() };
}

/** "Using Groq (…abcd)" for a stored key; null without one. */
export function keySummary(view: AiKeyView | undefined): string | null {
  if (!view?.configured) return null;
  const name = view.displayName ?? view.provider ?? 'your provider';
  return view.last4 ? `Using ${name} (…${view.last4})` : `Using ${name}`;
}

/** The provider shown first in the select: the stored key's, else the first the server lists. */
export function initialProvider(providers: readonly AiProviderInfo[], view: AiKeyView | undefined): string {
  const stored = view?.provider;
  if (stored && providers.some((p) => p.id === stored)) return stored;
  return providers[0]?.id ?? '';
}

/** A key link is shown only when it is an https URL (it comes from the server, but a link is never built from anything else). */
export function safeKeyUrl(url: string | null | undefined): string | null {
  if (!url) return null;
  try {
    const parsed = new URL(url);
    return parsed.protocol === 'https:' ? parsed.href : null;
  } catch {
    return null;
  }
}

/** Ask AI is locked without a key and while the stored one is INVALID; the reason is one line under the composer. */
export function chatLockReason(view: AiKeyView | undefined): string | null {
  if (!view) return 'Checking your AI provider key…';
  if (!view.configured) return 'Add your AI provider key above to ask questions.';
  if (view.status === 'INVALID') return 'Your API key was rejected. Update it to ask questions.';
  return null;
}

// ---- the setup flow ----

export type SetupPhase = 'editing' | 'checking' | 'saved' | 'failed';

export interface SetupState {
  phase: SetupPhase;
  /** The error of the last attempt (shown until the next one). */
  error: unknown;
}

export type SetupEvent = { type: 'submit' } | { type: 'saved' } | { type: 'failed'; error: unknown } | { type: 'edit' };

export const INITIAL_SETUP: SetupState = { phase: 'editing', error: null };

export function setupReducer(state: SetupState, event: SetupEvent): SetupState {
  switch (event.type) {
    case 'submit':
      return state.phase === 'checking' ? state : { phase: 'checking', error: null };
    case 'saved':
      return { phase: 'saved', error: null };
    case 'failed':
      return { phase: 'failed', error: event.error };
    case 'edit':
      return state.phase === 'checking' ? state : { phase: 'editing', error: state.phase === 'failed' ? state.error : null };
  }
}

/** What the live region says while the key is being checked, and after. */
export function checkingAnnouncement(state: SetupState, providerName: string | null): string {
  if (state.phase === 'checking') return `Checking your key with ${providerName ?? 'your provider'}…`;
  if (state.phase === 'saved') return 'Key saved. You can ask questions now.';
  return '';
}
