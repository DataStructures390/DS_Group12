# 熱門影集別名查核紀錄

負責：B。程式讀取的資料在 `src/main/resources/data/aliases/popular-aliases.json`，兩邊內容應一致。

## 進度

- 目標 30 部、至少 5 個製作國家；目前完成 **5 部**（美 3、韓 1、英 1），尚缺 25 部與至少 2 個國家。
- 另有 Dark（德國）的別名，但 B 的本機清單搜尋不到，不計入。
- 每台電腦匯入的熱門清單可能不同，30 部的 TMDB ID 仍需整合者 A 確認。

## 查核方式

- 2026-12-01 新增的 3 部：由 AI 工具（Claude Code）透過 Wikipedia／Wikidata 官方 API 查出名稱與網址，再由 B 核對。
- 不使用機器翻譯。查不到的語言寫「待確認」，不放進 JSON。
- 台灣與香港譯名都用 `zh-Hant`，不同譯名各記一筆。
- 同名風險：尚未逐部全面查核同名或翻拍影集，以下標「待確認」。

## Breaking Bad（TMDB 1396，美國）

沿用 `curated-series.json` 於 2026-11-04 的查核；B 的熱門 500 部清單內有此 ID。

同名風險：待確認

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Breaking Bad | <https://en.wikipedia.org/wiki/Breaking_Bad> | 2026-11-04 |
| zh-Hant | 絕命毒師 | <https://zh.wikipedia.org/zh-tw/绝命毒师> | 2026-11-04 |
| zh-Hans | 绝命毒师 | <https://zh.wikipedia.org/zh-cn/绝命毒师> | 2026-11-04 |
| ja | ブレイキング・バッド | <https://ja.wikipedia.org/wiki/ブレイキング・バッド> | 2026-11-04 |
| ko | 브레이킹 배드 | <https://ko.wikipedia.org/wiki/브레이킹_배드> | 2026-11-04 |

## Stranger Things（TMDB 66732，美國）

沿用 `curated-series.json` 於 2026-11-04 的查核；B 的熱門 500 部清單內有此 ID。

同名風險：待確認

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Stranger Things | <https://en.wikipedia.org/wiki/Stranger_Things> | 2026-11-04 |
| zh-Hant | 怪奇物語 | <https://zh.wikipedia.org/zh-tw/怪奇物语> | 2026-11-04 |
| zh-Hans | 怪奇物语 | <https://zh.wikipedia.org/zh-cn/怪奇物语> | 2026-11-04 |
| ja | ストレンジャー・シングス 未知の世界 | <https://ja.wikipedia.org/wiki/ストレンジャー・シングス_未知の世界> | 2026-11-04 |
| ko | 기묘한 이야기 | <https://ko.wikipedia.org/wiki/기묘한_이야기_(미국의_드라마)> | 2026-11-04 |

## Dark（TMDB 70523，德國）

沿用 `curated-series.json` 於 2026-11-04 的查核；**B 於 2026-12-01 匯入的清單中搜尋不到**，別名保留但不計入 30 部。

同名風險：待確認

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Dark | <https://en.wikipedia.org/wiki/Dark_(TV_series)> | 2026-11-04 |
| zh-Hant | 闇 | <https://zh.wikipedia.org/zh-tw/闇> | 2026-11-04 |
| zh-Hans | 暗黑 | <https://zh.wikipedia.org/zh-cn/闇> | 2026-11-04 |
| ja | ダーク | <https://ja.wikipedia.org/wiki/ダーク_(テレビドラマ)> | 2026-11-04 |
| ko | 다크 | <https://ko.wikipedia.org/wiki/다크_(드라마)> | 2026-11-04 |

## Squid Game（TMDB 93405，韓國）

TMDB ID 與 Wikidata Q106582931 的 P4983 相符。中文條目名為「魷魚遊戲系列」，別名採內文的劇名《魷魚遊戲》。簡中為該條目的大陸簡體版本，條目未另列大陸譯名；B 於 2026-12-01 核對。

同名風險：待確認

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Squid Game | <https://en.wikipedia.org/wiki/Squid_Game> | 2026-12-01 |
| zh-Hant | 魷魚遊戲 | <https://zh.wikipedia.org/zh-tw/魷魚遊戲系列> | 2026-12-01 |
| zh-Hans | 鱿鱼游戏 | <https://zh.wikipedia.org/zh-cn/魷魚遊戲系列> | 2026-12-01 |
| ja | イカゲーム | <https://ja.wikipedia.org/wiki/イカゲーム> | 2026-12-01 |
| ko | 오징어 게임 | <https://ko.wikipedia.org/wiki/오징어_게임> | 2026-12-01 |

## Game of Thrones（TMDB 1399，美國）

TMDB ID 與 Wikidata Q23572 的 P4983 相符。條目內文列出台灣、香港、大陸三地譯名；港譯另記一筆 `zh-Hant`。中、韓文條目標題帶有區分用括號，別名不含括號。

同名風險：待確認

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Game of Thrones | <https://en.wikipedia.org/wiki/Game_of_Thrones> | 2026-12-01 |
| zh-Hant | 冰與火之歌：權力遊戲 | <https://zh.wikipedia.org/zh-tw/权力的游戏_(电视剧)> | 2026-12-01 |
| zh-Hant | 權力遊戲 | <https://zh.wikipedia.org/zh-hk/权力的游戏_(电视剧)> | 2026-12-01 |
| zh-Hans | 权力的游戏 | <https://zh.wikipedia.org/zh-cn/权力的游戏_(电视剧)> | 2026-12-01 |
| ja | ゲーム・オブ・スローンズ | <https://ja.wikipedia.org/wiki/ゲーム・オブ・スローンズ> | 2026-12-01 |
| ko | 왕좌의 게임 | <https://ko.wikipedia.org/wiki/왕좌의_게임_(드라마)> | 2026-12-01 |

## Peaky Blinders（TMDB 60574，英國）

TMDB ID 與 Wikidata Q14944179 的 P4983 相符。繁中為該條目的臺灣正體版本，條目未另列台灣譯名；B 於 2026-12-01 核對。

同名風險：待確認

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Peaky Blinders | <https://en.wikipedia.org/wiki/Peaky_Blinders_(TV_series)> | 2026-12-01 |
| zh-Hant | 浴血黑幫 | <https://zh.wikipedia.org/zh-tw/浴血黑帮> | 2026-12-01 |
| zh-Hans | 浴血黑帮 | <https://zh.wikipedia.org/zh-cn/浴血黑帮> | 2026-12-01 |
| ja | ピーキー・ブラインダーズ | <https://ja.wikipedia.org/wiki/ピーキー・ブラインダーズ> | 2026-12-01 |
| ko | 피키 블라인더스 | <https://ko.wikipedia.org/wiki/피키_블라인더스> | 2026-12-01 |
