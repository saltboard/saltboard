# Saltboard — あなたの Garmin データを、美しく、Android で

[Bahasa Indonesia](README.id.md) · [Deutsch](README.de.md) · [English](../../README.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Português (Portugal)](README.pt-PT.md) · [Русский](README.ru.md) · [العربية](README.ar.md) · [සිංහල](README.si.md) · [தமிழ்](README.ta.md) · **日本語** · [한국어](README.ko.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md)

Saltboard は、**あなた自身の** Garmin Connect のデータを、より落ち着いた親しみやすい形で表示する、無料でオープンソースの Android アプリです。趣味で開発している非公式のプロジェクトで、Garmin とは提携していません。

> **開発の初期段階です。** バージョンが 0 で始まる間（0.x）は、リリースごとに Saltboard が大きく変わることがあります。機能、画面、設定が移動したり、変わったり、なくなったりする可能性があります。1.0.0 は、利用者の声から十分に完成したと判断できたときに公開します。`-beta` が付いたバージョン（例：`0.2.0-beta.1`）は、その番号のリリースのプレビュー版です。

## Saltboard の特長

- **データがひと目でわかる**：「**今日**」では一日（歩数、睡眠、心拍数、HRV、Body Battery、ストレス）、「**傾向**」では一週間または一か月、「**運動**」では地図、グラフ、ラップ付きのアクティビティ、「**自分**」では数か月から数年にわたる変化（VO2 Max や安静時心拍数と普段の値との比較など）を確認できます。
- **プライバシーを第一に設計**：アカウントも、Saltboard のサーバーも、分析も、広告もありません。データはあなたのスマートフォンにのみ保存されます。
- **あなた専用のキー**：Saltboard は、あなただけが持つキーを使って、Garmin 公式の [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api) から直接データを読み取ります。
- **Garmin Connect のコンパニオンアプリ**：データを読み取るだけで、Garmin アカウントに書き込むことはありません。
- **18 の言語**：アラビア語、イタリア語、インドネシア語、英語、オランダ語、韓国語、シンハラ語、スペイン語、タミル語、中国語（簡体字と繁体字）、ドイツ語、日本語、フランス語、ポーランド語、ポルトガル語（ブラジルとポルトガル）、ロシア語。

## スクリーンショット

データは架空のもので、実在の人物のものではありません。スクリーンショットは英語版のアプリです。

<table>
<tr>
<td align="center" valign="top" width="33%"><b>今日</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="今日：目標に対する歩数、その日のアクティビティ、Body Battery、運動量、カロリー、睡眠" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>傾向</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="傾向（1 か月）：一日の平均歩数と、目標を達成した日に印が付いたカレンダー" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>運動</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="運動：ランニング、サイクリング、スイミングなどの一覧。スポーツごとに色が異なります" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>アクティビティ</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="アクティビティ：ウェイクサーフィンのセッション。波の数、ライディング時間、距離、地図上の軌跡" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>自分</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="自分：長年にわたる VO2 Max、フィットネス年齢、安静時心拍数" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>共有用の画像</b><br>
<a href="../screenshots/share-image.webp"><img alt="共有用の画像：ランニングのルート、距離、タイム、ペースと、夕暮れのビーチを走る人のイラスト" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## ダウンロード

| チャンネル | 内容 | ダウンロード | リリースページ |
|---|---|---|---|
| **安定版** | 最新のリリース（1.0.0 までは 0.x のベータ版）。まずはこちらをどうぞ。 | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [最新のリリース](https://github.com/saltboard/saltboard/releases/latest) |
| **ナイトリー** | 変更があった日は、夜に一度ビルドされます。正しく動かないことがあります。 | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [最新のナイトリー](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **カナリア** | 変更のたびにビルドされます。不具合が最も起こりやすい版です。 | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [カナリア](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **動作環境**：64 ビット ARM プロセッサを搭載した、Android 12 以降のスマートフォン。Saltboard は Google Play では公開していません。
- **チャンネルの切り替え**：3 つとも同じ鍵で署名されているため、切り替えて使えます。ただし、Android では低いバージョンの上に高いバージョンしかインストールできません。「**設定 → アップデート**」で、使用中のチャンネルの新しいビルドの通知を受け取れます（初期設定ではオフ）。
- **ダウンロードしたファイルの確認**：リリースノートに、APK の SHA-256 と署名証明書のフィンガープリントを記載しています。

## はじめに

1. **インストールする**：ダウンロードした APK を開き、その提供元からのインストールを許可します。Play Protect が不明なデベロッパーについて警告することがあります（_詳細 → インストールする_）。
2. **Personal API キーを作成する**：ウェブで Garmin Connect にサインインし、**Settings → Personal API Key**（<https://connect.garmin.com/app/settings/personalApiToken>）を開きます。Saltboard の「**キーを作成**」ボタンでも同じページが開きます。**Create Key** をタップし、Garmin の Personal API の利用規約を読んで同意したら、キーをコピーします。キーは一度しか表示されません。
3. **サインインする**：Saltboard を開き、キーを貼り付けて「**サインイン**」をタップします。キーは暗号化されてスマートフォンに保存されます。

### キーのルール

Garmin の Personal API の利用規約とよくある質問に基づくルールです。

- **自分専用**：自分のデータに個人的かつ非商用でアクセスするために、利用者ごとに自分のキーが必要です。Saltboard にキーが付属することはありません。
- **決して共有しない**：友人に渡したり、問題の報告に書いたり、スクリーンショットに写したりしないでください。
- **有効期限がある**：作成時に選んだ期間（30 日から 1 年）が過ぎると期限切れになります。新しいキーを作成し、「**設定 → キーを置き換える**」を使ってください。期間を短くしておくと、スマートフォンが万一不正に使われたときの被害を抑えられます。
- **アクセスが制限されることがある**：Garmin はアクセスを制限したり停止したりすることがあります。そのため Saltboard はデータをスマートフォンに保存し、終わった日のデータを再び読み込むことはありません。

## Garmin Connect の代わりではなく、コンパニオン

**Garmin Connect** アプリは引き続き必要です。ウォッチの同期、デバイス、設定、目標、ワークアウト、コーチング、ソーシャル機能の管理は Garmin Connect で行います。Saltboard はデータを**読み取り**、違う形で表示するだけです。どのアクティビティにも「**Garmin Connect で開く**」ボタンがあります。

**非公式アプリです。** Saltboard は独立したプロジェクトです。Garmin とは提携しておらず、Garmin の承認や後援も受けていません。Garmin、Garmin Connect、Body Battery およびその他の Garmin のマークは、Garmin Ltd. またはその子会社の商標です。Saltboard はデータの取得元を示すためにのみこれらの名称を使用し、Garmin のロゴは表示しません。

## プライバシー

キーとデータはあなたのスマートフォンにのみ保存されます。Saltboard のサーバーや分析はなく、データが共有、販売されたり、AI モデルの学習に使われたりすることはありません。アプリが通信するのは、Garmin（あなたのデータ）、OpenFreeMap（地図）、GitHub（多くても一日一回、必須アップデートの有無と、アップデートの確認をオンにした場合は新しいバージョンの有無の確認）だけです。Garmin のプロフィール写真をオンにすると、写真は Garmin が指定するサーバーから読み込まれます。詳しくは[プライバシーポリシー](../../PRIVACY.md)（英語）をご覧ください。

## AI を使った開発

Saltboard は AI を使って開発されています。文章もすべて AI によるものです。英語は AI が書き、このページを含むほかの言語は AI が英語から翻訳したもので、ネイティブスピーカーによる確認は受けていません。AI はコード、数値、言葉づかいのどれでも間違えることがあります。

- **言葉の誤り**：アプリ（「**設定 → 言語 → 翻訳の誤りを報告**」）または[翻訳の誤り](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml)のフォームで報告してください。
- **そのほかにおかしいと思ったこと**：[不具合の報告](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml)のフォームをお使いください。キーや健康データは絶対に添付しないでください。

## 医学的なアドバイスではありません

Saltboard は Garmin デバイスからの傾向を表示するもので、医学的なアドバイスではありません。日々の健康づくりの参考にするためのアプリであり、医療機器ではなく、病気の診断、治療、予防を目的としていません。体調が優れないときは医師に相談してください。

---

そのほかの内容はすべて[英語版の README](../../README.md) にあります。
