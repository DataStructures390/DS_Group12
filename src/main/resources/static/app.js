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
// One status line, four visibly different states: loading, error, empty (no results), notice/ok.
status.tabIndex = -1;
function setStatus(text, state) {
  status.textContent = text;
  status.dataset.state = state;
}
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
const viewKey = 'dramaradar.resultView';
let tickets = false;
try { tickets = localStorage.getItem(viewKey) === 'ticket'; } catch { /* Storage may be blocked. */ }

function characterHintsSection(hints) {
  const section = element('section', undefined, 'character-hints');
  section.append(element('strong', '你可能在找：'));
  for (const hint of hints) {
    const group = element('div', undefined, 'character-option');
    const button = element('button', hint.work + ' · ' + hint.character, 'related-chip');
    button.type = 'button';
    button.disabled = !!hint.searched;
    button.addEventListener('click', async () => {
      input.value = hint.work;
      await search();
      status.focus();
    });
    group.append(button, element('small', hint.label + (hint.searched ? ' · 已顯示這部的結果' : '')));
    section.append(group);
  }
  return section;
}

// The API also serves diagnostic clients. Keep its technical notices out of the headline.
const snapshotNotice = '（重用尚未到期的搜尋快照，未發出新的網頁請求。）';
function searchSummary(data) {
  const message = (data.message || '').replace(snapshotNotice, '').trim();
  const cached = data.diagnostics?.snapshotHit || data.message?.includes(snapshotNotice);
  const webLimit = /網頁搜尋(?:額度|次數)已?用完|(?:Tavily|Brave) 查詢次數已達上限/.test(message);
  const aiLimit = /AI 呼叫次數已達上限|AI 服務.*額度用盡/.test(message);
  const aiFailed = aiLimit || /GEMINI_API_KEY|AI (服務|金鑰|呼叫次數|請求|補救未啟用)/.test(message)
    || (data.status === 'TIMEOUT' && data.diagnostics?.aiRequests > 0);
  // A skipped AI stage is not evidence of a Gemini failure.
  const aiWarning = aiLimit ? 'AI 建議次數用完。' : aiFailed ? 'AI 建議暫時無法使用，可稍後再試。' : '';
  const count = data.results.length;
  const names = [...new Set([
    ...(data.aiCandidates || []).map(candidate => candidate.candidate),
    ...(data.characterHints || []).map(hint => hint.work)
  ].filter(name => typeof name === 'string' && name.trim()))];
  const empty = !count && (NO_MATCH_STATUSES.has(data.status) || data.status === 'AI_CANDIDATES'
    || data.outOfScope?.length || aiFailed);
  let headline = message;
  if (empty) {
    headline = '0 筆結果，這個查詢跟真人影集無關（或找不到符合的真人影集）。';
    // The suffix after the old extension prompt may contain a provider warning.
    if (data.outOfScope?.length && !aiFailed) {
      const warning = message.replace('這個查詢跟真人影集無關（或找不到符合的真人影集），但你可能想找：', '')
        .replace(/（HTTP \d{3}）/g, '').trim();
      if (warning) headline += ' ' + warning;
    }
    if (names.length) headline += '你可能想找：' + names.map(name => '《' + name + '》').join('、');
  } else if (count) {
    headline = count + ' 筆結果。' + (aiFailed ? '' : message);
  }
  // Q10: offer examples only for an ordinary no-match with no extension links.
  if (!count && !data.outOfScope?.length && NO_MATCH_STATUSES.has(data.status)) {
    headline += collectionExamples.length
      ? ` 可試試 ${collectionExamples.map(q => '「' + q + '」').join('、')}，或切換分類。`
      : ' 請檢查關鍵字或切換分類。';
  }
  if (webLimit) headline = (count ? count + ' 筆結果。' : '') + '網頁搜尋次數用完。';
  return { headline, cached, aiWarning, state: count ? 'ok' : empty ? 'empty' : 'notice' };
}

function renderResults(data) {
  results.replaceChildren();
  const summary = searchSummary(data);
  setStatus(summary.headline, summary.state);
  if (summary.aiWarning) {
    results.append(element('p', summary.aiWarning, 'ai-unavailable'));
  }
  if (data.characterHints?.length) results.append(characterHintsSection(data.characterHints));
  const related = relatedKeywordsSection(data.relatedKeywords);
  if (related) results.append(related);
  if (data.results.length || data.aiCandidates?.some(candidate => candidate.results.length)) {
    const toggle = element('button', tickets ? '切換為簡潔樣式' : '切換為票券樣式', 'view-toggle');
    toggle.type = 'button';
    toggle.addEventListener('click', () => {
      tickets = !tickets;
      try { localStorage.setItem(viewKey, tickets ? 'ticket' : 'compact'); } catch { /* Session only. */ }
      renderResults(data);
      results.querySelector('.view-toggle').focus({ preventScroll: true });
    });
    results.append(toggle);
  }
  data.results.forEach((item, index) => results.append(resultCard(item, index + 1)));
  renderAiCandidates(data, !!summary.aiWarning);
  renderOutOfScope(data);
  renderFallback(data, summary.cached);
  if (summary.state === 'empty' && category) {
    const reset = element('button', '查看全部分類');
    reset.addEventListener('click', () => document.querySelector('[data-category=""]').click());
    results.append(reset);
  }
}

function engineOf(source) {
  if (source.startsWith('TAVILY')) return 'Tavily';
  if (source.startsWith('BRAVE')) return 'Brave';
  return '搜尋來源';
}
// Demo stage 3: show our re-ranked position next to the search engine's original position.
function rankComparison(r, rank) {
  const ours = category ? `此分類重排後第 ${rank} 名` : `重排後第 ${rank} 名`;
  const line = element('p', undefined, 'rank-compare');
  line.append(element('span', ours, 'rank-ours'));
  line.append(element('span', r.originalRank ? `${engineOf(r.source)} 原始第 ${r.originalRank} 名` : '本地資料，沒有搜尋來源名次', 'rank-original'));
  return line;
}
// AI fallback (A/live-foundation): AI-guessed series re-confirmed by web search, kept apart from
// the formal results and always labelled as a guess. D may restyle this section later.
function renderAiCandidates(data, unavailable) {
  const candidates = data.aiCandidates || [];
  if (!candidates.length) return;
  const section = element('section', undefined, 'ai-candidates');
  section.setAttribute('aria-label', 'AI 推測的可能影集');
  if (data.aiNotice && !unavailable) section.append(element('p', data.aiNotice, 'meta'));
  for (const candidate of candidates) {
    section.append(element('h2', candidate.label, 'ai-label'));
    if (candidate.participation) section.append(element('p', candidate.participation, 'meta'));
    for (const item of candidate.results) section.append(resultCard(item));
  }
  results.append(section);
}
// Minimal integration only; D may redesign this entire presentation later.
function renderFallback(data, cached) {
  const actor = data.actor;
  if (actor && actor.status !== 'NOT_AN_ACTOR') {
    const section = element('section', undefined, 'actor-section');
    section.setAttribute('aria-label', '演員搜尋');
    section.append(element('h2', actor.message || '演員搜尋'));
    if (actor.status === 'SEVERAL_ACTORS') for (const person of actor.candidates) {
      const button = element('button', `${person.name}（ID ${person.personId}）`, 'actor-choice');
      button.type = 'button';
      button.addEventListener('click', async () => { selectedPersonId = person.personId; await search(submittedQuery, false); status.focus(); });
      section.append(button);
    }
    for (const series of actor.series || []) section.append(element('p',
      `${series.name} · ${series.role === 'MAIN' ? '主演' : series.role === 'GUEST' ? '客串' : '集數不明'} · TV ID ${series.tmdbTvId}`));
    results.append(section);
  }
  if (cached || data.trace?.length) {
    const details = element('details'); details.append(element('summary', '搜尋與補救過程'));
    if (cached) details.append(element('p', '已重用搜尋快照，未發出新的網頁請求。'));
    for (const step of data.trace || []) details.append(element('p', `${step.stage}：${step.message}`));
    const d = data.diagnostics;
    if (d) details.append(element('p', `本次網頁請求 ${d.webRequests}、AI ${d.aiRequests}、TMDB ${d.tmdbRequests}、快取命中 ${d.cacheHits}`));
    results.append(details);
  }
}
// Demo stage 4: terms shared by several top-ranked pages; clicking one searches for it.
function relatedKeywordsSection(keywords) {
  if (!keywords?.length) return null;
  const section = element('section', undefined, 'related-keywords');
  section.setAttribute('aria-label', '相關關鍵字');
  section.append(element('p', '相關關鍵字（由前幾名網頁內文統計，點一下用這個詞搜尋）', 'meta'));
  const list = element('div', undefined, 'related-list');
  for (const keyword of keywords) {
    const button = element('button', undefined, 'related-chip');
    button.type = 'button';
    button.append(keyword.term, element('span', `${keyword.pageCount} 頁`, 'related-count'));
    button.setAttribute('aria-label', `${keyword.term}，出現在 ${keyword.pageCount} 個網頁，用這個詞搜尋`);
    button.addEventListener('click', async () => { input.value = keyword.term; await search(); status.focus(); });
    list.append(button);
  }
  section.append(list);
  return section;
}
// Out-of-scope links: never ranked, never counted as results; always labelled as unverified.
// Grouped by media type (#88). C's MediaType values arrive as item.mediaType once A wires them;
// until then the existing reason text (動畫／電影／綜藝／實境／其他非影集) decides the group.
const MEDIA_GROUPS = [
  { type: 'ANIMATION', reason: '動畫', label: '動畫' },
  { type: 'MOVIE', reason: '電影', label: '電影' },
  { type: 'VARIETY', reason: '綜藝', label: '綜藝' },
  { type: 'REALITY', reason: '實境', label: '實境節目' },
  { type: 'OTHER', reason: null, label: '其他（類型未確認）' },
];
function mediaGroupOf(item) {
  const byType = MEDIA_GROUPS.find(g => g.type === item.mediaType);
  if (byType) return byType;
  return MEDIA_GROUPS.find(g => g.reason && g.reason === item.reason) || MEDIA_GROUPS[MEDIA_GROUPS.length - 1];
}
// Work info from TMDB (A's contract for #88): { title, mediaType, tmdbUrl } or null.
// The backend sends it once B's recognizer exists; null is the normal case, so nothing is shown.
// tmdbUrl comes from the backend; the front end never invents an ID. It must be an HTTPS TMDB
// /tv/ or /movie/ page (with or without www, optionally /tv/1399-slug). Only the type and ID are
// kept, so query strings, fragments and slugs are dropped: https://www.themoviedb.org/tv/1399.
function tmdbWorkUrl(value) {
  try {
    const url = new URL(value);
    if (url.protocol !== 'https:' || !['www.themoviedb.org', 'themoviedb.org'].includes(url.hostname) || url.port) return null;
    const match = /^\/(tv|movie)\/([1-9][0-9]*)(?:-[^/]*)?\/?$/.exec(url.pathname);
    return match ? `https://www.themoviedb.org/${match[1]}/${match[2]}` : null;
  } catch { return null; }
}
function workCard(work) {
  if (!work || typeof work.title !== 'string' || !work.title.trim()) return null;
  const box = element('div', undefined, 'work-card');
  const group = MEDIA_GROUPS.find(g => g.type === work.mediaType);
  box.append(element('span', group ? `TMDB 作品 · ${group.label}` : 'TMDB 作品', 'work-card-label'),
    element('span', work.title, 'work-card-title'));
  const href = tmdbWorkUrl(work.tmdbUrl);
  if (href) {
    const link = element('a', '在 TMDB 查看作品 →');
    link.href = href;
    link.setAttribute('aria-label', `在 TMDB 查看 ${work.title}`);
    box.append(link);
  }
  return box;
}
function shortSnippet(text) {
  const clean = (text || '').replace(/[#*|\s]+/gu, ' ').trim();
  const chars = Array.from(clean);
  return chars.length > 160 ? chars.slice(0, 159).join('') + '…' : clean;
}

function resultHeading(r, href) {
  const heading = element('h2');
  const title = element(href ? 'a' : 'span', r.title);
  if (href) title.href = href;
  heading.append(title);
  return heading;
}

function compactCard(r, rank, group) {
  const card = element('article', undefined, 'result compact-result');
  const host = hostOf(r.url).replace(/^www\./, '') || sourceLabel(r);
  const meta = element('p', [host, group || labels[r.category] || r.category].filter(Boolean).join(' · '), 'meta');
  if (rank) {
    meta.append(' · ' + (category ? '此分類' : '') + '重排後第 ' + rank + ' 名');
    if (r.originalRank) meta.append(' · ' + engineOf(r.source) + ' 原始第 ' + r.originalRank + ' 名');
  }
  const href = group ? (FIXTURE_SOURCES.has(r.source) ? null : openableUrl(r.url)) : safeLink(r);
  const heading = resultHeading(r, href);
  if (group) heading.setAttribute('aria-level', '4');
  card.append(meta, heading);
  if (r.snippet) card.append(element('p', shortSnippet(r.snippet), 'short-snippet'));
  return card;
}

function outOfScopeCard(item) {
  const card = compactCard(item, null, mediaGroupOf(item).label);
  card.classList.add('out-of-scope-item');
  const work = workCard(item.work);
  if (work) card.append(work);
  return card;
}
function renderOutOfScope(data) {
  const items = data.outOfScope || [];
  if (!items.length) return;
  const section = element('section', undefined, 'out-of-scope');
  section.setAttribute('aria-label', '延伸結果（不在收錄範圍）');
  // The service message already carries the spec's "你可能想找" prompt; keep the heading factual.
  section.append(element('h2', '延伸結果（不在收錄範圍、未經作品驗證）', 'out-of-scope-heading'));
  section.append(element('p', '以下依類型分組，不計入正式排名。', 'meta out-of-scope-note'));
  const groups = new Map(MEDIA_GROUPS.map(g => [g, []]));
  for (const item of items) groups.get(mediaGroupOf(item)).push(item);
  for (const [group, members] of groups) {
    if (!members.length) continue;
    const box = element('section', undefined, 'out-of-scope-group');
    box.dataset.mediaType = group.type;
    const title = element('h3', undefined, 'out-of-scope-group-heading');
    title.append(element('span', group.label, 'media-badge'), element('span', `${members.length} 筆`, 'media-count'));
    box.append(title);
    for (const item of members) box.append(outOfScopeCard(item));
    section.append(box);
  }
  results.append(section);
}
function scoreDetails(item) {
  const r = item.result;
  const demo = r.source === 'LOCAL_DEMO';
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
  if (r.originalRank) details.append(element('p', `原始名次來自 ${engineOf(r.source)} 對「${r.originalQuery}」的搜尋；不同來源查詢的名次不能直接互相比較，去重後也可能缺號。`));
  return details;
}

function resultCard(item, rank) {
  if (tickets) return ticketCard(item, rank);
  const card = compactCard(item.result, rank);
  card.append(scoreDetails(item));
  return card;
}

function ticketCard(item, rank) {
  const r = item.result;
  const card = element('article', undefined, 'result ticket-result');
  const body = element('div', undefined, 'ticket-main');
  const ornament = element('div', undefined, 'ticket-letterhead');
  ornament.setAttribute('aria-hidden', 'true');
  ornament.append(element('span', '✦', 'ticket-rosette'), element('span', '追劇雷達 · 好戲選映'), element('span', 'DRAMA RADAR · 12', 'ticket-edition'));
  body.append(ornament);
  body.append(element('p', `${sourceLabel(r)} · ${labels[r.category] || r.category}`, 'meta'));
  if (rank) body.append(rankComparison(r, rank));
  body.append(resultHeading(r, safeLink(r)), element('p', r.snippet), scoreDetails(item));
  const imprint = element('div', undefined, 'ticket-imprint');
  imprint.setAttribute('aria-hidden', 'true');
  imprint.append(element('span', 'DRAMARADAR · 影集收藏'), element('span', rank ? `NO. 12 — ${String(rank).padStart(3, '0')}` : 'AI · 可能是'));
  body.append(imprint);
  const stub = element('div', undefined, 'ticket-stub');
  stub.setAttribute('aria-hidden', 'true');
  stub.append(element('span', '✦', 'ticket-stub-flower'), element('span', '影集票根', 'ticket-stub-label'),
    element('span', rank ? String(rank).padStart(2, '0') : 'TV', 'ticket-number'),
    element('span', 'DRAMARADAR', 'ticket-stub-brand'),
    element('span', undefined, 'ticket-barcode'));
  card.append(body, stub);
  return card;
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
function hasSearchTerm(query) {
  return /[\p{L}\p{Nd}]/u.test(query.replace(/[0-9]\uFE0F?\u20E3/gu, ''));
}

async function search(query = input.value.trim(), refreshMetadata = true) {
  activeRequest?.abort();
  const request = new AbortController();
  activeRequest = request;
  results.replaceChildren();
  if (!hasSearchTerm(query)) {
    document.body.classList.add('has-searched');
    // Clear stale metadata and category state before any network request.
    submittedQuery = '';
    metadataRequest?.abort();
    metadataRequest = undefined;
    const panel = document.querySelector('#series-info');
    panel.replaceChildren();
    panel.hidden = true;
    panel.setAttribute('aria-busy', 'false');
    setStatus('請輸入劇名、角色或演員名。', 'notice');
    resetSiteRanking('');
    results.setAttribute('aria-busy', 'false');
    status.focus();
    return;
  }
  if (query !== submittedQuery) selectedPersonId = undefined;
  submittedQuery = query;
  if (query !== siteQuery) resetSiteRanking(query);
  document.body.classList.add('has-searched');
  if (refreshMetadata) loadSeries(query);
  results.setAttribute('aria-busy', 'true');
  setStatus(`正在搜尋「${query}」…`, 'loading');
  const params = new URLSearchParams({ q: query, limit: '10' });
  if (category) params.set('category', category);
  if (selectedPersonId) params.set('personId', String(selectedPersonId));
  try {
    const response = await fetch('/api/search?' + params, { signal: request.signal });
    if (!response.ok) throw new Error('HTTP ' + response.status);
    const data = await response.json();
    if (activeRequest !== request) return;
    renderResults(data);
  } catch (error) {
    if (activeRequest === request && error.name !== 'AbortError') {
      setStatus(error.message.startsWith('HTTP ')
        ? `搜尋失敗：搜尋服務回應錯誤（${error.message}），請稍後重試。`
        : '搜尋失敗：無法連線到搜尋服務，請確認服務已啟動後重試。', 'error');
      const retry = element('button', '重試', 'retry-button');
      retry.type = 'button';
      retry.addEventListener('click', () => search(query, false));
      results.replaceChildren(retry);
    }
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
  siteButton.removeAttribute('aria-disabled');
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
  if (!query || siteButton.getAttribute('aria-disabled') === 'true') return;
  siteRequest?.abort();
  const request = new AbortController();
  siteRequest = request;
  // aria-disabled instead of disabled: a disabled button would drop keyboard focus to <body>.
  siteButton.setAttribute('aria-disabled', 'true');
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
    if (siteRequest === request) { siteButton.removeAttribute('aria-disabled'); siteList.setAttribute('aria-busy', 'false'); }
  }
}
siteButton.addEventListener('click', loadSiteRanking);
form.noValidate = true; // Show the same accessible prompt for blank and symbol-only input.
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
    collectionExamples = data.examples || [];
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
