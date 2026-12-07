import { describe, expect, it } from 'vitest';
import { ApiError, SERVER_ERROR_CODES, CLIENT_ERROR_CODES } from '@/api/errors';
import { describeDeleteError, describeError, describeOAuthError, OAUTH_FALLBACK } from './errorCopy';

describe('Ask AI error copy', () => {
  it('says what happened and what to do for every Ask AI code', () => {
    for (const code of ['AI_NOT_READY', 'AI_REANALYZE_REQUIRED', 'CONVERSATION_NOT_FOUND', 'CONVERSATION_FULL', 'CONVERSATION_BUSY', 'TOO_MANY_CONVERSATIONS']) {
      const copy = describeError(new ApiError(409, code, 'server text'));
      expect(copy.title, code).not.toBe('Something went wrong');
      expect(copy.message, code).not.toContain('server text');
    }
  });
});

describe('bring-your-own-key copy', () => {
  const codes = [
    'AI_KEY_REQUIRED',
    'AI_KEY_REJECTED',
    'INVALID_API_KEY',
    'INVALID_MODEL',
    'PROVIDER_UNREACHABLE',
    'PROVIDER_RATE_LIMITED',
    'PROVIDER_QUOTA_EXHAUSTED',
    'PROVIDER_UNAVAILABLE',
  ];

  it('has specific copy for every key and provider code, never the server text and never a provider name', () => {
    for (const code of codes) {
      const copy = describeError(new ApiError(400, code, 'server text from Groq'));
      expect(copy.title, code).not.toBe('Something went wrong');
      expect(copy.message, code).not.toContain('server text');
      expect(`${copy.title} ${copy.message}`, code).not.toMatch(/Gemini|Groq|OpenAI|Anthropic|Claude|OpenRouter|Cohere/);
    }
  });

  it('tells a user with a rejected key exactly what to do', () => {
    expect(describeError(new ApiError(409, 'AI_KEY_REJECTED', 'x')).message).toBe('Your API key was rejected. Update it in Settings.');
  });

  it('says nothing was saved or changed when a key could not be stored', () => {
    expect(describeError(new ApiError(400, 'INVALID_API_KEY', 'x')).message).toContain('Nothing was saved');
    expect(describeError(new ApiError(400, 'INVALID_MODEL', 'x')).message).toContain('Nothing was saved');
    expect(describeError(new ApiError(502, 'PROVIDER_UNREACHABLE', 'x'))).toMatchObject({ retryable: true, message: expect.stringContaining('nothing was changed') });
  });

  it('lets a rate-limited or unavailable provider be retried, but not an empty account', () => {
    expect(describeError(new ApiError(429, 'PROVIDER_RATE_LIMITED', 'x', 42))).toMatchObject({ retryable: true, retryAfter: 42 });
    expect(describeError(new ApiError(502, 'PROVIDER_UNAVAILABLE', 'x')).retryable).toBe(true);
    expect(describeError(new ApiError(402, 'PROVIDER_QUOTA_EXHAUSTED', 'x')).retryable).toBe(false);
  });

  it('no longer knows the removed AI_UNAVAILABLE code (generic copy)', () => {
    expect(describeError(new ApiError(503, 'AI_UNAVAILABLE', 'x')).title).toBe('Something went wrong');
  });
});

describe('USAGE_LIMIT_EXCEEDED copy', () => {
  it('is the lifetime analysis allowance: Ask AI has none', () => {
    const copy = describeError(new ApiError(403, 'USAGE_LIMIT_EXCEEDED', 'server text'));

    expect(copy).toMatchObject({ code: 'USAGE_LIMIT_EXCEEDED', title: 'Free analyses used up', retryable: false });
    expect(copy.message).toContain('Delete an old analysis');
    expect(copy.message).not.toContain('Out of credits');
  });
});

describe('QUESTION_NOT_ANSWERABLE copy', () => {
  it('says nothing was sent to the provider, tells the user to edit it, and is not a retry', () => {
    const copy = describeError(new ApiError(422, 'QUESTION_NOT_ANSWERABLE', 'server text'));

    expect(copy).toMatchObject({ code: 'QUESTION_NOT_ANSWERABLE', retryable: false });
    expect(copy.title).not.toBe('Something went wrong');
    expect(copy.message).toContain('Nothing was sent');
    expect(copy.message).toContain('Edit the question');
    expect(copy.message).not.toContain('server text');
  });
});

describe('describeError', () => {
  it('has specific copy for every code the backend and client emit', () => {
    for (const code of [...SERVER_ERROR_CODES, ...CLIENT_ERROR_CODES]) {
      const copy = describeError(new ApiError(400, code, 'server text'));
      expect(copy.title, code).not.toBe('Something went wrong');
    }
  });

  it('falls back to a generic message for an unknown code', () => {
    const copy = describeError(new ApiError(418, 'BRAND_NEW_CODE', 'server text'));
    expect(copy).toMatchObject({ code: 'BRAND_NEW_CODE', title: 'Something went wrong', retryable: false });
    expect(copy.message).not.toContain('server text');
  });

  it('treats an unknown 5xx as retryable and a non-ApiError as generic', () => {
    expect(describeError(new ApiError(500, 'HTTP_500', ''))).toMatchObject({ retryable: true });
    expect(describeError(new Error('boom'))).toMatchObject({ code: 'UNKNOWN', retryable: true });
  });

  it('shows the server message only for VALIDATION_ERROR (it lists allowed values)', () => {
    expect(describeError(new ApiError(400, 'VALIDATION_ERROR', 'Allowed values: A, B')).message).toBe('Allowed values: A, B');
    expect(describeError(new ApiError(401, 'INVALID_CREDENTIALS', 'raw')).message).not.toBe('raw');
  });

  it('carries Retry-After through', () => {
    expect(describeError(new ApiError(429, 'RATE_LIMITED', 'x', 30))).toMatchObject({ retryAfter: 30, retryable: true });
  });
});

describe('describeOAuthError', () => {
  it('maps known codes and never echoes an unknown value', () => {
    expect(describeOAuthError('oauth_cancelled')).toBe('Sign-in was cancelled.');
    expect(describeOAuthError('<script>alert(1)</script>')).toBe(OAUTH_FALLBACK);
    expect(describeOAuthError('constructor')).toBe(OAUTH_FALLBACK);
    expect(describeOAuthError(null)).toBeNull();
  });
});

describe('describeDeleteError', () => {
  it('says a wrong password is a wrong password, not a failed sign-in', () => {
    const copy = describeDeleteError(new ApiError(401, 'INVALID_CREDENTIALS', 'Invalid email or password'));
    expect(copy).toMatchObject({ code: 'INVALID_CREDENTIALS', title: 'Wrong password', retryable: false });
    expect(copy.message).not.toContain('email');
    expect(describeError(new ApiError(401, 'INVALID_CREDENTIALS', 'x')).title).toBe('Sign-in failed');
  });

  it('has delete-specific copy that says nothing was deleted, for every refusal the backend can send', () => {
    for (const code of ['INVALID_CREDENTIALS', 'LAST_ADMIN', 'DELETE_METHOD_MISMATCH', 'INVALID_OR_EXPIRED_TOKEN', 'ANALYSIS_IN_PROGRESS']) {
      const copy = describeDeleteError(new ApiError(code === 'LAST_ADMIN' ? 409 : 400, code, 'server text'));
      expect(copy.title, code).not.toBe('Something went wrong');
      expect(copy.message, code).toContain('Nothing was deleted');
      expect(copy.message, code).not.toContain('server text');
    }
  });

  it('points an expired link to Settings for a new one', () => {
    expect(describeDeleteError(new ApiError(400, 'INVALID_OR_EXPIRED_TOKEN', 'x'))).toMatchObject({
      title: 'This link has expired',
      message: expect.stringContaining('Settings'),
    });
  });

  it('keeps the ordinary copy and retry advice for everything else', () => {
    expect(describeDeleteError(new ApiError(429, 'RATE_LIMITED', 'x', 30))).toMatchObject({ retryable: true, retryAfter: 30 });
    expect(describeDeleteError(new ApiError(0, 'NETWORK_ERROR', 'x'))).toMatchObject({ retryable: true });
    expect(describeDeleteError(new Error('boom'))).toMatchObject({ code: 'UNKNOWN' });
  });

  it('has copy for DELETE_METHOD_MISMATCH in the general table too', () => {
    expect(describeError(new ApiError(400, 'DELETE_METHOD_MISMATCH', 'x')).title).not.toBe('Something went wrong');
  });
});

describe('billing errors (spec/razorpay-premium)', () => {
  it('says payments are unavailable and nothing was charged, and lets the user retry', () => {
    expect(describeError(new ApiError(503, 'BILLING_UNAVAILABLE', 'server text'))).toMatchObject({
      title: 'Payments are not available right now',
      message: expect.stringContaining('Nothing was charged'),
      retryable: true,
    });
  });

  it('never tells someone whose verification failed to pay again', () => {
    const copy = describeError(new ApiError(400, 'PAYMENT_VERIFICATION_FAILED', 'server text'));
    expect(copy.message).toContain('as soon as Razorpay confirms');
    expect(copy.message).not.toMatch(/pay again/i);
    expect(copy.retryable).toBe(false);
  });

  it('explains the subscription conflicts and the period without echoing the server', () => {
    expect(describeError(new ApiError(409, 'SUBSCRIPTION_ACTIVE', 'x')).message).toContain('Cancel auto-renew first');
    expect(describeError(new ApiError(409, 'NO_ACTIVE_SUBSCRIPTION', 'x')).title).toBe('Nothing to cancel');
    expect(describeError(new ApiError(400, 'INVALID_PERIOD', 'server text')).message).not.toContain('server text');
  });
});
