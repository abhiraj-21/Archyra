import { expect, test, type BrowserContext, type Page, type PlaywrightWorkerArgs } from '@playwright/test';
import { env, signIn } from './helpers';

/**
 * "Bring your own key" against the REAL backend (no mocks, no interception). The test account's key is removed first, so the
 * locked state is always checked. Saving a real key and asking with it needs ARCHYRA_E2E_AI_PROVIDER (a provider id of
 * GET /ai/providers) and ARCHYRA_E2E_AI_KEY (that provider's key; the PUT checks it with the real provider and the question
 * spends a little of its quota); without them those tests skip, saying so. At the end the key is removed again, and chat is
 * locked. The key must never appear in the page or in the browser console.
 */
test.describe.configure({ mode: 'serial' });

let skipReason: string | null = null;
let analysisId = '';
let token = '';
const PROVIDER = env.ARCHYRA_E2E_AI_PROVIDER ?? '';
const KEY = env.ARCHYRA_E2E_AI_KEY ?? '';
const NO_REAL_KEY = 'set ARCHYRA_E2E_AI_PROVIDER and ARCHYRA_E2E_AI_KEY to save a real key and ask with it (it spends that provider quota)';

async function prepare(playwright: PlaywrightWorkerArgs['playwright'], baseURL: string): Promise<string | null> {
  const missing = ['ARCHYRA_TEST_EMAIL', 'ARCHYRA_TEST_PASSWORD'].filter((v) => !env[v]);
  if (missing.length) return `set ${missing.join(', ')} in .env.local`;
  const api = await playwright.request.newContext({ baseURL });
  try {
    const csrf = await api.get('/api/v1/auth/csrf').catch(() => null);
    if (!csrf || csrf.status() !== 200) return `backend not reachable through ${baseURL}`;
    const login = await api.post('/api/v1/auth/login', { data: { email: env.ARCHYRA_TEST_EMAIL, password: env.ARCHYRA_TEST_PASSWORD } });
    if (login.status() !== 200) return 'the test account cannot sign in';
    token = ((await login.json()) as { accessToken: string }).accessToken;
    const headers = { Authorization: `Bearer ${token}` };
    // start without a key: this test owns the account's key for its duration
    const removed = await api.delete('/api/v1/ai/key', { headers });
    if (removed.status() !== 204) return `could not remove the account's key first (${removed.status()})`;
    const list = (await (await api.get('/api/v1/analyses?page=0&size=50', { headers })).json()) as { items: { analysisId: string; status: string }[] };
    for (const item of list.items.filter((i) => i.status === 'COMPLETED')) {
      const res = await api.get(`/api/v1/analyses/${item.analysisId}/ai-index`, { headers });
      if (res.status() === 200 && ((await res.json()) as { status: string }).status === 'READY') {
        analysisId = item.analysisId;
        return null;
      }
    }
    return 'the test account has no completed analysis whose Ask AI index is READY (analyse a repository first)';
  } finally {
    await api.dispose();
  }
}

let shared: BrowserContext | null = null;
let page: Page;
const consoleLines: string[] = [];

test.beforeAll(async ({ playwright, browser }, info) => {
  info.setTimeout(120_000);
  skipReason = await prepare(playwright, env.ARCHYRA_APP_URL as string);
  if (skipReason) return;
  shared = await browser.newContext({ baseURL: env.ARCHYRA_APP_URL, viewport: { width: 1440, height: 900 } });
  page = await shared.newPage();
  page.on('console', (message) => consoleLines.push(message.text()));
  await signIn(page, env.ARCHYRA_TEST_EMAIL as string, env.ARCHYRA_TEST_PASSWORD as string);
});

test.afterAll(async () => {
  await shared?.close();
});

const ASK = () => `/analyses/${analysisId}/ask-ai`;
const composer = () => page.getByLabel('Your question');

/** The key in any form must be absent from the DOM (text and input values) and the console. */
async function expectNoKeyAnywhere() {
  const html = await page.content();
  const values = await page.locator('input, textarea').evaluateAll((inputs) => inputs.map((input) => (input as HTMLInputElement).value));
  expect(html.includes(KEY), 'the key is in the page').toBe(false);
  expect(values.some((value) => value.includes(KEY)), 'the key is in a field').toBe(false);
  expect(consoleLines.some((line) => line.includes(KEY)), 'the key is in the console').toBe(false);
}

test('without a key chat is locked: the setup card, a disabled composer with its reason, and the guide', async () => {
  test.skip(!!skipReason, skipReason ?? '');
  await page.goto(ASK());

  await expect(page.getByRole('heading', { name: 'Add your AI provider key' })).toBeVisible();
  const provider = page.getByLabel('Provider', { exact: true });
  await expect(provider).toBeVisible();
  expect(await provider.locator('option').count()).toBeGreaterThan(0); // the providers are the server's
  await expect(page.getByRole('link', { name: /Get a key/ })).toHaveAttribute('href', /^https:\/\//);
  const keyField = page.getByLabel('API key', { exact: true });
  await expect(keyField).toHaveAttribute('type', 'password');
  await expect(keyField).toHaveAttribute('autocomplete', 'off');
  await expect(page.getByText('Your key is stored encrypted on our server and is only used to answer your questions.', { exact: false })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Advanced' })).toHaveAttribute('aria-expanded', 'false');
  await expect(page.getByLabel('Model (optional)')).toBeHidden();
  await page.getByRole('button', { name: 'Advanced' }).click();
  await expect(page.getByLabel('Model (optional)')).toBeVisible();

  await expect(composer()).toBeDisabled();
  await expect(page.getByText('Add your AI provider key above to ask questions.')).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Questions that work well' })).toBeVisible();
  await expect(page.getByText(/Out of credits|questions left|per week/)).toHaveCount(0);

  // the server says the same: chat is refused before anything is sent
  const refused = await page.request.post(`/api/v1/analyses/${analysisId}/chat`, {
    headers: { Authorization: `Bearer ${token}` },
    data: { message: 'What is this project about?' },
  });
  expect(refused.status()).toBe(409);
  expect(((await refused.json()) as { code: string }).code).toBe('AI_KEY_REQUIRED');
});

test('without a key the guide is neither squeezed nor cut off, wide or narrow', async () => {
  test.skip(!!skipReason, skipReason ?? '');
  for (const viewport of [{ width: 1440, height: 900 }, { width: 390, height: 844 }]) {
    await page.setViewportSize(viewport);
    await page.goto(ASK());
    await expect(page.getByRole('heading', { name: 'Add your AI provider key' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Questions that work well' })).toBeVisible();
    // the repository's own names, the longest module name included, are in once the graph has loaded
    await expect(page.getByText('are placeholders until')).toHaveCount(0);
    const log = page.getByRole('log', { name: 'Conversation' });
    // the page scrolls, not the thread, and nothing runs off its side
    await expect.poll(() => log.evaluate((el) => el.scrollHeight - el.clientHeight), `height at ${viewport.width}`).toBeLessThanOrEqual(0);
    await expect.poll(() => log.evaluate((el) => el.scrollWidth - el.clientWidth), `width at ${viewport.width}`).toBeLessThanOrEqual(0);
  }
  await page.setViewportSize({ width: 1440, height: 900 });
});

test('Settings has the same AI provider key section and no Ask AI usage row', async () => {
  test.skip(!!skipReason, skipReason ?? '');
  await page.goto('/settings#ai-key');
  await expect(page.getByRole('heading', { name: 'AI provider key', exact: true })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Add your AI provider key' })).toBeVisible();
  await expect(page.getByText(/Ask AI questions/)).toHaveCount(0);
});

test('a real key is checked, saved without ever showing it, answers a question, and its removal locks chat again', async () => {
  test.skip(!!skipReason, skipReason ?? '');
  test.skip(!PROVIDER || !KEY, NO_REAL_KEY);
  test.setTimeout(180_000);
  await page.goto(ASK());

  await page.getByLabel('Provider', { exact: true }).selectOption(PROVIDER);
  await page.getByLabel('API key', { exact: true }).fill(KEY);
  await page.getByRole('button', { name: 'Save and test' }).click();
  await expect(page.getByRole('status').filter({ hasText: /Checking your key with/ }).or(page.getByTestId('ai-key-status'))).toBeVisible();
  await expect(page.getByTestId('ai-key-status')).toContainText(`(…${KEY.slice(-4)})`, { timeout: 90_000 });
  await expectNoKeyAnywhere();
  const stored = (await (await page.request.get('/api/v1/ai/key', { headers: { Authorization: `Bearer ${token}` } })).json()) as Record<string, unknown>;
  expect(JSON.stringify(stored)).not.toContain(KEY);
  expect(stored).toMatchObject({ configured: true, provider: PROVIDER, status: 'VALID', last4: KEY.slice(-4) });

  await expect(composer()).toBeEnabled();
  await composer().fill('What is this project about?');
  await page.getByRole('button', { name: 'Ask', exact: true }).click();
  await expect(page.getByRole('article', { name: 'Answer' }).last()).toBeVisible({ timeout: 90_000 });
  await expect(page.getByText(/Answered by \S+/)).toBeVisible();
  await expectNoKeyAnywhere();

  await page.getByTestId('ai-key-status').getByRole('button', { name: 'Remove' }).click();
  await expect(page.getByRole('heading', { name: 'Add your AI provider key' })).toBeVisible();
  await expect(composer()).toBeDisabled();
  await expectNoKeyAnywhere();
});
