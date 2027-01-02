const { test, expect } = require('@playwright/test');

const THEMES = 17;
const problems = new WeakMap();

const button = (page, name) => page.getByRole('button', { name, exact: true });
const hands = (page) => page.locator('.hand');
const cards = (page, hand) => hands(page).nth(hand).locator('img');
const message = (page) => page.getByRole('status');
const dialog = (page) => page.getByRole('dialog');

const bet = (page) => page.getByLabel('ベット額');
const chips = (page) => page.locator('.chips');
const TAKEN = ['ヒット', 'スタンド', 'ダブルダウン', 'スプリット', 'サレンダー'];

// Waits for the reply and for the images that it brings.
async function settled(page) {
  await expect(page.locator('main')).toHaveAttribute('aria-busy', 'false');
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

const suits = ['SPADE', 'CLOVER', 'HEART', 'DIAMOND'];
const dealt = (values) => values.map((value, i) => ({ design: suits[i % 4], value }));
const hand = (score, values, more) => ({
  score, cards: dealt(values), bet: 100, stood: false, doubled: false, busted: false, isBlackJack: false,
  canSplit: false, surrendered: false, canSurrender: false, ...more,
});

// The reply of the server to everything, and the list of what the page sends from then on.
async function answer(page, game, gameLost = false) {
  const sent = [];
  await page.route('**/FrontController', (route) => {
    sent.push(Object.fromEntries(new URLSearchParams(route.request().postData())));
    return route.fulfill({ json: { gameLost, game: {
      dealer: { score: 0, cards: dealt([10]), chips: 1000 }, player: { score: 0, cards: null, chips: 900 },
      hands: [hand(16, [10, 6])], currentHandIdx: 0, phase: 4, doubleDownBlock: 0, insuranceBet: 0, message: '', ...game,
    } } });
  });
  return sent;
}

// Plays the open round to its end, whatever was dealt.
async function finish(page) {
  if (await button(page, '辞退').isVisible()) await press(page, '辞退');
  if (await button(page, 'スタンド').isVisible()) await press(page, 'スタンド');
  await expect(button(page, '次のラウンド')).toBeVisible();
}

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

test('plays a round from the bet to the next one', async ({ page }) => {
  await open(page);
  await expect(chips(page)).toHaveText('チップ 1000');
  await expect(message(page)).toHaveText('ベット額を決めて、ベットしてください。');
  for (const name of [...TAKEN, 'インシュランス', '辞退', '次のラウンド']) await expect(button(page, name)).toBeHidden();
  await bet(page).fill('50');
  await press(page, 'ベットする');
  await expect(bet(page)).toBeHidden();
  await expect(hands(page)).toHaveCount(2);
  await expect(hands(page).nth(1)).toContainText('ベット 50');
  await finish(page);
  await expect(page.getByAltText('裏向きのカード')).toHaveCount(0);
  await expect(hands(page).nth(0)).toContainText(/スコア \d+/);
  await expect(hands(page).nth(1)).toContainText(/勝ち \+(50|75)|引き分け ±0|負け −50/);
  await expect(message(page)).toHaveText(/^(あなたの勝ちです。|引き分けです。|あなたの負けです。)$/);
  await expect(chips(page)).toHaveText(/^チップ (1075|1050|1000|950)$/);
  await press(page, '次のラウンド');
  await expect(hands(page)).toHaveCount(0);
  await expect(bet(page)).toHaveValue('50');
});

test('hides the second dealer card until the end', async ({ page }) => {
  await answer(page, {});
  await open(page);
  await expect(cards(page, 0)).toHaveCount(2);
  await expect(cards(page, 0).nth(0)).toHaveAttribute('alt', 'スペードの10');
  await expect(cards(page, 0).nth(1)).toHaveAttribute('alt', '裏向きのカード');
  await expect(hands(page).nth(0)).not.toContainText(/スコア \d/);
  await expect(hands(page).nth(1)).toContainText('スコア 16');
});

test('a reload keeps the game', async ({ page }) => {
  await open(page);
  await press(page, 'ベットする');
  const shown = () => page.locator('.hand img').evaluateAll((all) => all.map((i) => i.alt));
  const before = await shown();
  expect(before.length).toBeGreaterThanOrEqual(4);
  await page.reload();
  await settled(page);
  expect(await shown()).toEqual(before);
});

test('sends the bet', async ({ page }) => {
  const sent = await answer(page, { phase: 1, hands: [hand(0, [], { bet: 0 })], dealer: { score: 0, cards: [], chips: 1000 } });
  await open(page);
  await bet(page).fill('250');
  await bet(page).press('Enter');
  await settled(page);
  await press(page, 'ベットする');
  expect(sent).toEqual([{ func: 'state' }, { func: 'bet', amount: '250' }, { func: 'bet', amount: '250' }]);
});

test('does not send a bet without a number', async ({ page }) => {
  const sent = await answer(page, { phase: 1, hands: [hand(0, [], { bet: 0 })] });
  await open(page);
  await expect(message(page)).toHaveText('ベット額を決めて、ベットしてください。');
  await bet(page).fill('');
  await button(page, 'ベットする').click();
  await expect(message(page)).toHaveText('ベット額は 10 から 10000 までの 10 の倍数にしてください。');
  await bet(page).fill('99999999999'); // more than the server can read
  await button(page, 'ベットする').click();
  await settled(page);
  await expect(message(page)).toHaveText('ベット額は 10 から 10000 までの 10 の倍数にしてください。');
  expect(sent).toEqual([{ func: 'state' }]);
});

for (const [amount, text] of [['15', 'ベット額は 10 から 10000 までの 10 の倍数にしてください。'], ['2000', 'チップが足りません。']]) {
  test(`says why the server refused a bet of ${amount}`, async ({ page }) => {
    await open(page);
    await bet(page).fill(amount);
    await press(page, 'ベットする');
    await expect(message(page)).toHaveText(text);
    await expect(hands(page)).toHaveCount(0);
    await expect(bet(page)).toHaveValue(amount);
  });
}

for (const [refusal, text] of [
  ['deck exhausted', '山札が足りません。ほかの操作を選んでください。'],
  ['Insufficient chips for split.', 'チップが足りません。'],
  ['Maximum number of hands reached.', 'これ以上スプリットできません。'],
  ['Something new.', 'その操作はできません。'],
]) {
  test(`says in Japanese: ${refusal}`, async ({ page }) => {
    await answer(page, { message: refusal });
    await open(page);
    await expect(message(page)).toHaveText(text);
  });
}

test('sends a double click only once', async ({ page }) => {
  const sent = await answer(page, {});
  await open(page);
  await button(page, 'ヒット').evaluate((b) => { b.click(); b.click(); });
  await settled(page);
  expect(sent).toEqual([{ func: 'state' }, { func: 'hit' }]);
});

test('sends the bet once when Enter is pressed twice', async ({ page }) => {
  const sent = await answer(page, { phase: 1, hands: [hand(0, [], { bet: 0 })] });
  await open(page);
  await bet(page).evaluate((input) => { input.form.requestSubmit(); input.form.requestSubmit(); });
  await settled(page);
  expect(sent).toEqual([{ func: 'state' }, { func: 'bet', amount: '100' }]);
});

test('says that the chips were filled up', async ({ page }) => {
  await answer(page, { phase: 5, player: { score: 0, cards: null, chips: 0 }, hands: [hand(20, [10, 10], { result: -1, netChange: -100 })] });
  await open(page);
  await page.unroute('**/FrontController');
  await answer(page, { phase: 1, player: { score: 0, cards: null, chips: 1000 }, hands: [hand(0, [], { bet: 0 })] });
  await press(page, '次のラウンド');
  await expect(message(page)).toHaveText('チップが足りなくなったため、補充しました。');
});

for (const [name, func] of [['ヒット', 'hit'], ['スタンド', 'stand'], ['ダブルダウン', 'doubledown'], ['スプリット', 'split'], ['サレンダー', 'surrender']]) {
  test(`${name} sends ${func}`, async ({ page }) => {
    const sent = await answer(page, { hands: [hand(16, [8, 8], { canSplit: true, canSurrender: true })] });
    await open(page);
    await press(page, name);
    expect(sent).toEqual([{ func: 'state' }, { func }]);
  });
}

test('offers only the moves that the current hand can make', async ({ page }) => {
  await answer(page, {
    currentHandIdx: 1, doubleDownBlock: 2,
    hands: [hand(20, [10, 10], { canSplit: true, canSurrender: true, stood: true }), hand(15, [8, 3, 4])],
  });
  await open(page);
  for (const name of ['ヒット', 'スタンド']) await expect(button(page, name)).toBeEnabled();
  for (const name of ['ダブルダウン', 'スプリット', 'サレンダー']) await expect(button(page, name)).toBeDisabled();
  await expect(hands(page).nth(1)).toContainText('プレイヤー手札 1');
  await expect(hands(page).nth(2)).toContainText('プレイヤー手札 2');
  await expect(page.locator('.hand[aria-current="true"]')).toHaveCount(1);
  await expect(hands(page).nth(2)).toHaveAttribute('aria-current', 'true');
});

for (const [name, func] of [['インシュランス', 'insurance'], ['辞退', 'declineinsurance']]) {
  test(`${name} sends ${func}`, async ({ page }) => {
    const sent = await answer(page, { phase: 3, dealer: { score: 0, cards: dealt([1]), chips: 1000 } });
    await open(page);
    await expect(message(page)).toHaveText('ディーラーのブラックジャックに備えますか？');
    for (const other of [...TAKEN, '次のラウンド', 'ベットする']) await expect(button(page, other)).toBeHidden();
    await press(page, name);
    expect(sent).toEqual([{ func: 'state' }, { func }]);
  });
}

for (const [result, text, label, netChange] of [
  [1, 'あなたの勝ちです。', '勝ち +100', 100], [0, '引き分けです。', '引き分け ±0', 0], [-1, 'あなたの負けです。', '負け −100', -100],
]) {
  test(`shows the result ${result}`, async ({ page }) => {
    await answer(page, { phase: 5, dealer: { score: 18, cards: dealt([10, 8]), chips: 1000 }, hands: [hand(20, [12, 13], { result, netChange })] });
    await open(page);
    await expect(message(page)).toHaveText(text);
    await expect(hands(page).nth(1)).toContainText(label);
  });
}

test('shows the result of each hand, and the insurance', async ({ page }) => {
  await answer(page, {
    phase: 5, insuranceBet: 50, dealer: { score: 19, cards: dealt([1, 8]), chips: 1000 },
    hands: [
      hand(20, [10, 10], { result: 1, netChange: 100 }),
      hand(25, [10, 6, 9], { result: -1, netChange: -200, bet: 200, doubled: true, busted: true }),
      hand(16, [10, 6], { result: -1, netChange: -50, surrendered: true }),
    ],
  });
  await open(page);
  await expect(message(page)).toHaveText('ラウンド終了です。');
  for (const [at, label] of [[1, '勝ち +100'], [2, 'バースト −200'], [3, 'サレンダー −50']]) await expect(hands(page).nth(at)).toContainText(label);
  await expect(hands(page).nth(2)).toContainText('ベット 200');
  await expect(page.locator('.trumpcards_field')).toContainText('インシュランス 50');
  await expect(page.locator('.hand[aria-current="true"]')).toHaveCount(0);
});

test('says that it started again when the game is gone', async ({ page, context }) => {
  await open(page);
  await press(page, 'ベットする');
  await context.clearCookies();
  await press(page, await button(page, '次のラウンド').isVisible() ? '次のラウンド' : await button(page, '辞退').isVisible() ? '辞退' : 'スタンド');
  await expect(message(page)).toHaveText('前の対局が見つからないため、新しく始めました。');
  await expect(chips(page)).toHaveText('チップ 1000');
});

test('says on a reload that the game is gone', async ({ page }) => {
  await answer(page, { phase: 1, hands: [hand(0, [], { bet: 0 })] }, true);
  await open(page);
  await expect(message(page)).toHaveText('前の対局が見つからないため、新しく始めました。');
});

test('keeps the focus for the keyboard', async ({ page }) => {
  await answer(page, {});
  await open(page);
  await button(page, 'ヒット').focus();
  await page.keyboard.press('Enter');
  await settled(page);
  await expect(button(page, 'ヒット')).toBeFocused();
  await page.unroute('**/FrontController');
  await answer(page, { phase: 5, hands: [hand(26, [10, 6, 10], { busted: true, result: -1, netChange: -100 })] });
  await page.keyboard.press('Enter');
  await settled(page);
  await expect(button(page, '次のラウンド')).toBeFocused();
  await page.unroute('**/FrontController');
  await answer(page, { phase: 1, hands: [hand(0, [], { bet: 0 })] });
  await page.keyboard.press('Enter');
  await settled(page);
  await expect(button(page, 'ベットする')).toBeFocused(); // not the field, which would open the keyboard of a phone
});

test('a browser with the cookie of an ended session hears that the game is gone', async ({ page, context, baseURL }) => {
  await context.addCookies([{ name: 'JSESSIONID', value: '0123456789ABCDEF0123456789ABCDEF', url: baseURL }]);
  await open(page);
  await expect(message(page)).toHaveText('前の対局が見つからないため、新しく始めました。');
});

test('can try again when the first request fails', async ({ page }) => {
  await page.route('**/FrontController', (route) => route.fulfill({ status: 500, body: '' }));
  await open(page);
  await expect(message(page)).toHaveText('通信に失敗しました。もう一度お試しください。');
  await expect(page.locator('main button:visible')).toHaveText(['もう一度試す', '設定']);
  await page.unroute('**/FrontController');
  problems.get(page).length = 0; // the 500 above
  await press(page, 'もう一度試す');
  await expect(button(page, 'もう一度試す')).toBeHidden();
  await expect(chips(page)).toHaveText('チップ 1000');
});

// The server may have carried out the move whose reply got lost, so the page must not offer it again at once.
test('reads the state again after a lost reply', async ({ page }) => {
  await open(page);
  await page.route('**/FrontController', async (route) => {
    await route.fetch();
    await route.fulfill({ status: 500, body: '' });
  });
  await press(page, 'ベットする');
  await expect(message(page)).toHaveText('通信に失敗しました。もう一度お試しください。');
  await expect(page.locator('main button:visible')).toHaveText(['もう一度試す', '設定']);
  await expect(bet(page)).toBeHidden();
  await page.unroute('**/FrontController');
  problems.get(page).length = 0; // the 500 above
  await press(page, 'もう一度試す');
  await expect(hands(page)).toHaveCount(2);
  await expect(button(page, 'もう一度試す')).toBeHidden();
});

test('fits many cards and hands on a phone and on a wide screen', async ({ page }) => {
  await answer(page, {
    dealer: { score: 15, cards: dealt([1, 2, 3, 4, 5]), chips: 1000 }, phase: 5,
    hands: [7, 2, 2, 2].map((count) => hand(20, [1, 2, 3, 4, 5, 6, 7].slice(0, count), { result: 1, netChange: 10000, bet: 10000 })),
  });
  await open(page);
  const rows = await hands(page).evaluateAll((all) => all.slice(0, 2).map((h) => {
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

for (const phase of [1, 3, 4, 5]) {
  test(`keeps the buttons of phase ${phase} on a phone without cut text`, async ({ page }) => {
    await answer(page, { phase, hands: [hand(20, [10, 10], { result: 0, netChange: 0 })] });
    await open(page);
    const shown = page.locator('main button:visible');
    expect(await shown.count()).toBe({ 1: 2, 3: 3, 4: 6, 5: 2 }[phase]);
    for (const one of await shown.all()) {
      expect(await one.evaluate((b) => b.scrollWidth <= b.clientWidth && b.getBoundingClientRect().right <= innerWidth)).toBe(true);
      expect(await one.evaluate((b) => { // the text stays on one line
        const range = document.createRange();
        range.selectNodeContents(b);
        return new Set([...range.getClientRects()].map((r) => Math.round(r.top))).size;
      })).toBe(1);
    }
  });
}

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
