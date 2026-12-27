# Saltboard — 你的 Garmin 資料，賞心悅目，盡在 Android

[Bahasa Indonesia](README.id.md) · [Deutsch](README.de.md) · [English](../../README.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Português (Portugal)](README.pt-PT.md) · [Русский](README.ru.md) · [العربية](README.ar.md) · [සිංහල](README.si.md) · [தமிழ்](README.ta.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [简体中文](README.zh-Hans.md) · **繁體中文**

Saltboard 是一款免費的開放原始碼 Android App，以更沉靜、更親切的方式顯示**你自己的** Garmin Connect 資料。它是一個出於興趣的專案，非官方，與 Garmin 無關聯。

> **早期開發階段。** 只要版本號碼以 0 開頭（0.x），Saltboard 在不同版本之間就可能有很大的變化：功能、畫面和設定可能會移動、改變或消失。等到使用者的意見顯示 App 已經成熟，才會推出 1.0.0。帶有 `-beta` 字尾的版本（例如 `0.2.0-beta.1`）是該版本號碼的預覽版。

## 為什麼選擇 Saltboard

- **資料一目了然**：「**今天**」顯示你的一天（步數、睡眠、心率、HRV、Body Battery、壓力），「**趨勢**」顯示一週或一個月，「**活動**」顯示你的各項運動，附有地圖、圖表和分圈，「**我**」顯示你幾個月、幾年來的狀況，例如最大攝氧量和靜止心率與你平時數值的比較。
- **隱私優先**：沒有帳號，沒有 Saltboard 伺服器，沒有分析，沒有廣告。你的資料只儲存在你的手機上。
- **你自己的金鑰**：Saltboard 使用只有你才有的金鑰，直接從 Garmin 官方的 [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api) 讀取你的資料。
- **Garmin Connect 的配套 App**：只讀取資料，絕不會在你的 Garmin 帳號中寫入任何內容。
- **十八種語言**：日文、中文（簡體和繁體）、西班牙文、印尼文、坦米爾文、法文、波蘭文、阿拉伯文、俄文、英文、韓文、荷蘭文、義大利文、葡萄牙文（巴西和葡萄牙）、僧伽羅文和德文。

## 螢幕截圖

圖中的資料是虛構的，不屬於任何真實的人。截圖顯示的是 App 的英文版。

<table>
<tr>
<td align="center" valign="top" width="33%"><b>今天</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="今天：步數與目標、當天的活動、Body Battery、熱血時間、卡路里和睡眠" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>趨勢</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="趨勢（一個月）：平均每日步數，以及標出達標日期的月曆" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>活動</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="活動：包含跑步、騎車、游泳和其他運動的清單，每種運動都有自己的顏色" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>一項活動</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="一項活動：一次尾流衝浪，顯示浪數、乘浪時間、距離和地圖上的軌跡" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>我</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="我：歷年的最大攝氧量、體能年齡和靜止心率" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>分享圖片</b><br>
<a href="../screenshots/share-image.webp"><img alt="分享圖片：一次跑步的路線、距離、時間和配速，下方是日落時分海灘上跑者的插畫" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## 下載

| 頻道 | 說明 | 下載 | 發行頁面 |
|---|---|---|---|
| **穩定版** | 最新發行的版本（1.0.0 之前為 0.x 測試版）。建議從這裡開始。 | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [最新版本](https://github.com/saltboard/saltboard/releases/latest) |
| **每夜版** | 有變更時每晚建置一次。可能會有問題。 | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [最新每夜版](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **Canary 版** | 每次變更後重新建置。最容易出問題。 | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [canary](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **系統需求**：搭載 64 位元 ARM 處理器、執行 Android 12 以上版本的手機。Saltboard 沒有在 Google Play 上架。
- **切換頻道**：三個頻道使用同一把金鑰簽署，因此可以互相切換；Android 只允許以較高的版本覆蓋較低的版本。「**設定 → 更新**」可以在你使用的頻道有新版本時通知你（預設為關閉）。
- **驗證下載的檔案**：版本資訊中列有 APK 的 SHA-256 值和簽署憑證的指紋。

## 開始使用

1. **安裝**：開啟下載的 APK，並允許從該來源安裝應用程式。Play Protect 可能會警告開發人員不明（_更多詳細資料 → 仍要安裝_）。
2. **建立你的個人 API 金鑰**：在網頁上登入 Garmin Connect，開啟 **Settings → Personal API Key**（<https://connect.garmin.com/app/settings/personalApiToken>）；Saltboard 中的「**建立金鑰**」按鈕會開啟同一個頁面。輕觸 **Create Key**，閱讀並接受 Garmin 的 Personal API 條款，然後複製金鑰。金鑰只會顯示一次。
3. **登入**：開啟 Saltboard，貼上金鑰，然後輕觸「**登入**」。金鑰會加密儲存在你的手機上。

### 金鑰使用規則

這些規則來自 Garmin 的 Personal API 條款和常見問題：

- **僅供本人使用**：每位使用者都需要自己的金鑰，以個人、非商業的方式存取自己的資料。Saltboard 絕不會內附金鑰。
- **絕不分享**：不要傳給朋友，不要寫進問題回報，也不要出現在截圖裡。
- **金鑰會到期**：有效期限由你在建立時選擇（30 天到一年）。到期後請建立新的金鑰，並使用「**設定 → 更換金鑰**」。萬一手機落入他人手中，較短的期限可以減少損失。
- **存取可能受限**：Garmin 可能會限制或暫停存取。因此 Saltboard 會把資料儲存在手機上，已經結束的日子絕不會重新載入。

## 搭配 Garmin Connect 使用，而不是取代它

你仍然需要 **Garmin Connect** 應用程式。它負責同步手錶，你也要在其中管理裝置、設定、目標、訓練、訓練指導和所有社群功能。Saltboard 只**讀取**你的資料，並以不同的方式顯示；每個活動都有「**在 Garmin Connect 中開啟**」按鈕。

**非官方應用程式。** Saltboard 是一個獨立專案，與 Garmin 無關聯，也未獲 Garmin 認可或贊助。Garmin、Garmin Connect、Body Battery 及其他 Garmin 標誌是 Garmin Ltd. 或其子公司的商標；Saltboard 使用這些名稱僅為說明你的資料來源，且不顯示 Garmin 標誌圖案。

## 隱私

你的金鑰和資料只儲存在你的手機上。沒有 Saltboard 伺服器，也沒有分析；你的資料絕不會被分享、出售或用於訓練 AI 模型。App 只會連線到 Garmin（你的資料）、OpenFreeMap（地圖）和 GitHub（每天最多查詢一次是否有必要更新；如果你開啟更新檢查，也會查詢是否有新版本）。如果你開啟 Garmin 個人檔案相片，相片會從 Garmin 指定的伺服器載入。詳情請參閱[隱私權政策](../../PRIVACY.md)（英文）。

## 借助 AI 開發

Saltboard 借助 AI 開發。所有文字也都由 AI 完成：英文由 AI 撰寫，其他語言（包括本頁）由 AI 從英文翻譯，未經母語人士審閱。AI 可能會出錯：程式碼、數字和用詞都有可能。

- **用詞有誤**：在 App 中回報（「**設定 → 語言 → 回報翻譯錯誤**」），或使用[翻譯錯誤](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml)表單。
- **其他看起來不對的地方**：使用[錯誤回報](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml)表單。切勿附上你的金鑰或健康資料。

## 並非醫療建議

Saltboard 顯示的是來自你的 Garmin 裝置的趨勢，並非醫療建議。它僅供日常健康參考，不是醫療器材，也不用於診斷、治療或預防任何疾病。如感到不適，請諮詢醫生。

---

其他所有內容請參閱[英文版 README](../../README.md)。
