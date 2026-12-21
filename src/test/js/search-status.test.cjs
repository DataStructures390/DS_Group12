// Run with node --test src/test/js/search-status.test.cjs (no network or packages).
const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const path = require('node:path');

function app() {
  const requests = [];
  const nodes = new Map();
  function querySelector(selector) {
    if (!nodes.has(selector)) nodes.set(selector, {
      dataset: {}, addEventListener() {}, setAttribute() {}, removeAttribute() {}, replaceChildren() {}, focus() {}
    });
    return nodes.get(selector);
  }
  const context = vm.createContext({
    document: { querySelector, querySelectorAll: () => [], body: { classList: { add() {} } } },
    fetch(url) { requests.push(url); return Promise.resolve({ ok: false }); },
    AbortController, URLSearchParams
  });
  vm.runInContext(fs.readFileSync(path.join(__dirname, '../../main/resources/static/app.js'), 'utf8'), context);
  return { ...context, requests, querySelector };
}

test('invalid inputs never send a search or metadata request', async () => {
  const ui = app();
  for (const query of ['', '  ', '？！……！！！', '🍎🎬', '1️⃣', '🆒']) {
    await ui.search(query);
    assert.match(ui.querySelector('#status').textContent, /請輸入劇名、角色或演員名/);
  }
  assert.deepEqual(ui.requests, ['/api/collection']);
  for (const title of ['24', '老白', '오징어 게임', 'Dark 🎬']) assert.ok(ui.hasSearchTerm(title));
});

test('web quota does not imply AI failure, even with local or extension results', () => {
  const ui = app();
  for (const results of [[], [{}]]) {
    const summary = ui.searchSummary({ results, outOfScope: [{}], status: 'PROVIDER_ERROR',
      message: '網頁搜尋額度已用完；本次啟動的 Tavily 查詢次數已達上限（15 次）',
      aiNotice: '服務未連接，略過 AI 補救。' });
    assert.match(summary.headline, /網頁搜尋次數用完/);
    assert.equal(summary.aiWarning, '');
    if (results.length) assert.match(summary.headline, /1 筆結果/);
  }
});

test('Gemini budget, temporary errors and skipped AI are distinct', () => {
  const ui = app();
  const summary = message => ui.searchSummary({ results: [], status: 'PROVIDER_ERROR', message,
    aiNotice: '服務未連接，略過 AI 補救。', outOfScope: [{}] });
  assert.equal(summary('本次啟動的 AI 呼叫次數已達上限（5 次）').aiWarning, 'AI 建議次數用完。');
  const failed = summary('AI 服務暫時無法使用（HTTP 503）。');
  assert.match(failed.aiWarning, /暫時無法使用/);
  assert.doesNotMatch(failed.headline, /HTTP|你可能想找/);
  assert.equal(summary('網頁搜尋暫時無法使用（HTTP 400）。').aiWarning, '');
});
