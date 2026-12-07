import { describe, expect, it } from 'vitest';
import type { AiKeyView, AiProviderInfo } from '@/api/types';
import {
  buildKeyRequest,
  chatLockReason,
  checkingAnnouncement,
  initialProvider,
  INITIAL_SETUP,
  KEY_STORAGE_NOTE,
  keyProblem,
  keySummary,
  modelProblem,
  safeKeyUrl,
  setupReducer,
} from './aiKey';

const providers: AiProviderInfo[] = [
  { id: 'alpha', displayName: 'Alpha AI', keyUrl: 'https://alpha.example/keys', defaultModel: 'alpha-small', freeTierNote: null },
  { id: 'beta', displayName: 'Beta', keyUrl: 'https://beta.example/keys', defaultModel: 'beta-1', freeTierNote: 'Free tier.' },
];

const none: AiKeyView = { configured: false, provider: null, displayName: null, last4: null, model: null, status: null, lastCheckedAt: null, lastUsedAt: null };
const stored = (status: 'VALID' | 'INVALID' = 'VALID'): AiKeyView => ({
  configured: true,
  provider: 'beta',
  displayName: 'Beta',
  last4: 'wxyz',
  model: null,
  status,
  lastCheckedAt: '2026-12-01T10:00:00Z',
  lastUsedAt: null,
});

describe('keyProblem', () => {
  it('asks for a key, and accepts printable keys of 8 to 512 characters without spaces', () => {
    expect(keyProblem('')).toBe('Paste your API key.');
    expect(keyProblem('   ')).toBe('Paste your API key.');
    expect(keyProblem('short')).toContain('8 to 512');
    expect(keyProblem('has a space')).toContain('no spaces');
    expect(keyProblem('x'.repeat(513))).not.toBeNull();
    expect(keyProblem('  sk-abc_123.XYZ-456  ')).toBeNull(); // surrounding whitespace is trimmed
  });

  it('never says what any provider\'s keys look like', () => {
    for (const value of ['', 'short', 'has a space']) {
      expect(keyProblem(value) ?? '').not.toMatch(/sk-|AIza|gsk_|starts with|prefix/i);
    }
  });
});

describe('modelProblem', () => {
  it('accepts an empty field (the default) and real-looking model ids', () => {
    for (const model of ['', 'gpt-6-luna', 'openai/gpt-oss-120b', 'google/gemma-4-31b-it:free', 'org@v1', 'model+v2']) {
      expect(modelProblem(model), model).toBeNull();
    }
  });

  it('refuses ids the server would refuse', () => {
    for (const model of ['bad model', '-leading', '../etc', 'x'.repeat(101), 'emoji🙂']) {
      expect(modelProblem(model), model).not.toBeNull();
    }
  });
});

describe('buildKeyRequest', () => {
  it('trims and leaves out an empty model', () => {
    expect(buildKeyRequest('alpha', '  key-12345678  ', '  ')).toEqual({ provider: 'alpha', apiKey: 'key-12345678' });
    expect(buildKeyRequest('alpha', 'key-12345678', ' alpha-big ')).toEqual({ provider: 'alpha', apiKey: 'key-12345678', model: 'alpha-big' });
  });

  it('sends nothing while the form is incomplete', () => {
    expect(buildKeyRequest('', 'key-12345678', '')).toBeNull();
    expect(buildKeyRequest('alpha', 'short', '')).toBeNull();
    expect(buildKeyRequest('alpha', 'key-12345678', 'bad model')).toBeNull();
  });
});

describe('keySummary and the lock', () => {
  it('names the provider and the last four characters only', () => {
    expect(keySummary(stored())).toBe('Using Beta (…wxyz)');
    expect(keySummary(none)).toBeNull();
    expect(keySummary(undefined)).toBeNull();
  });

  it('locks chat without a key or with a rejected one, with a one-line reason', () => {
    expect(chatLockReason(undefined)).toContain('Checking');
    expect(chatLockReason(none)).toBe('Add your AI provider key above to ask questions.');
    expect(chatLockReason(stored('INVALID'))).toBe('Your API key was rejected. Update it to ask questions.');
    expect(chatLockReason(stored())).toBeNull();
  });
});

describe('initialProvider and safeKeyUrl', () => {
  it('preselects the stored key\'s provider, else the server\'s first', () => {
    expect(initialProvider(providers, stored())).toBe('beta');
    expect(initialProvider(providers, none)).toBe('alpha');
    expect(initialProvider([], none)).toBe('');
    expect(initialProvider(providers, { ...stored(), provider: 'gone' })).toBe('alpha');
  });

  it('links only to https', () => {
    expect(safeKeyUrl('https://alpha.example/keys')).toBe('https://alpha.example/keys');
    expect(safeKeyUrl('http://alpha.example/keys')).toBeNull();
    expect(safeKeyUrl('javascript:alert(1)')).toBeNull();
    expect(safeKeyUrl(null)).toBeNull();
  });
});

describe('the setup flow', () => {
  it('goes editing → checking → saved, and announces both', () => {
    const checking = setupReducer(INITIAL_SETUP, { type: 'submit' });
    expect(checking.phase).toBe('checking');
    expect(checkingAnnouncement(checking, 'Beta')).toBe('Checking your key with Beta…');
    const saved = setupReducer(checking, { type: 'saved' });
    expect(saved).toEqual({ phase: 'saved', error: null });
    expect(checkingAnnouncement(saved, 'Beta')).toBe('Key saved. You can ask questions now.');
  });

  it('keeps a failure until the next attempt, and ignores a second submit while checking', () => {
    const checking = setupReducer(INITIAL_SETUP, { type: 'submit' });
    expect(setupReducer(checking, { type: 'submit' })).toBe(checking);
    expect(setupReducer(checking, { type: 'edit' })).toBe(checking);
    const failed = setupReducer(checking, { type: 'failed', error: 'boom' });
    expect(failed).toEqual({ phase: 'failed', error: 'boom' });
    expect(setupReducer(failed, { type: 'edit' })).toEqual({ phase: 'editing', error: 'boom' });
    expect(setupReducer(failed, { type: 'submit' })).toEqual({ phase: 'checking', error: null });
    expect(checkingAnnouncement(failed, 'Beta')).toBe('');
  });

  it('says honestly where the key goes', () => {
    expect(KEY_STORAGE_NOTE).toBe(
      'Your key is stored encrypted on our server and is only used to answer your questions. You can delete it any time. Questions use your own provider quota.',
    );
  });
});
