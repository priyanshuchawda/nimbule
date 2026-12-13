import AxeBuilder from '@axe-core/playwright';
import { expect, test } from '@playwright/test';

test('homepage is responsive, branded, and accessible', async ({ page }) => {
  for (const width of [320, 360, 390, 768, 1024, 1440]) {
    await page.setViewportSize({ width, height: 900 });
    await page.goto('/');
    expect(await page.locator('body').evaluate((node) => node.scrollWidth)).toBeLessThanOrEqual(
      width,
    );
  }
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto('/');
  await expect(page.getByRole('heading', { name: /your home screen/i })).toBeVisible();
  await expect(
    page.getByRole('img', { name: /nimbule widgets arranged on an android/i }),
  ).toBeVisible();
  const accessibility = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze();
  expect(accessibility.violations, JSON.stringify(accessibility.violations, null, 2)).toEqual([]);
});

test('mobile menu opens and theme control works', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto('/');
  await page.locator('.mobile-menu summary').click();
  await expect(
    page
      .getByRole('navigation', { name: 'Mobile navigation' })
      .getByRole('link', { name: 'Widget Studio' }),
  ).toBeVisible();
  await page.locator('#theme-toggle-mobile').click();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'light');
});

test('widget studio controls, local photo, reset and share state work', async ({
  page,
  context,
}) => {
  await context.addInitScript(() => {
    let clipboardText = '';
    Object.defineProperty(navigator, 'clipboard', {
      configurable: true,
      value: {
        writeText: async (text: string) => {
          clipboardText = text;
        },
        readText: async () => clipboardText,
      },
    });
  });
  await page.goto('/studio/');
  await expect(page.locator('[data-preview="glance"]')).toBeHidden();
  await page.locator('#widget').selectOption('vinyl');
  await expect(page.locator('#sample-title')).toHaveText('Music Vinyl');
  await expect(page.locator('[data-preview="music"]')).toBeVisible();
  await expect(page.locator('[data-preview="glance"]')).toBeHidden();
  await page.locator('#size').selectOption('roomy');
  await expect(page.locator('#preview')).toHaveAttribute('data-size', 'roomy');
  await page.locator('input[name="palette"][value="lavender"]').check();
  await expect(page.locator('#preview')).toHaveAttribute('data-palette', 'lavender');
  await page.locator('#dark').check();
  await expect(page.locator('#preview')).toHaveAttribute('data-mode', 'dark');
  await page.locator('#share').click();
  await expect
    .poll(async () =>
      new URL(await page.evaluate(() => navigator.clipboard.readText())).searchParams.get('widget'),
    )
    .toBe('vinyl');
  await page.locator('input[name="palette"][value="wallpaper"]').check();
  await page.locator('#wallpaper-file').setInputFiles('public/icon-192.png');
  await expect(page.locator('#studio-status')).toContainText('Material Color Utilities');
  expect(
    await page
      .locator('#preview')
      .evaluate((node) => (node as HTMLElement).style.getPropertyValue('--widget')),
  ).not.toBe('');
  await page.locator('#widget').selectOption('photo');
  await page.locator('#photo-file').setInputFiles('public/icon-192.png');
  await expect(page.locator('.photo-art')).toBeVisible();
  await expect(page.locator('.photo-art')).toHaveAttribute('src', /^blob:/);
  await page.locator('#reset').click();
  await expect(page.locator('#widget')).toHaveValue('clock');
  await expect(page.locator('.photo-art')).toHaveAttribute('src', '/images/widgets/photo.webp');
  await expect(page).toHaveURL(/\/studio\/$/);
  expect(context.pages()).toHaveLength(1);
});

test('release endpoint remains accurate without a public APK', async ({ request }) => {
  const response = await request.get('/api/v1/releases/latest.json');
  expect(response.ok()).toBeTruthy();
  const data = await response.json();
  expect(data.status).toBe('no_public_release');
  expect(data.downloadUrl).toBeNull();
  expect(data.sha256).toBeNull();
});

test('all primary routes render with navigation and metadata', async ({ page }) => {
  for (const route of [
    '/',
    '/widgets/',
    '/studio/',
    '/download/',
    '/releases/',
    '/guide/',
    '/privacy/',
    '/terms/',
    '/security/',
    '/support/',
    '/about/',
  ]) {
    await page.goto(route);
    await expect(page).toHaveTitle(/· Nimbule$/);
    await expect(page.locator('link[rel="canonical"]')).toHaveAttribute(
      'href',
      `https://nimbule.pages.dev${route}`,
    );
    await expect(page.getByRole('link', { name: 'Widgets' }).first()).toBeAttached();
  }
});
