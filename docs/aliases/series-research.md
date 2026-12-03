# 熱門影集別名查核紀錄

負責：B。程式讀取的資料在 `src/main/resources/data/aliases/popular-aliases.json`，兩邊內容應一致。

## 進度

- 目標 30 部、至少 5 個製作國家；目前收錄 **15 部**、7 個國家／地區（美 6、英 4、韓 1、日 1、法 1、德 1、港 1），尚缺 15 部。
- 部分語言「待確認」：Tatort（繁中、簡中、日）、The Office（日）、A Kindred Spirit（日、韓）。
- 另有 Dark（德國）的別名，但 B 的本機清單搜尋不到，不計入。
- 另有 Pili 霹靂布袋戲（台灣）的別名，因為是布偶戲、不是真人演出，不計入。B 的本機清單沒有其他以台灣為第一製作國家的作品。
- 每台電腦匯入的熱門清單可能不同，30 部的 TMDB ID 仍需整合者 A 確認。

## 查核方式

- 2026-12-01 新增的 13 部與 Pili：由 AI 工具（Claude Code）透過 Wikipedia／Wikidata 官方 API 查出名稱與網址，再由 B 核對。
- 不使用機器翻譯。查不到的語言寫「待確認」，不放進 JSON。
- 台灣與香港譯名都用 `zh-Hant`，不同譯名各記一筆。
- 同名風險：2026-12-01 以 Wikidata 查詢英文名完全相同且有 TMDB ID 的影集；其他語言撞名尚未查核，Dark 未納入這次查詢。

## Breaking Bad（TMDB 1396，美國）

沿用 `curated-series.json` 於 2026-11-04 的查核；B 的熱門 500 部清單內有此 ID。

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Breaking Bad | <https://en.wikipedia.org/wiki/Breaking_Bad> | 2026-11-04 |
| zh-Hant | 絕命毒師 | <https://zh.wikipedia.org/zh-tw/绝命毒师> | 2026-11-04 |
| zh-Hans | 绝命毒师 | <https://zh.wikipedia.org/zh-cn/绝命毒师> | 2026-11-04 |
| ja | ブレイキング・バッド | <https://ja.wikipedia.org/wiki/ブレイキング・バッド> | 2026-11-04 |
| ko | 브레이킹 배드 | <https://ko.wikipedia.org/wiki/브레이킹_배드> | 2026-11-04 |

## Stranger Things（TMDB 66732，美國）

沿用 `curated-series.json` 於 2026-11-04 的查核；B 的熱門 500 部清單內有此 ID。

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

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

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Squid Game | <https://en.wikipedia.org/wiki/Squid_Game> | 2026-12-01 |
| zh-Hant | 魷魚遊戲 | <https://zh.wikipedia.org/zh-tw/魷魚遊戲系列> | 2026-12-01 |
| zh-Hans | 鱿鱼游戏 | <https://zh.wikipedia.org/zh-cn/魷魚遊戲系列> | 2026-12-01 |
| ja | イカゲーム | <https://ja.wikipedia.org/wiki/イカゲーム> | 2026-12-01 |
| ko | 오징어 게임 | <https://ko.wikipedia.org/wiki/오징어_게임> | 2026-12-01 |

## Game of Thrones（TMDB 1399，美國）

TMDB ID 與 Wikidata Q23572 的 P4983 相符。條目內文列出台灣、香港、大陸三地譯名；港譯另記一筆 `zh-Hant`。中、韓文條目標題帶有區分用括號，別名不含括號。

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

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

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Peaky Blinders | <https://en.wikipedia.org/wiki/Peaky_Blinders_(TV_series)> | 2026-12-01 |
| zh-Hant | 浴血黑幫 | <https://zh.wikipedia.org/zh-tw/浴血黑帮> | 2026-12-01 |
| zh-Hans | 浴血黑帮 | <https://zh.wikipedia.org/zh-cn/浴血黑帮> | 2026-12-01 |
| ja | ピーキー・ブラインダーズ | <https://ja.wikipedia.org/wiki/ピーキー・ブラインダーズ> | 2026-12-01 |
| ko | 피키 블라인더스 | <https://ko.wikipedia.org/wiki/피키_블라인더스> | 2026-12-01 |

## Oshin（TMDB 6231，日本）

TMDB ID 與 Wikidata Q714621 的 P4983 相符。港譯另記一筆 `zh-Hant`。韓文條目開頭以小說介紹此作品；B 於 2026-12-01 核對。

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Oshin | <https://en.wikipedia.org/wiki/Oshin> | 2026-12-01 |
| zh-Hant | 阿信 | <https://zh.wikipedia.org/zh-tw/阿信_(電視劇)> | 2026-12-01 |
| zh-Hant | 阿信的故事 | <https://zh.wikipedia.org/zh-hk/阿信_(電視劇)> | 2026-12-01 |
| zh-Hans | 阿信 | <https://zh.wikipedia.org/zh-cn/阿信_(電視劇)> | 2026-12-01 |
| ja | おしん | <https://ja.wikipedia.org/wiki/おしん> | 2026-12-01 |
| ko | 오싱 | <https://ko.wikipedia.org/wiki/오싱> | 2026-12-01 |

## Lupin（TMDB 96677，法國）

TMDB ID 與 Wikidata Q104082429 的 P4983 相符。條目內文列出台灣、香港、大陸譯名；港譯另記一筆 `zh-Hant`。

**同名風險**：2007 年菲律賓劇 Lupin（TMDB 224763），不在 B 的本機清單

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Lupin | <https://en.wikipedia.org/wiki/Lupin_(French_TV_series)> | 2026-12-01 |
| zh-Hant | 亞森·羅蘋 | <https://zh.wikipedia.org/zh-tw/亚森·罗宾_(电视剧)> | 2026-12-01 |
| zh-Hant | 怪盜羅蘋 | <https://zh.wikipedia.org/zh-hk/亚森·罗宾_(电视剧)> | 2026-12-01 |
| zh-Hans | 亚森·罗宾 | <https://zh.wikipedia.org/zh-cn/亚森·罗宾_(电视剧)> | 2026-12-01 |
| ja | Lupin/ルパン | <https://ja.wikipedia.org/wiki/Lupin/ルパン> | 2026-12-01 |
| ko | 뤼팽 | <https://ko.wikipedia.org/wiki/뤼팽_(드라마)> | 2026-12-01 |

## Tatort（TMDB 3034，德國）

TMDB ID 與 Wikidata Q689438 的 P4983 相符。德、奧、瑞士合作。英文條目沒有連到中、日文條目。

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Tatort | <https://en.wikipedia.org/wiki/Tatort> | 2026-12-01 |
| ko | 타트오르트 | <https://ko.wikipedia.org/wiki/타트오르트> | 2026-12-01 |
| zh-Hant | 待確認 |  |  |
| zh-Hans | 待確認 |  |  |
| ja | 待確認 |  |  |

## The Crown（TMDB 65494，英國）

TMDB ID 與 Wikidata Q20707362 的 P4983 相符。條目內文未列各地中文譯名；B 於 2026-12-01 核對。港譯另記一筆 `zh-Hant`。

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | The Crown | <https://en.wikipedia.org/wiki/The_Crown_(TV_series)> | 2026-12-01 |
| zh-Hant | 王冠 | <https://zh.wikipedia.org/zh-tw/王冠_(电视剧)> | 2026-12-01 |
| zh-Hant | 皇冠 | <https://zh.wikipedia.org/zh-hk/王冠_(电视剧)> | 2026-12-01 |
| zh-Hans | 王冠 | <https://zh.wikipedia.org/zh-cn/王冠_(电视剧)> | 2026-12-01 |
| ja | ザ・クラウン | <https://ja.wikipedia.org/wiki/ザ・クラウン_(ネットフリックス)> | 2026-12-01 |
| ko | 더 크라운 | <https://ko.wikipedia.org/wiki/더_크라운> | 2026-12-01 |

## The Office（TMDB 2316，美國）

美版。TMDB ID 與 Wikidata Q23831 的 P4983 相符。英文條目沒有連到日文條目。

**同名風險**：英版（TMDB 2996）、澳洲版（256480）、印度版（90762）、1995 年美劇（24876），都不在 B 的本機清單

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | The Office | <https://en.wikipedia.org/wiki/The_Office_(American_TV_series)> | 2026-12-01 |
| zh-Hant | 我們的辦公室 | <https://zh.wikipedia.org/zh-tw/我們的辦公室> | 2026-12-01 |
| zh-Hans | 办公室 | <https://zh.wikipedia.org/zh-cn/我們的辦公室> | 2026-12-01 |
| ko | 오피스 | <https://ko.wikipedia.org/wiki/오피스_(미국의_시트콤)> | 2026-12-01 |
| ja | 待確認 |  |  |

## Black Mirror（TMDB 42009，英國）

TMDB ID 與 Wikidata Q558112 的 P4983 相符。條目開頭未列各地中文譯名；B 於 2026-12-01 核對。

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Black Mirror | <https://en.wikipedia.org/wiki/Black_Mirror> | 2026-12-01 |
| zh-Hant | 黑鏡 | <https://zh.wikipedia.org/zh-tw/黑鏡> | 2026-12-01 |
| zh-Hans | 黑镜 | <https://zh.wikipedia.org/zh-cn/黑鏡> | 2026-12-01 |
| ja | ブラック・ミラー | <https://ja.wikipedia.org/wiki/ブラック・ミラー> | 2026-12-01 |
| ko | 블랙 미러 | <https://ko.wikipedia.org/wiki/블랙_미러> | 2026-12-01 |

## Downton Abbey（TMDB 33907，英國）

TMDB ID 與 Wikidata Q83071 的 P4983 相符。條目開頭未列各地中文譯名；B 於 2026-12-01 核對。

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Downton Abbey | <https://en.wikipedia.org/wiki/Downton_Abbey> | 2026-12-01 |
| zh-Hant | 唐頓莊園 | <https://zh.wikipedia.org/zh-tw/唐顿庄园> | 2026-12-01 |
| zh-Hans | 唐顿庄园 | <https://zh.wikipedia.org/zh-cn/唐顿庄园> | 2026-12-01 |
| ja | ダウントン・アビー | <https://ja.wikipedia.org/wiki/ダウントン・アビー> | 2026-12-01 |
| ko | 다운튼 애비 | <https://ko.wikipedia.org/wiki/다운튼_애비_(드라마)> | 2026-12-01 |

## A Kindred Spirit（TMDB 15844，香港）

TMDB ID 與 Wikidata Q836327 的 P4983 相符。日文條目標題為「真情」，但寫明日本未公開，沒有正式日文譯名，所以不收；沒有韓文條目。

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | A Kindred Spirit | <https://en.wikipedia.org/wiki/A_Kindred_Spirit> | 2026-12-01 |
| zh-Hant | 真情 | <https://zh.wikipedia.org/zh-hk/真情> | 2026-12-01 |
| zh-Hans | 真情 | <https://zh.wikipedia.org/zh-cn/真情> | 2026-12-01 |
| ja | 待確認 |  |  |
| ko | 待確認 |  |  |

## Wednesday（TMDB 119051，美國）

TMDB ID 與 Wikidata Q105553568 的 P4983 相符。條目開頭未列各地中文譯名；B 於 2026-12-01 核對。

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Wednesday | <https://en.wikipedia.org/wiki/Wednesday_(TV_series)> | 2026-12-01 |
| zh-Hant | 星期三 | <https://zh.wikipedia.org/zh-tw/星期三_(电视剧)> | 2026-12-01 |
| zh-Hans | 星期三 | <https://zh.wikipedia.org/zh-cn/星期三_(电视剧)> | 2026-12-01 |
| ja | ウェンズデー | <https://ja.wikipedia.org/wiki/ウェンズデー_(テレビドラマ)> | 2026-12-01 |
| ko | 웬즈데이 | <https://ko.wikipedia.org/wiki/웬즈데이_(드라마)> | 2026-12-01 |

## Better Call Saul（TMDB 60059，美國）

TMDB ID 與 Wikidata Q14925221 的 P4983 相符。Breaking Bad 的衍生前傳，兩部的別名分開記錄。

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Better Call Saul | <https://en.wikipedia.org/wiki/Better_Call_Saul> | 2026-12-01 |
| zh-Hant | 絕命律師 | <https://zh.wikipedia.org/zh-tw/絕命律師> | 2026-12-01 |
| zh-Hans | 风骚律师 | <https://zh.wikipedia.org/zh-cn/絕命律師> | 2026-12-01 |
| ja | ベター・コール・ソウル | <https://ja.wikipedia.org/wiki/ベター・コール・ソウル> | 2026-12-01 |
| ko | 베터 콜 사울 | <https://ko.wikipedia.org/wiki/베터_콜_사울> | 2026-12-01 |

## Pili（TMDB 19530，台灣，不計入 30 部）

TMDB ID 與 Wikidata Q7193986 的 P4983 相符。霹靂布袋戲是布偶戲，不符合「真人」範圍，只保留別名供搜尋；中文條目介紹整個系列。匯入時的範圍檢查沒有排除它。

同名風險：Wikidata 上英文名完全相同且有 TMDB ID 的其他影集，2026-12-01 未查到；其他語言未查

| 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- |
| en | Pili | <https://en.wikipedia.org/wiki/Pili_(TV_series)> | 2026-12-01 |
| zh-Hant | 霹靂布袋戲 | <https://zh.wikipedia.org/zh-tw/霹靂布袋戲> | 2026-12-01 |
| zh-Hans | 霹雳布袋戏 | <https://zh.wikipedia.org/zh-cn/霹靂布袋戲> | 2026-12-01 |
| ja | 霹靂布袋戯 | <https://ja.wikipedia.org/wiki/霹靂布袋戯> | 2026-12-01 |
| ko | 待確認 |  |  |

## 同名影集（只用來判斷同名，不計入 30 部）

只收英文名，讓程式知道「The Office」「Lupin」對應多部影集，不會代為挑選。由 AI 工具從 Wikidata 查出，B 於 2026-12-01 核對。

| TMDB ID | 說明 | 語言 | 名稱 | 來源 | 查核日期 |
| --- | --- | --- | --- | --- | --- |
| 2996 | 英國版，2001 | en | The Office | <https://www.wikidata.org/wiki/Q23829> | 2026-12-01 |
| 24876 | 1995 年美劇 | en | The Office | <https://www.wikidata.org/wiki/Q20709864> | 2026-12-01 |
| 256480 | 澳洲版，2024 | en | The Office | <https://www.wikidata.org/wiki/Q130441989> | 2026-12-01 |
| 90762 | 印度版 | en | The Office | <https://www.wikidata.org/wiki/Q65043588> | 2026-12-01 |
| 224763 | 菲律賓，2007 | en | Lupin | <https://www.wikidata.org/wiki/Q6704723> | 2026-12-01 |

## 補台灣譯名（第一批，2026-12-01）

從涵蓋率檢查取本機熱門清單中缺 zh-TW 的前 20 部（不含譯名匯入未完成的），A 同意把這 20 部的劇名與 TMDB ID 給 AI 工具查來源。由 AI 工具（Claude Code）用 Wikidata P4983 對應影集，再查中文維基的台灣用字標題，B 核對。只收明確標示台灣用字（zh-tw）的名稱；這批只補繁中，其他語言不補。JSON 標 `"purpose": "GAP_FILL"`，不算進一致率。

| TMDB ID | 影集 | 國家 | 台灣譯名 | 來源 | 查核日期 | 備註 |
| --- | --- | --- | --- | --- | --- | --- |
| 2025 | Beverly Hills, 90210 | 美國 | 飛越比佛利 | <https://zh.wikipedia.org/zh-tw/飛越比佛利>、<https://www.wikidata.org/wiki/Q117590> | 2026-12-01 | 香港譯名高校貴族（Wikidata zh-hk），沒有寫入 JSON。同名風險：Wikidata 上 2008 年的 90210（TMDB 5917）叫新飛越比佛利、2019 年的 BH90210（TMDB 89235）叫飛越比佛利2019，名稱不同。中文條目標示缺少來源 |
| 4588 | ER | 美國 | 急診室的春天 | <https://zh.wikipedia.org/zh-tw/仁心仁術>、<https://www.wikidata.org/wiki/Q207375> | 2026-12-01 | 香港譯名仁心仁術，沒有寫入 JSON。同名風險：中文條目註明韓劇綜合醫院2也譯為急診室的春天，Wikidata 查不到它的 TMDB ID，待確認 |
| 4616 | Xena: Warrior Princess | 美國／紐西蘭 | 西娜公主 | <https://zh.wikipedia.org/zh-tw/齊娜武士公主>、<https://www.wikidata.org/wiki/Q38497> | 2026-12-01 | 條目另列 zh-hant 齊娜武士公主，地區不明，沒有寫入 JSON。同名風險：Wikidata 上未查到 |
| 2560 | UFO | 英國 | 星際戰爭 | <https://zh.wikipedia.org/zh-tw/不明飞行物_(电视剧)>、<https://www.wikidata.org/wiki/Q940655> | 2026-12-01 | 香港譯名天外來客，沒有寫入 JSON；Wikidata 上 The Man Who Fell to Earth（TMDB 118663）的中文名也是天外來客。星際戰爭的同名影集，Wikidata 上未查到 |

補充來源（由 AI 工具以網頁搜尋找到；前三個譯名的主要來源由 B 於 2026-12-02 點開核對）：

| 台灣譯名 | 來源 | 說明 |
| --- | --- | --- |
| 星際戰爭 | <https://zh.wikipedia.org/zh-hant/不明飞行物_(电视剧)> | B 已核對。標示台灣譯名；台視 1972-06-24 至 1972-12-15 播映（日期取自搜尋摘要） |
| 飛越比佛利 | <https://www.mirrormedia.mg/story/20240714ent005>、<https://blog.udn.com/dicksu0532/2190543> | B 已核對鏡週刊：使用此譯名，指 1990 年的影集。部落格提到華視播出（個人回憶，未核對）。TMDB 的 zh-TW 沒有名稱，同一名稱出現在 zh-HK |
| 急診室的春天 | <https://today.line.me/tw/v3/article/5y79xP7> | B 已核對：使用此譯名，指美國影集 ER |
| 西娜公主 | 沒有找到維基與 Wikidata 以外的來源 | JustWatch 台灣寫「战士公主西娜」（<https://www.justwatch.com/tw/節目/xena-warrior-princess>）；證據較弱 |

以下 16 部待確認，沒有寫入 JSON：

- 有中文名，但沒有台灣用字的證據（可能是直譯或自動轉換）：Holby City（1028）、Gute Zeiten, schlechte Zeiten（13945）、Sturm der Liebe（45789）、Plus belle la vie（8590）、Family Affairs（3091）、El cor de la ciutat（14743）、Young Hearts（14424）。
- Wikidata 的中文標籤疑似錯誤（是人名）：Dark Shadows（2883）。
- Wikidata 沒有中文名：The Queen of Flow（80240）、Goede Tijden, Slechte Tijden（11890）、Binnelanders（206559）、C.I.D.（15226）、Boundless Love（231100）、Chronicles of the Sun（81329）、7de Laan（17887）、Sítio do Picapau Amarelo（42680）。

## 補台灣譯名（第二批：日劇，2026-12-03）

2026-12-03 補抓韓日台陸後，日劇是台灣名稱最弱的一段（補抓的 83 部只有 29 部有）。從涵蓋率檢查取本機清單中製作國家含日本、缺 zh-TW 的全部 57 部，A 同意把劇名與 TMDB ID 給 AI 工具查來源。由 AI 工具（Claude Code）用 Wikidata P4983 對應影集，再讀中文維基條目原始碼；只收資訊框「台灣名稱」欄位，或內文明確寫「在台灣以《…》播出」的名稱。條目標題本身不算台灣譯名。只補繁中，JSON 標 `"purpose": "GAP_FILL"`。**B 尚未逐筆點開核對。**

同名風險：以本機資料庫比對（TMDB 翻譯、其他名稱、人工別名、顯示名稱、原名），16 個名稱都沒有對到其他影集；夏空、歡呼、如虎添翼、阿政和同一部的 zh-HK／zh-CN 名稱相同。

| TMDB ID | 影集 | 台灣名稱 | 來源 | 依據 | 查核日期 |
| --- | --- | --- | --- | --- | --- |
| 13285 | 3年B組金八先生 | 我是放牛班 | <https://zh.wikipedia.org/zh-tw/3年B組金八先生> | 內文：台灣曾以《我是放牛班》譯名於華視以國語配音播出 | 2026-12-03 |
| 41507 | カーネーション | 糸子的洋裝店 | <https://zh.wikipedia.org/zh-tw/康乃馨_(電視劇)> | 資訊框（緯來日本台、東森戲劇台、緯來綜合台）；Wikidata zh-tw 標籤相同 | 2026-12-03 |
| 92993 | なつぞら | 夏空 | <https://zh.wikipedia.org/zh-tw/夏空> | 資訊框（NHK世界台、緯來日本台、大愛電視） | 2026-12-03 |
| 109360 | エール | 歡呼、加油！夫妻協奏曲 | <https://zh.wikipedia.org/zh-tw/歡呼> | 資訊框：歡呼（NHK世界台）、加油！夫妻協奏曲（緯來日本台） | 2026-12-03 |
| 244462 | 虎に翼 | 如虎添翼、女法官大人 | <https://zh.wikipedia.org/zh-tw/如虎添翼> | 資訊框：如虎添翼（NHK世界台）、女法官大人（緯來日本台） | 2026-12-03 |
| 275648 | ナンバーワン戦隊ゴジュウジャー | 第一戰隊五獸者 | <https://zh.wikipedia.org/zh-tw/No.1戰隊五獸者> | 資訊框 | 2026-12-03 |
| 46067 | てっぱん | 幸福鐵板燒 | <https://zh.wikipedia.org/zh-tw/幸福鐵板燒> | 資訊框 | 2026-12-03 |
| 107261 | 澪つくし | 醬油的女兒阿香 | <https://zh.wikipedia.org/zh-tw/醬油的女兒阿香> | 資訊框與內文：緯來日本台、客家電視台；Wikidata zh-tw 標籤相同 | 2026-12-03 |
| 65321 | マッサン | 阿政、阿政與愛莉 | <https://zh.wikipedia.org/zh-tw/阿政> | 資訊框：阿政（NHK世界台）、阿政與愛莉（緯來日本台） | 2026-12-03 |
| 74267 | 半分、青い。 | 半邊藍天 | <https://zh.wikipedia.org/zh-tw/半邊藍天> | 資訊框（NHK世界台、緯來日本台） | 2026-12-03 |
| 41541 | おひさま | 陽子 | <https://zh.wikipedia.org/zh-tw/太陽公公> | 內文：緯來日本台以《陽子》的劇名在台灣播出；資訊框的台灣名稱欄位空白 | 2026-12-03 |

- 澪つくし的中視首播名稱，資訊框寫「馨香」、內文寫「阿香」，兩處不一致，都沒有寫入 JSON。
- 只有 Wikidata 標籤、沒有條目依據的名稱不收；Wikidata 的 zh-tw 標籤只有上表兩部有，也都和條目一致。

以下 46 部沒有寫入 JSON：

- **不是真人劇情影集**（摔角、綜藝），建議 A 檢查範圍規則，不補譯名：New Japan Pro Wrestling（67192）、株式会社スターダム（121651）、SMAP×SMAP（5822）、水曜日のダウンタウン（108112）、ポケモンの家あつまる？（80652）。
- **戰隊系列，條目寫在台灣播出，但沒有寫台灣用的劇名**（條目標題可能就是台灣名稱，沒有證據不收）：特捜戦隊デカレンジャー（5744）、爆竜戦隊アバレンジャー（5281）、侍戦隊シンケンジャー（16347）、魔法戦隊マジレンジャー（4816）、海賊戦隊ゴーカイジャー（95707）、獣電戦隊キョウリュウジャー（95503）、特命戦隊ゴーバスターズ（42361）、獣拳戦隊ゲキレンジャー（3238）、騎士竜戦隊リュウソウジャー（120409）、魔進戦隊キラメイジャー（106803）、機界戦隊ゼンカイジャー（120398）、烈車戦隊トッキュウジャー（68696）、動物戦隊ジュウオウジャー（68695）。
- **條目寫明沒有在台灣播出**：天装戦隊ゴセイジャー（31606）、手裏剣戦隊ニンニンジャー（74432）、宇宙戦隊キュウレンジャー（103386）。
- **有中文條目，但沒有台灣名稱或台灣播出資料**：忍者戦隊カクレンジャー（1394）、秘密戦隊ゴレンジャー（3287）、超力戦隊オーレンジャー（5224）、渡る世間は鬼ばかり（41406）、Gメン'75（20746，內文說曾在台灣播出，未寫劇名）、警視庁捜査一課9係（55931）、必殺仕事人（112651）、春よ、来い（207141）、キイハンター（20750）。
- **Wikidata 有中文標籤、沒有中文條目**（標籤可能是直譯）：北の家族（209256）、あしたこそ（209382）、おはなはん（209417）、信子とおばあちゃん（209353）、鳩子の海（209119）、雲霧仁左衛門（84690）、ウェルかめ（207016）。
- **Wikidata 沒有中文名稱**：君の名は（207228）、ゲゲゲの女房（46222）、藍より青く（209266）、旅路（209385）、繭子ひとり（209283）、あかつき（209474）、たまゆら（209429）、鬼平犯科帳（16535，Wikidata 有兩個項目對到同一個 TMDB ID）。
- **Wikidata 查不到這個 TMDB ID**：世にも奇妙な物語特別編（225920）。

中文維基查詢途中遇到一次 429（請求太多），之後改成每 6 秒一個請求，把被拒的條目重新查一次，沒有用其他方式繞過。
