const form = document.querySelector('#search-form');
const status = document.querySelector('#status');
const results = document.querySelector('#results');
const input = document.querySelector('#q');
const labels = { COMMUNITY_DISCUSSION: '網友討論', SERIES_INFORMATION: '影集資訊', PROFESSIONAL_REVIEW: '專業影評', STREAMING_PLATFORM: '觀看平台' };
const NO_MATCH_STATUSES = new Set(['NO_RESULTS', 'NO_LIVE_SEARCH']);
let category = '';
let activeRequest;
let collectionExamples = [];
let submittedQuery = '';
let selectedPersonId;
function element(tag, text, className) {
  const node = document.createElement(tag);
  if (text !== undefined) node.textContent = text;
  if (className) node.className = className;
  return node;
}
const FIXTURE_SOURCES = new Set(['BRAVE_FIXTURE', 'TAVILY_FIXTURE']);
// .example is a reserved domain (RFC 2606): fixture URLs can never open, so never render them as links.
function isReservedHost(hostname) {
  return hostname === 'example' || hostname.endsWith('.example');
}
function openableUrl(raw) {
  try {
    const url = new URL(raw);
    return ['https:', 'http:'].includes(url.protocol) && !isReservedHost(url.hostname) ? url.href : null;
  } catch { return null; }
}
function safeLink(result) {
  try {
    const url = new URL(result.url, location.origin);
    if (result.source === 'LOCAL_DEMO') return url.origin === location.origin && /^\/demo\/documents\/[a-z0-9-]+$/.test(url.pathname) ? url.href : null;
    if (FIXTURE_SOURCES.has(result.source)) return null;
    return openableUrl(url.href);
  } catch { return null; }
}
function sourceLabel(r) {
  switch (r.source) {
    case 'LOCAL_DEMO': return '本地虛構文件';
    case 'CURATED_LOCAL': return '人工核對 Wikipedia 連結';
    case 'TMDB_CATALOG': return 'TMDB 影集資料快取';
    case 'TAVILY': return `Tavily 網頁搜尋 · ${hostOf(r.url)}`;
    case 'TAVILY_FIXTURE': return `Tavily 假資料（不可開啟）· ${hostOf(r.url)}`;
    case 'BRAVE': return `Brave 網頁搜尋 · ${hostOf(r.url)}`;
    case 'BRAVE_FIXTURE': return `Brave 假資料（不可開啟）· ${hostOf(r.url)}`;
    default: return `其他來源（${r.source}）`;
  }
}
function render(items) {
  results.replaceChildren();
  for (const item of items) results.append(resultCard(item));
}
// AI fallback (A/live-foundation): AI-guessed series re-confirmed by web search, kept apart from
// the formal results and always labelled as a guess. D may restyle this section later.
function renderAiCandidates(data) {
  const candidates = data.aiCandidates || [];
  if (!candidates.length && !data.aiNotice) return;
  const section = element('section', undefined, 'ai-candidates');
  section.setAttribute('aria-label', 'AI 推測的可能影集');
  if (data.aiNotice) section.append(element('p', data.aiNotice, 'meta'));
  for (const candidate of candidates) {
    section.append(element('h2', candidate.label, 'ai-label'));
    if (candidate.participation) section.append(element('p', candidate.participation, 'meta'));
    for (const item of candidate.results) section.append(resultCard(item));
  }
  results.append(section);
}
// Minimal integration only; D may redesign this entire presentation later.
function renderFallback(data) {
  const actor = data.actor;
  if (actor && actor.status !== 'NOT_AN_ACTOR') {
    const section = element('section', undefined, 'actor-section');
    section.setAttribute('aria-label', '演員搜尋');
    section.append(element('h2', actor.message || '演員搜尋'));
    if (actor.status === 'SEVERAL_ACTORS') for (const person of actor.candidates) {
      const button = element('button', `${person.name}（ID ${person.personId}）`, 'actor-choice');
      button.type = 'button';
      button.addEventListener('click', () => { selectedPersonId = person.personId; search(submittedQuery, false); });
      section.append(button);
    }
    for (const series of actor.series || []) section.append(element('p',
      `${series.name} · ${series.role === 'MAIN' ? '主演' : series.role === 'GUEST' ? '客串' : '集數不明'} · TV ID ${series.tmdbTvId}`));
    results.append(section);
  }
  if (data.trace?.length) {
    const details = element('details'); details.append(element('summary', '搜尋與補救過程'));
    for (const step of data.trace) details.append(element('p', `${step.stage}：${step.message}`));
    const d = data.diagnostics;
    if (d) details.append(element('p', `本次網頁請求 ${d.webRequests}、AI ${d.aiRequests}、TMDB ${d.tmdbRequests}、快取命中 ${d.cacheHits}`));
    results.append(details);
  }
}
function resultCard(item) {
  {
    const r = item.result;
    const card = element('article', undefined, 'result');
    const demo = r.source === 'LOCAL_DEMO';
    card.append(element('p', `${sourceLabel(r)} · ${labels[r.category] || r.category}`, 'meta'));
    const heading = element('h2');
    const href = safeLink(r);
    const title = element(href ? 'a' : 'span', r.title);
    if (href) title.href = href;
    heading.append(title);
    card.append(heading, element('p', r.snippet));
    const details = element('details');
    details.append(element('summary', `排名分數 ${item.score.toFixed(1)} / 100 · 查看依據`));
    details.append(element('p', `關鍵字 K ${r.keywordRelevance.toFixed(1)} · 影集 M ${r.seriesRelevance.toFixed(1)} · 來源 S ${r.sourceRelevance.toFixed(1)} · 日期 F ${r.freshness.toFixed(1)}`));
    if (demo || r.source === 'CURATED_LOCAL' || r.source === 'TMDB_CATALOG') details.append(element('p',
      `K：查詢詞在索引欄位的覆蓋率；M：查詢詞在${demo ? '虛構劇名與示範別名' : '原名與有出處別名'}的覆蓋率。S/F 缺少可靠資料，以 0 分處理；不代表來源評價低。`));
    if (r.source === 'BRAVE_FIXTURE' || r.source === 'BRAVE') details.append(element('p',
      'K：查詢詞在標題與摘要的覆蓋率；M：查詢詞在標題的覆蓋率；S：依網域的初始來源權重（待校準）；F：依網頁日期，30 天內 100 分，3 年後 0 分。'));
    const evidence = r.keywordEvidence;
    if (evidence) details.append(element('p',
      `K 的關鍵字次數：標題 ${evidence.titleMatches}、摘要 ${evidence.snippetMatches}、內文 ${evidence.bodyMatches}；加權總和 W = 5×標題 + 3×摘要 + 內文 = ${evidence.weightedTotal}。`));
    if (r.originalRank) details.append(element('p', `搜尋來源原始名次：第 ${r.originalRank} 名（查詢「${r.originalQuery}」），目前列表是本系統重新排名後的順序。`));
    card.append(details);
    return card;
  }
}
function hostOf(url) {
  try { return new URL(url).hostname; } catch { return ''; }
}
let metadataRequest;
async function loadSeries(query) {
  metadataRequest?.abort();
  const request = new AbortController();
  metadataRequest = request;
  const panel = document.querySelector('#series-info');
  panel.hidden = false;
  panel.replaceChildren(element('p', '正在確認影集資訊…', 'meta'));
  panel.setAttribute('aria-busy', 'true');
  try {
    const response = await fetch('/api/series?' + new URLSearchParams({q: query}), {signal: request.signal});
    if (!response.ok) throw new Error('Metadata unavailable');
    const data = await response.json();
    if (metadataRequest !== request) return;
    panel.replaceChildren(element('p', '影集資訊 · TMDB', 'meta'));
    if (data.status === 'FOUND') {
      panel.append(element('h2', data.title), element('p', '製作國家／地區：' + (data.originCountry || '未提供')));
      const url = new URL(data.url);
      if (url.origin === 'https://www.themoviedb.org' && /^\/tv\/[1-9][0-9]*$/.test(url.pathname)) {
        const link = element('a', '在 TMDB 查看影集 →');
        link.href = url.href;
        panel.append(link);
      }
    } else {
      const messages = {
        DISABLED: '目前未啟用即時影集資訊，下方仍可搜尋本地資料。',
        UNCONFIRMED: '尚未確認唯一且符合範圍的影集。可試試完整原文劇名；下方結果仍可查看。',
        AUTHENTICATION: 'TMDB 憑證未通過驗證，請檢查伺服器設定。',
        RATE_LIMITED: 'TMDB 請求次數已達限制，請稍後再試。',
        BUSY: '影集查詢處理中，請稍後重新搜尋。',
        QUERY_TOO_LONG: '請使用 300 字以內的影集名稱。'
      };
      panel.append(element('p', messages[data.status] || '暫時無法取得影集資訊，下方搜尋不受影響。'));
    }
  } catch (error) {
    if (metadataRequest === request && error.name !== 'AbortError')
      panel.replaceChildren(element('p', '暫時無法取得影集資訊，下方搜尋不受影響。'));
  } finally { if (metadataRequest === request) panel.setAttribute('aria-busy', 'false'); }
}
async function search(query = input.value.trim(), refreshMetadata = true) {
  activeRequest?.abort();
  const request = new AbortController();
  activeRequest = request;
  results.replaceChildren();
  if (!query) {
    // A whitespace-only submit passes the `required` check. Clear the previous search too,
    // so the old series panel does not linger and category tabs do not re-run the old query.
    submittedQuery = '';
    metadataRequest?.abort();
    metadataRequest = undefined;
    const panel = document.querySelector('#series-info');
    panel.replaceChildren();
    panel.hidden = true;
    panel.setAttribute('aria-busy', 'false');
    status.textContent = '請輸入影集名稱或關鍵字。';
    resetSiteRanking('');
    results.setAttribute('aria-busy', 'false');
    // Before the first search the status line is hidden, so let the browser point at the box.
    input.value = '';
    input.reportValidity();
    return;
  }
  if (query !== submittedQuery) selectedPersonId = undefined;
  submittedQuery = query;
  if (query !== siteQuery) resetSiteRanking(query);
  document.body.classList.add('has-searched');
  if (refreshMetadata) loadSeries(query);
  results.setAttribute('aria-busy', 'true');
  status.textContent = '正在搜尋…';
  const params = new URLSearchParams({ q: query, limit: '10' });
  if (category) params.set('category', category);
  if (selectedPersonId) params.set('personId', String(selectedPersonId));
  try {
    const response = await fetch('/api/search?' + params, { signal: request.signal });
    if (!response.ok) throw new Error('HTTP ' + response.status);
    const data = await response.json();
    if (activeRequest !== request) return;
    render(data.results);
    renderAiCandidates(data);
    renderFallback(data);
    // Only plain "nothing matched" statuses get example/category hints; rejected or
    // ambiguous queries and an expired catalog are not fixed by switching category.
    if (!data.results.length && !NO_MATCH_STATUSES.has(data.status)) {
      status.textContent = data.message;
      return;
    }
    status.textContent = `${data.results.length} 筆結果。${data.message}`;
    if (!data.results.length && category) {
      const reset = element('button', '查看全部分類');
      reset.addEventListener('click', () => document.querySelector('[data-category=""]').click());
      results.append(reset);
    }
    if (!data.results.length) status.textContent += collectionExamples.length
      ? ` 可試試 ${collectionExamples.map(q => '「' + q + '」').join('、')}，或切換分類。`
      : ' 請檢查關鍵字或切換分類。';
  } catch (error) {
    if (activeRequest === request && error.name !== 'AbortError') status.textContent = '搜尋失敗，請確認服務是否啟動後重試。';
  } finally { if (activeRequest === request) results.setAttribute('aria-busy', 'false'); }
}
// Site ranking (demo stage 2): built only on demand via GET /api/site-ranking, never on every search.
const sitePanel = document.querySelector('#site-ranking');
const siteButton = document.querySelector('#site-ranking-button');
const siteStatus = document.querySelector('#site-ranking-status');
const siteList = document.querySelector('#site-ranking-list');
let siteRequest;
let siteQuery = '';
function resetSiteRanking(query) {
  siteRequest?.abort();
  siteRequest = undefined;
  siteQuery = query;
  siteList.replaceChildren();
  siteList.setAttribute('aria-busy', 'false');
  siteStatus.textContent = '';
  siteButton.disabled = false;
  sitePanel.hidden = !query;
}
function siteNodeItem(node) {
  const item = element('li', undefined, 'site-node');
  const href = openableUrl(node.url);
  const title = element(href ? 'a' : 'span', node.title || '（沒有標題）', 'site-node-title');
  if (href) title.href = href;
  item.append(title);
  item.append(element('p', node.url, 'site-node-url'));
  const score = element('p', `本頁分數 ${node.pageScore.toFixed(1)}`, 'meta');
  if (!node.contentAvailable) score.append(' · ', element('span', '內文未取得', 'site-badge'));
  item.append(score);
  if (node.children?.length) {
    const children = element('ul', undefined, 'site-children');
    for (const child of node.children) children.append(siteNodeItem(child));
    item.append(children);
  }
  return item;
}
function renderSiteRankings(sites) {
  siteList.replaceChildren();
  if (!sites.length) {
    siteStatus.textContent = '這個查詢沒有可建立網站樹的搜尋結果。';
    return;
  }
  siteStatus.textContent = `以前 3 名搜尋結果為根建立網站樹，共 ${sites.length} 個網站。網站分數 = 本頁分數 + 0.5 × 各子網頁小計（後序走訪由下往上加總）。`;
  const list = element('ol', undefined, 'site-list');
  sites.forEach((site, index) => {
    const card = element('li', undefined, 'site-card');
    card.append(element('p', `第 ${index + 1} 名 · 網站分數 ${site.siteScore.toFixed(1)}`, 'site-rank'));
    const tree = element('ul', undefined, 'site-tree');
    tree.append(siteNodeItem(site.root));
    card.append(tree);
    list.append(card);
  });
  siteList.append(list);
}
async function loadSiteRanking() {
  const query = siteQuery;
  if (!query) return;
  siteRequest?.abort();
  const request = new AbortController();
  siteRequest = request;
  siteButton.disabled = true;
  siteList.setAttribute('aria-busy', 'true');
  siteStatus.textContent = '正在建立網站樹…';
  try {
    const response = await fetch('/api/site-ranking?' + new URLSearchParams({q: query}), {signal: request.signal});
    if (!response.ok) throw new Error('HTTP ' + response.status);
    const sites = await response.json();
    if (siteRequest !== request) return;
    renderSiteRankings(sites);
  } catch (error) {
    if (siteRequest === request && error.name !== 'AbortError')
      siteStatus.textContent = '網站排名暫時無法取得，上方搜尋結果不受影響；可稍後再按一次。';
  } finally {
    if (siteRequest === request) { siteButton.disabled = false; siteList.setAttribute('aria-busy', 'false'); }
  }
}
siteButton.addEventListener('click', loadSiteRanking);
form.addEventListener('submit', event => { event.preventDefault(); search(); });
document.querySelectorAll('[data-category]').forEach(button => button.addEventListener('click', () => {
  category = button.dataset.category;
  document.querySelectorAll('[data-category]').forEach(b => b.setAttribute('aria-pressed', String(b === button)));
  if (submittedQuery) search(submittedQuery, false);
}));
const examples = document.querySelector('.examples');
examples.addEventListener('click', event => {
  const button = event.target.closest('[data-query]');
  if (button && examples.contains(button)) { input.value = button.dataset.query; search(); }
});
async function loadCollection() {
  const banner = document.querySelector('#collection-info');
  try {
    const response = await fetch('/api/collection');
    if (!response.ok) throw new Error('Collection unavailable');
    const data = await response.json();
    collectionExamples = data.examples;
    banner.textContent = data.message;
    examples.replaceChildren();
    if (data.examples.length) examples.append(document.createTextNode('試試：'));
    for (const query of data.examples) {
      const button = element('button', query);
      button.type = 'button'; button.dataset.query = query;
      examples.append(button);
    }
  } catch { banner.textContent = '無法讀取資料集設定；請依搜尋結果的來源標記判讀，或重新整理頁面。'; }
}
loadCollection();
