const { test, expect } = require('@playwright/test');

const THEMES = 17;
const problems = new WeakMap();

const button = (page, name) => page.getByRole('button', { name, exact: true });
const hands = (page) => page.locator('.hand');
const cards = (page, hand) => hands(page).nth(hand).locator('img');
const message = (page) => page.getByRole('status');
const dialog = (page) => page.getByRole('dialog');

// Waits for the reply and for the images that it brings.
async function settled(page) {
  await expect(button(page, 'リセット')).toBeEnabled();
  await expect(cards(page, 1).nth(1)).toBeVisible();
  await expect.poll(() => page.locator('.hand img').evaluateAll((all) => all.every((i) => i.complete && i.naturalWidth > 0))).toBe(true);
}

async function open(page) {
  await page.goto('/');
  await settled(page);
}

async function press(page, name) {
  await button(page, name).click();
  await settled(page);
}

function answer(page, reply) {
  return page.route('**/FrontController', (route) => route.fulfill({ json: { newGame: false, gameEnd: true, result: 0, ...reply } }));
}

const hand = (score, ...values) => ({ score, cards: values.map((value, i) => ({ type: (i % 4) + 1, value })) });
const noOverflow = (page) => page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth);
const background = (page) => page.evaluate(() => getComputedStyle(document.body).backgroundColor);
const theme = async (page) => (await page.locator('#theme-css').getAttribute('href')).toLowerCase();

async function openSettings(page) {
  await button(page, '設定').click();
  await expect(dialog(page)).toBeVisible();
  await expect(dialog(page)).toHaveCSS('opacity', '1');
}

async function choose(page, name) {
  await dialog(page).getByText(name, { exact: true }).click();
}

async function closeWith(page, name) {
  await button(page, name).click();
  await expect(dialog(page)).toBeHidden();
}

// Every test fails on a script error, a missing file, or an error in the console.
test.beforeEach(async ({ page }) => {
  const found = [];
  problems.set(page, found);
  page.on('pageerror', (error) => found.push(String(error)));
  page.on('console', (entry) => { if (entry.type() === 'error') found.push(entry.text()); });
  page.on('response', (response) => { if (response.status() >= 400) found.push(`${response.status()} ${response.url()}`); });
  // The themes ask Google for fonts. The tests do not depend on that site.
  await page.route(/fonts\.(googleapis|gstatic)\.com/, (route) => route.fulfill({ contentType: 'text/css', body: '' }));
});

test.afterEach(async ({ page }) => {
  expect(problems.get(page)).toEqual([]);
});

test('hides the second dealer card until the end', async ({ page }) => {
  await open(page);
  await expect(cards(page, 0)).toHaveCount(2);
  await expect(cards(page, 0).nth(1)).toHaveAttribute('alt', '裏向きのカード');
  await expect(hands(page).nth(0)).toContainText(/スコア\s*$/);
  await expect(message(page)).toHaveText('');
  await press(page, 'スタンド');
  await expect(page.getByAltText('裏向きのカード')).toHaveCount(0);
  await expect(hands(page).nth(0)).toContainText(/スコア \d+/);
  await expect(message(page)).toHaveText(/^(あなたの勝ちです。|引き分けです。|あなたの負けです。)$/);
  await expect(button(page, 'ヒット')).toBeDisabled();
  await expect(button(page, 'スタンド')).toBeDisabled();
  await press(page, 'リセット');
  await expect(button(page, 'ヒット')).toBeEnabled();
  await expect(message(page)).toHaveText('');
});

test('hit adds a card and a reload keeps the game', async ({ page }) => {
  await open(page);
  await press(page, 'ヒット');
  await expect(cards(page, 1)).toHaveCount(3);
  const alts = () => page.locator('.hand img').evaluateAll((all) => all.map((i) => i.alt));
  const before = await alts();
  await page.reload();
  await settled(page);
  expect(await alts()).toEqual(before);
});

for (const [result, text] of [[1, 'あなたの勝ちです。'], [0, '引き分けです。'], [-1, 'あなたの負けです。']]) {
  test(`shows the result ${result}`, async ({ page }) => {
    await answer(page, { result, dealer: hand(18, 10, 8), player: hand(20, 12, 13) });
    await open(page);
    await expect(message(page)).toHaveText(text);
  });
}

test('says that it dealt again when the game is gone', async ({ page, context }) => {
  await open(page);
  await context.clearCookies();
  await press(page, 'ヒット');
  await expect(message(page)).toHaveText('前の対局が見つからないため、配り直しました。');
});

test('recovers after a failed request', async ({ page }) => {
  await open(page);
  await page.route('**/FrontController', (route) => route.fulfill({ status: 500, body: '' }));
  await button(page, 'ヒット').click();
  await expect(message(page)).toHaveText('通信に失敗しました。もう一度お試しください。');
  await expect(button(page, 'ヒット')).toBeEnabled();
  await page.unroute('**/FrontController');
  expect(problems.get(page).length).toBeGreaterThan(0); // only the 500 above
  problems.get(page).length = 0;
  await press(page, 'リセット');
  await expect(message(page)).toHaveText('');
});

test('fits many cards on a phone and on a wide screen', async ({ page }) => {
  await answer(page, { dealer: hand(15, 1, 2, 3, 4, 5), player: hand(28, 1, 2, 3, 4, 5, 6, 7) });
  await open(page);
  const rows = await page.locator('.hand').evaluateAll((all) => all.map((h) => {
    const count = {};
    h.querySelectorAll('img').forEach((i) => { const y = Math.round(i.getBoundingClientRect().top); count[y] = (count[y] || 0) + 1; });
    return Object.values(count);
  }));
  expect(rows).toEqual([[4, 1], [4, 3]]);
  expect(await noOverflow(page)).toBe(true);
  await page.setViewportSize({ width: 1280, height: 800 });
  expect(await noOverflow(page)).toBe(true);
  expect((await cards(page, 1).first().boundingBox()).width).toBeLessThanOrEqual(200);
});

test('keeps the buttons in one row without cut text', async ({ page }) => {
  await open(page);
  const boxes = [];
  for (const name of ['リセット', 'ヒット', 'スタンド', '設定']) {
    boxes.push((await button(page, name).boundingBox()).y);
    expect(await button(page, name).evaluate((b) => b.scrollWidth <= b.clientWidth)).toBe(true);
  }
  expect(new Set(boxes.map(Math.round)).size).toBe(1);
});

test('applies, keeps, and cancels a theme', async ({ page }) => {
  await open(page);
  expect(await theme(page)).toContain('darkly');
  const dark = await background(page);
  await openSettings(page);
  await expect(dialog(page).getByRole('radio', { name: 'Darkly', includeHidden: true })).toBeChecked();
  await choose(page, 'Yeti');
  await closeWith(page, 'キャンセル');
  expect(await theme(page)).toContain('darkly');
  await openSettings(page);
  await choose(page, 'Yeti');
  await closeWith(page, '適用');
  expect(await theme(page)).toContain('yeti');
  await expect.poll(() => background(page)).not.toBe(dark);
  await page.reload();
  await settled(page);
  expect(await theme(page)).toContain('yeti');
  await openSettings(page);
  await button(page, 'デフォルト設定').click();
  expect(await theme(page)).toContain('yeti');
  await closeWith(page, '適用');
  expect(await theme(page)).toContain('darkly');
  await expect.poll(() => background(page)).toBe(dark);
});

test('every theme loads and keeps the page inside a phone', async ({ page }) => {
  await open(page);
  const names = await page.getByRole('radio', { includeHidden: true }).evaluateAll((all) => all.map((i) => i.value));
  expect(new Set(names).size).toBe(THEMES);
  for (const name of names) {
    await page.evaluate((value) => localStorage.setItem('java_trumpcards.theme', value), name);
    await page.reload();
    await settled(page);
    expect(await theme(page)).toContain(`/${name.toLowerCase()}/`);
    expect(await page.locator('#theme-css').evaluate((link) => link.sheet !== null)).toBe(true);
    expect(await noOverflow(page)).toBe(true);
  }
});

test('keeps working with saved theme names that are old or broken', async ({ page }) => {
  await open(page);
  // Bootswatch 3 called Materia "Paper", and Litera follows its "Readable". Visitors may have saved the old names.
  for (const [old, current] of [['Paper', 'Materia'], ['Readable', 'Litera']]) {
    await page.evaluate((value) => localStorage.setItem('java_trumpcards.theme', value), old);
    await page.reload();
    await settled(page);
    expect(await theme(page)).toContain(`/${current.toLowerCase()}/`);
    await openSettings(page);
    await expect(dialog(page).getByRole('radio', { name: current, includeHidden: true })).toBeChecked();
    await closeWith(page, 'キャンセル');
  }
  await page.evaluate(() => localStorage.setItem('java_trumpcards.theme', '../../x'));
  await page.reload();
  await settled(page);
  expect(await theme(page)).toContain('darkly');
});
