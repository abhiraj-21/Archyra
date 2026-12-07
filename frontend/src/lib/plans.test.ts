import { describe, expect, it } from 'vitest';
import { PLAN_ROWS } from './plans';

describe('Free vs Premium', () => {
  it('offers Ask AI on both plans alike: it runs on the user\'s own key, so Premium never claims more questions', () => {
    const askAi = PLAN_ROWS.filter((row) => row.feature.startsWith('Ask AI'));

    expect(askAi).toHaveLength(1);
    expect(askAi[0]).toMatchObject({ free: 'yes', premium: 'yes', now: true });
    expect(askAi[0]?.feature).toContain('your own provider key');
  });

  it('has no "more" or "limited" row for anything that is built today', () => {
    for (const row of PLAN_ROWS.filter((r) => r.now)) {
      expect(row.premium, row.feature).not.toBe('more');
      expect(row.free, row.feature).not.toBe('limited');
    }
  });

  it('never names a question allowance', () => {
    expect(PLAN_ROWS.map((row) => row.feature).join(' ')).not.toMatch(/questions|per week|credit/i);
  });
});
