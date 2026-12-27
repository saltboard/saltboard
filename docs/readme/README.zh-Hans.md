# Saltboard — 你的 Garmin 数据，赏心悦目，尽在 Android

[Bahasa Indonesia](README.id.md) · [Deutsch](README.de.md) · [English](../../README.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Português (Portugal)](README.pt-PT.md) · [Русский](README.ru.md) · [العربية](README.ar.md) · [සිංහල](README.si.md) · [தமிழ்](README.ta.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · **简体中文** · [繁體中文](README.zh-Hant.md)

Saltboard 是一款免费的开源 Android 应用，以更平静、更亲切的方式显示**你自己的** Garmin Connect 数据。它是一个业余爱好项目，非官方，与 Garmin 无关联。

> **早期开发阶段。** 只要版本号以 0 开头（0.x），Saltboard 在不同版本之间就可能有很大变化：功能、页面和设置可能会移动、改变或消失。当用户反馈表明应用已经成熟时，才会发布 1.0.0。带有 `-beta` 后缀的版本（例如 `0.2.0-beta.1`）是该版本号的预览版。

## 为什么选择 Saltboard

- **数据一目了然**：“**今天**”显示你的一天（步数、睡眠、心率、HRV、Body Battery、压力），“**趋势**”显示一周或一个月，“**活动**”显示你的各项运动，配有地图、图表和分圈，“**我**”显示你几个月、几年来的状况，例如最大摄氧量和静息心率与你平时数值的对比。
- **隐私优先**：没有账户，没有 Saltboard 服务器，没有分析，没有广告。你的数据只保存在你的手机上。
- **你自己的密钥**：Saltboard 使用只有你才有的密钥，直接从 Garmin 官方的 [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api) 读取你的数据。
- **Garmin Connect 的配套应用**：只读取数据，绝不会向你的 Garmin 账户写入任何内容。
- **十八种语言**：阿拉伯语、波兰语、德语、俄语、法语、韩语、荷兰语、葡萄牙语（巴西和葡萄牙）、日语、僧伽罗语、泰米尔语、西班牙语、意大利语、印度尼西亚语、英语和中文（简体和繁体）。

## 屏幕截图

图中的数据是虚构的，不属于任何真实的人。截图显示的是应用的英文版。

<table>
<tr>
<td align="center" valign="top" width="33%"><b>今天</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="今天：步数与目标、当天的活动、Body Battery、强度分钟数、卡路里和睡眠" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>趋势</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="趋势（一个月）：平均每日步数，以及标出达标日期的日历" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>活动</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="活动：包含跑步、骑行、游泳和其他运动的列表，每种运动都有自己的颜色" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>一项活动</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="一项活动：一次尾波冲浪，显示浪数、乘浪时间、距离和地图上的轨迹" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>我</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="我：历年的最大摄氧量、体能年龄和静息心率" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>分享图片</b><br>
<a href="../screenshots/share-image.webp"><img alt="分享图片：一次跑步的路线、距离、时长和配速，下方是日落时分海滩上跑者的插画" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## 下载

| 渠道 | 说明 | 下载 | 发布页面 |
|---|---|---|---|
| **稳定版** | 最新的正式发布版本（1.0.0 之前为 0.x 测试版）。建议从这里开始。 | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [最新版本](https://github.com/saltboard/saltboard/releases/latest) |
| **每夜版** | 有改动时每晚构建一次。可能存在问题。 | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [最新每夜版](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **Canary 版** | 每次改动后重新构建。最容易出问题。 | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [canary](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **系统要求**：搭载 64 位 ARM 处理器、运行 Android 12 或更高版本的手机。Saltboard 没有在 Google Play 上架。
- **切换渠道**：三个渠道使用同一个密钥签名，因此可以互相切换；Android 只允许用较高版本覆盖较低版本。“**设置 → 更新**”可以在你所用的渠道有新版本时提醒你（默认关闭）。
- **验证下载文件**：发布说明中列有 APK 的 SHA-256 值和签名证书的指纹。

## 开始使用

1. **安装**：打开下载的 APK，并允许从该来源安装应用。Play Protect 可能会提醒开发者未知（_更多详情 → 仍要安装_）。
2. **创建你的个人 API 密钥**：在网页上登录 Garmin Connect，打开 **Settings → Personal API Key**（<https://connect.garmin.com/app/settings/personalApiToken>）；Saltboard 中的“**创建密钥**”按钮会打开同一页面。点按 **Create Key**，阅读并接受 Garmin 的 Personal API 条款，然后复制密钥。密钥只显示一次。
3. **登录**：打开 Saltboard，粘贴密钥，然后点按“**登录**”。密钥会加密保存在你的手机上。

### 密钥使用规则

这些规则来自 Garmin 的 Personal API 条款和常见问题：

- **仅供本人使用**：每位用户都需要自己的密钥，用于以个人、非商业方式访问自己的数据。Saltboard 绝不会自带密钥。
- **绝不分享**：不要发给朋友，不要写进问题反馈，也不要出现在截图里。
- **密钥会过期**：有效期由你在创建时选择（30 天到一年）。到期后请创建新的密钥，并使用“**设置 → 更换密钥**”。如果手机不慎落入他人之手，较短的有效期可以减少损失。
- **访问可能受限**：Garmin 可能会限制或暂停访问。因此 Saltboard 会把数据保存在手机上，已经结束的日子绝不会重新加载。

## 配合 Garmin Connect 使用，而不是取代它

你仍然需要 **Garmin Connect** 应用。它负责同步手表，你也要在其中管理设备、设置、目标、训练、训练指导和所有社交功能。Saltboard 只**读取**你的数据，并以不同的方式显示；每个活动都有“**在 Garmin Connect 中打开**”按钮。

**非官方应用。** Saltboard 是一个独立项目，与 Garmin 无关联，也未获 Garmin 认可或赞助。Garmin、Garmin Connect、Body Battery 及其他 Garmin 标志是 Garmin Ltd. 或其子公司的商标；Saltboard 使用这些名称仅为说明你的数据来源，并且不显示 Garmin 徽标。

## 隐私

你的密钥和数据只保存在你的手机上。没有 Saltboard 服务器，也没有分析；你的数据绝不会被分享、出售或用于训练 AI 模型。应用只连接 Garmin（你的数据）、OpenFreeMap（地图）和 GitHub（每天最多查询一次是否有必要更新；如果你开启更新检查，还会查询是否有新版本）。如果你开启 Garmin 个人资料照片，照片会从 Garmin 指定的服务器加载。详情请参阅[隐私政策](../../PRIVACY.md)（英文）。

## 借助 AI 开发

Saltboard 借助 AI 开发。所有文字也都由 AI 完成：英文由 AI 撰写，其他语言（包括本页）由 AI 从英文翻译，未经母语人士审校。AI 可能会出错：代码、数字和措辞都有可能。

- **用词有误**：在应用中报告（“**设置 → 语言 → 报告翻译错误**”），或使用[翻译错误](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml)表单。
- **其他看起来不对的地方**：使用[错误报告](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml)表单。切勿附上你的密钥或健康数据。

## 并非医疗建议

Saltboard 显示的是来自你的 Garmin 设备的趋势，并非医疗建议。它仅供日常健康参考，不是医疗器械，也不用于诊断、治疗或预防任何疾病。如感到不适，请咨询医生。

---

其他所有内容请参阅[英文版 README](../../README.md)。
