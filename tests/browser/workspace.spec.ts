import { expect, test, type APIRequestContext, type Page } from '@playwright/test';
import { randomUUID } from 'node:crypto';

const api = process.env.ATLAS_API_URL || 'http://localhost:8081/api/v1';

async function account(request: APIRequestContext, name: string) {
  const email = randomUUID() + '@example.test';
  const password = randomUUID();
  const organizationName = name + ' ' + randomUUID().slice(0, 8);
  const result = await request.post(api + '/auth/register', {
    data: { email, password, firstName: name, lastName: 'Tester', organizationName },
  });
  expect(result.ok()).toBeTruthy();
  return { email, password, organizationName };
}

async function login(page: Page, a: Awaited<ReturnType<typeof account>>) {
  await page.goto('/login');
  await page.getByLabel('Email').fill(a.email);
  await page.getByLabel('Password').fill(a.password);
  await page.getByRole('button', { name: /sign in/i }).click();
  await expect(page).toHaveURL(/\/dashboard$/);
}

async function acceptEmail(page: Page, request: APIRequestContext, email: string) {
  const inbox = process.env.ATLAS_MAILPIT_URL || 'http://localhost:8025';
  const search = await request.get(inbox + '/api/v1/search', { params: { query: 'to:' + email } });
  expect(search.ok()).toBe(true);
  const id = (await search.json()).messages[0]?.ID;
  expect(Boolean(id)).toBe(true);
  const delivery = await request.get(inbox + '/api/v1/message/' + id);
  const text = (await delivery.json()).Text as string;
  const code = text.match(/Invitation code: ([A-Za-z0-9_-]{43})/)?.[1];
  if (!code) throw new Error('Invitation code missing from delivered email');
  await page.getByText('Join a workspace', { exact: true }).click();
  await page.getByLabel('Invitation code').fill(code);
  await page.getByRole('button', { name: 'Accept invitation' }).click();
  await expect(page.getByText('Invitation accepted.', { exact: true })).toBeVisible();
}

for (const decision of ['Approve', 'Reject'] as const) {
  test(`publish, submit and ${decision.toLowerCase()} a request`, async ({ page, request }) => {
    const owner = await account(request, 'Owner');
    const staff = await account(request, 'Requester');
    await login(page, owner);
    await page.getByRole('button', { name: 'Members', exact: true }).click();
    await page.getByLabel('Account email').fill(staff.email);
    await page.getByRole('button', { name: 'Send invitation', exact: true }).click();
    await expect(page.getByText('Invitation sent.')).toBeVisible();
    await page.getByRole('button', { name: 'Workflows', exact: true }).click();
    await page.getByLabel('Workflow name').fill('Equipment purchase');
    await page.getByLabel('Field 1 label').fill('Item');
    await page.getByRole('button', { name: 'Publish workflow' }).click();
    await expect(page.getByText('Workflow published.')).toBeVisible();
    await page.getByRole('button', { name: 'Sign out' }).click();
    await expect(page).toHaveURL(/\/login$/);
    await login(page, staff);
    await acceptEmail(page, request, staff.email);
    await page.getByLabel('Switch organization').selectOption({ label: owner.organizationName });
    await page.getByLabel('Item', { exact: true }).fill('Label printer');
    await page.getByRole('button', { name: 'Submit request' }).click();
    await expect(page.getByText('Request submitted.')).toBeVisible();
    await page.getByLabel('Switch organization').selectOption({ label: staff.organizationName });
    await expect(page.getByText('No requests in this view.')).toBeVisible();
    await page.getByRole('button', { name: 'Sign out' }).click();
    await expect(page).toHaveURL(/\/login$/);
    await login(page, owner);
    await page.locator('summary').filter({ hasText: 'Equipment purchase' }).click();
    await expect(page.getByText('Label printer', { exact: true })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Reject', exact: true })).toBeDisabled();
    if (decision === 'Reject') await page.getByLabel('Review note').fill('Budget exhausted');
    await page.getByRole('button', { name: decision, exact: true }).click();
    await expect(page.getByText('Decision recorded.')).toBeVisible();
    await page.getByRole('button', { name: 'Activity', exact: true }).click();
    const outcome = decision === 'Approve' ? 'approved' : 'rejected';
    await expect(page.getByText(outcome, { exact: true })).toBeVisible();
    await page.getByRole('button', { name: 'Sign out' }).click();
    await expect(page).toHaveURL(/\/login$/);
    await login(page, staff);
    await page.getByLabel('Switch organization').selectOption({ label: owner.organizationName });
    const updates = page.locator('details').filter({ has: page.locator('summary', { hasText: 'Updates on your requests' }) });
    await updates.locator('summary').click();
    await expect(updates.locator('p')).toContainText(outcome);
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth),
    ).toBeTruthy();
  });
}

test('restores the session and signs out both tabs', async ({ page, context, request }) => {
  const owner = await account(request, 'Session');
  await page.goto('/login');
  await page.getByLabel('Email').fill(owner.email);
  await page.getByLabel('Password').fill(owner.password);
  await page.getByRole('button', { name: /sign in/i }).click();
  const workspace = page.getByRole('heading', { name: owner.organizationName });
  await expect(workspace).toBeVisible();
  const cookies = await context.cookies();
  const cookie = cookies.find(c => c.name === 'atlas_refresh');
  expect(cookie?.httpOnly).toBe(true);
  expect(cookie?.sameSite).toBe('Strict');
  expect(cookie?.path).toBe('/api/v1/auth');
  expect(await page.evaluate(() => [localStorage, sessionStorage].every(store =>
    !store.getItem('accessToken') && !store.getItem('refreshToken')))).toBe(true);

  const other = await context.newPage();
  await Promise.all([page.reload(), other.goto('/dashboard')]);
  await expect(workspace).toBeVisible();
  await expect(other.getByRole('heading', { name: owner.organizationName })).toBeVisible();

  await page.route('**/auth/logout', route => route.abort());
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page.getByRole('main').getByRole('alert')).toContainText('Sign-out could not be confirmed');
  await expect(workspace).toBeVisible();
  await page.unroute('**/auth/logout');
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page).toHaveURL(/\/login$/);
  await expect(other).toHaveURL(/\/login$/);
  expect((await context.cookies()).some(c => c.name === 'atlas_refresh')).toBe(false);
  await page.goto('/dashboard');
  await expect(page).toHaveURL(/\/login$/);
});

test('transfers ownership and rejoins after loss of the last membership', async ({ page, request }) => {
  const owner = await account(request, 'Founder');
  const successor = await account(request, 'Successor');
  const button = (name: string) => page.getByRole('button', { name, exact: true });
  async function invite(email: string) {
    await button('Members').click();
    await page.getByLabel('Account email').fill(email);
    await button('Send invitation').click();
    await expect(page.getByText('Invitation sent.')).toBeVisible();
  }
  async function switchAccount(a: typeof owner) {
    await button('Sign out').click();
    await expect(page).toHaveURL(/\/login$/);
    await login(page, a);
  }
  await login(page, owner);
  await invite(successor.email);
  await switchAccount(successor);
  await acceptEmail(page, request, successor.email);
  await expect(page.getByRole('heading', { name: owner.organizationName })).toBeVisible();

  await switchAccount(owner);
  await button('Members').click();
  await button('Transfer ownership to Successor Tester').click();
  await button('Confirm transfer').click();
  await expect(page.getByText('Ownership transferred.')).toBeVisible();
  await expect(button('Send invitation')).toHaveCount(0);

  await switchAccount(successor);
  await page.getByLabel('Switch organization').selectOption({ label: owner.organizationName });
  await button('Members').click();
  await button('Remove Founder Tester').click();
  await button('Confirm removal').click();
  await expect(page.getByText('Member removed.')).toBeVisible();
  await invite(owner.email);
  await switchAccount(owner);
  await expect(page.getByText('Your account needs an active organization membership.')).toBeVisible();
  await acceptEmail(page, request, owner.email);
  await expect(page.getByRole('heading', { name: owner.organizationName })).toBeVisible();
  await button('Members').click();
  await expect(button('Send invitation')).toHaveCount(0);
});
