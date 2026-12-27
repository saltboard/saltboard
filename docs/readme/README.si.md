# Saltboard — ඔබේ Garmin දත්ත, ලස්සනට, Android මත

[Bahasa Indonesia](README.id.md) · [Deutsch](README.de.md) · [English](../../README.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Português (Portugal)](README.pt-PT.md) · [Русский](README.ru.md) · [العربية](README.ar.md) · **සිංහල** · [தமிழ்](README.ta.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md)

Saltboard යනු **ඔබේම** Garmin Connect දත්ත වඩා සන්සුන්, මිත්‍රශීලී ආකාරයකින් පෙන්වන නොමිලේ ලැබෙන, විවෘත මූලාශ්‍ර Android යෙදුමකි. එය විනෝදාංශයක් ලෙස කරන, නිල නොවන ව්‍යාපෘතියක් වන අතර Garmin සමඟ සම්බන්ධ නැත.

> **මුල් සංවර්ධන අවධිය.** අනුවාදය 0න් ආරම්භ වන තාක් (0.x), නිකුතුවෙන් නිකුතුවට Saltboard බොහෝ වෙනස් විය හැක: විශේෂාංග, තිර සහ සැකසීම් තැන මාරු වීමට, වෙනස් වීමට හෝ ඉවත් වීමට ඉඩ ඇත. 1.0.0 එන්නේ එය සූදානම් බව පරිශීලකයන්ගේ අදහස්වලින් පෙනෙන විටය. `-beta` කොටස සහිත අනුවාදයක් (උදාහරණයක් ලෙස `0.2.0-beta.1`) යනු එම අංකය සහිත නිකුතුවේ පෙරදසුනකි.

## Saltboard ඇයි

- **ඔබේ දත්ත එක බැල්මකින්**: **අද** පිටුව ඔබේ දවස (පියවර, නින්ද, හෘද ස්පන්දනය, HRV, Body Battery, ආතතිය) පෙන්වයි; **ප්‍රවණතා** සතියක් හෝ මාසයක් පෙන්වයි; **ව්‍යායාම** සිතියම්, ප්‍රස්තාර සහ වට සමඟ ඔබේ ක්‍රීඩා පෙන්වයි; **මම** පිටුව මාස සහ වසර ගණනාවක් තුළ ඔබේ තත්ත්වය පෙන්වයි, උදාහරණයක් ලෙස ඔබේම සුපුරුදු අගයන් සමඟ සැසඳූ VO2max සහ විවේක හෘද ස්පන්දනය.
- **සැලසුමෙන්ම පෞද්ගලිකයි**: ගිණුමක් නැත, Saltboard සේවාදායකයක් නැත, භාවිත විශ්ලේෂණ නැත, දැන්වීම් නැත. ඔබේ දත්ත ඔබේ දුරකථනයේම පවතී.
- **ඔබේම යතුර**: Saltboard ඔබේ දත්ත කෙළින්ම කියවන්නේ Garmin හි නිල [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api) වෙතින්, ඔබ සතුව පමණක් ඇති යතුරකිනි.
- **Garmin Connect සඳහා සහායකයෙක්**: එය දත්ත කියවනවා පමණයි, ඔබේ Garmin ගිණුමට කිසිදා කිසිවක් ලියන්නේ නැත.
- **භාෂා දහඅටක්**: අරාබි, ඉංග්‍රීසි, ඉතාලි, ඉන්දුනීසියානු, කොරියානු, චීන (සරල සහ සාම්ප්‍රදායික), ජපන්, ජර්මන්, දෙමළ, පෘතුගීසි (බ්‍රසීලය සහ පෘතුගාලය), පෝලන්ත, ප්‍රංශ, රුසියානු, ලන්දේසි, ස්පාඤ්ඤ සහ සිංහල.

## තිර රූප

දත්ත මනඃකල්පිතයි; ඒවා කිසිදු සැබෑ පුද්ගලයෙකුට අයත් නොවේ. තිර රූප ඉංග්‍රීසි භාෂාවෙන් ඇති යෙදුමේ ඒවාය.

<table>
<tr>
<td align="center" valign="top" width="33%"><b>අද</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="අද: ඉලක්කය දක්වා පියවර, දවසේ ව්‍යායාමය, Body Battery, තීව්‍ර මිනිත්තු, කැලරි සහ නින්ද" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>ප්‍රවණතා</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="ප්‍රවණතා, මාසයක්: දිනකට සාමාන්‍ය පියවර ගණන සහ ඉලක්කය සපුරා ගත් දින සලකුණු කළ දින දර්ශනයක්" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>ව්‍යායාම</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="ව්‍යායාම: දිවීමක්, පාපැදි ගමනක්, පිහිනීමක් සහ වෙනත් ක්‍රීඩා ලැයිස්තුවක්, සෑම ක්‍රීඩාවකටම තමන්ගේම වර්ණයක් ඇත" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>ව්‍යායාමයක්</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="ව්‍යායාමයක්: වේක්සර්ෆ් සැසියක රැලි, රැලි මත කාලය, දුර සහ සිතියමේ ගමන් මග" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>මම</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="මම: වසර ගණනාවක VO2max, ෆිට්නස් වයස සහ විවේක හෘද ස්පන්දනය" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>බෙදාගන්නා රූපය</b><br>
<a href="../screenshots/share-image.webp"><img alt="බෙදාගන්නා රූපයක්: හිරු බසින වෙරළක දුවන්නෙකුගේ චිත්‍රයක් මත දිවීමක මාර්ගය, දුර, කාලය සහ පේස්" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## බාගත කිරීම

| නාලිකාව | එය කුමක්ද | බාගත කරන්න | නිකුතු පිටුව |
|---|---|---|---|
| **ස්ථාවර** | නවතම නිකුතුව (1.0.0 දක්වා 0.x බීටා). මෙතැනින් අරඹන්න. | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [නවතම නිකුතුව](https://github.com/saltboard/saltboard/releases/latest) |
| **රාත්‍රී** | යමක් වෙනස් වූ විට රාත්‍රියකට වරක් සාදයි. බිඳී තිබිය හැක. | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [නවතම රාත්‍රී අනුවාදය](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **කැනරි** | සෑම වෙනසකින් පසුවම නැවත සාදයි. බිඳී තිබීමට වැඩිම ඉඩ ඇත්තේ මෙයයි. | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [කැනරි](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **අවශ්‍යතා**: Android 12 හෝ ඊට අලුත් අනුවාදයක් සහිත 64-bit ARM දුරකථනයක්. Saltboard Google Play හි නැත.
- **නාලිකා මාරු කිරීම**: තුනම එකම යතුරෙන් අත්සන් කර ඇති බැවින් ඒවා අතර මාරු විය හැක; Android ස්ථාපනය කරන්නේ අඩු අනුවාදයක් මත ඉහළ අනුවාදයක් පමණි. **සැකසීම් → යාවත්කාලීන** මගින් ඔබේ නාලිකාවේ අලුත් අනුවාද ගැන දැනගත හැක (පෙරනිමියෙන් අක්‍රියයි).
- **බාගත කළ ගොනුව සත්‍යාපනය කිරීම**: නිකුතු සටහන්වල APK ගොනුවේ SHA-256 අගය සහ අත්සන් සහතිකයේ ඇඟිලි සලකුණ ඇත.

## ආරම්භ කරන්න

1. **ස්ථාපනය කරන්න**: බාගත කළ APK ගොනුව විවෘත කර එම මූලාශ්‍රයෙන් ස්ථාපනය කිරීමට ඉඩ දෙන්න. නොදන්නා සංවර්ධකයෙකු ගැන Play Protect අනතුරු ඇඟවිය හැක (_More details → Install anyway_).
2. **ඔබේ Personal API යතුර සාදන්න**: වෙබයේ Garmin Connect වෙත පුරනය වී **Settings → Personal API Key** (<https://connect.garmin.com/app/settings/personalApiToken>) විවෘත කරන්න; Saltboard හි **යතුරක් සාදන්න** බොත්තමද එම පිටුවම විවෘත කරයි. **Create Key** තට්ටු කර, Garmin හි Personal API කොන්දේසි කියවා පිළිගෙන, යතුර පිටපත් කරන්න. එය පෙන්වන්නේ එක් වරක් පමණි.
3. **පුරනය වන්න**: Saltboard විවෘත කර, යතුර අලවා, **පුරනය වන්න** තට්ටු කරන්න. යතුර ඔබේ දුරකථනයේ සංකේතනය කර ගබඩා කෙරේ.

### ඔබේ යතුර සඳහා නීති

මේවා Garmin හි Personal API කොන්දේසි සහ නිතර අසන ප්‍රශ්නවලින් ගත් ඒවාය:

- **ඔබට පමණි**: සෑම පරිශීලකයෙකුටම තමන්ගේම දත්තවලට පෞද්ගලික, වාණිජ නොවන ප්‍රවේශය සඳහා තමන්ගේම යතුරක් අවශ්‍යයි. Saltboard කිසිදා යතුරක් සමඟ නොඑයි.
- **කිසිදා බෙදා නොගන්න**: මිතුරන් සමඟවත්, issue එකකවත්, තිර රූපයකවත් නොවේ.
- **එය කල් ඉකුත් වේ**: සාදන විට ඔබ තෝරාගන්නා කාලයෙන් පසුව (දින 30 සිට වසරක් දක්වා). අලුත් එකක් සාදා **සැකසීම් → යතුර මාරු කරන්න** භාවිත කරන්න. කෙටි කාලයක් තේරීමෙන්, ඔබේ දුරකථනයේ ආරක්ෂාව කිසිදාක බිඳුණහොත් සිදුවන හානිය අඩු වේ.
- **ප්‍රවේශය සීමා විය හැක**: Garmin ප්‍රවේශය සීමා කිරීමට හෝ අත්හිටුවීමට ඉඩ ඇත. එබැවින් Saltboard දත්ත දුරකථනයේ සුරකින අතර අවසන් වූ දිනයක් නැවත කිසිදා පූරණය නොකරයි.

## Garmin Connect සඳහා සහායකයෙක්, ආදේශකයක් නොවේ

ඔබට තවමත් **Garmin Connect** යෙදුම අවශ්‍යයි. එය ඔබේ ඔරලෝසුව සමමුහුර්ත කරන අතර උපාංග, සැකසීම්, ඉලක්ක, පුහුණු සැලසුම්, පුහුණු උපදෙස් සහ සියලු සමාජ විශේෂාංග කළමනාකරණය කරන්නේ එහිය. Saltboard ඔබේ දත්ත **කියවා** වෙනස් ආකාරයකින් පෙන්වනවා පමණි; සෑම ව්‍යායාමයකම **Garmin Connect හි විවෘත කරන්න** බොත්තමක් ඇත.

**නිල නොවන යෙදුමකි.** Saltboard ස්වාධීන ව්‍යාපෘතියකි. එය Garmin සමඟ සම්බන්ධ නැත, Garmin විසින් අනුමත කර හෝ අනුග්‍රහය දක්වා නැත. Garmin, Garmin Connect, Body Battery සහ අනෙකුත් Garmin ලකුණු Garmin Ltd. හෝ එහි අනුබද්ධ සමාගම්වල වෙළඳ ලකුණු වේ. Saltboard ඒවා භාවිත කරන්නේ ඔබේ දත්ත ලැබෙන තැන දැක්වීමට පමණක් වන අතර Garmin ලාංඡනය නොපෙන්වයි.

## පෞද්ගලිකත්වය

ඔබේ යතුර සහ දත්ත ඔබේ දුරකථනයේම පවතී: Saltboard සේවාදායකයක් නැත, භාවිත විශ්ලේෂණ නැත, කිසිවක් බෙදා නොගනී, විකුණන්නේ නැත, AI ආකෘති පුහුණුවට භාවිත කරන්නේද නැත. යෙදුම සම්බන්ධ වන්නේ Garmin (ඔබේ දත්ත), OpenFreeMap (සිතියම්) සහ GitHub (උපරිම වශයෙන් දිනකට වරක්: යාවත්කාලීනයක් අනිවාර්යද යන්න සහ, ඔබ යාවත්කාලීන පරීක්ෂාව ක්‍රියාත්මක කළහොත්, අලුත් අනුවාදයක් තිබේද යන්න) වෙත පමණි. ඔබ Garmin පැතිකඩ පින්තූරය ක්‍රියාත්මක කළහොත්, එය Garmin එය සඳහා දක්වන සේවාදායකයෙන් ලබා ගනී. විස්තර [පෞද්ගලිකත්ව ප්‍රතිපත්තියේ](../../PRIVACY.md) (ඉංග්‍රීසියෙන්) ඇත.

## AI සමඟ නිපදවා ඇත

Saltboard නිපදවන්නේ AI සමඟය. එහි සියලු පෙළද AI විසින් ලියා ඇත: ඉංග්‍රීසි පෙළ AI සමඟ ලියා ඇති අතර, මෙම පිටුව ඇතුළු අනෙක් සියලු භාෂා AI විසින් ඉංග්‍රීසියෙන් පරිවර්තනය කර ඇත; ස්වදේශීය කථිකයෙකු ඒවා පරීක්ෂා කර නැත. කේතයේ, අගයන්වල හෝ වචනවල AI අතින් වැරදි සිදු විය හැක.

- **වැරදි වචන**: යෙදුම තුළින් (**සැකසීම් → භාෂාව → පරිවර්තන දෝෂයක් වාර්තා කරන්න**) හෝ [පරිවර්තන දෝෂ](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml) පෝරමයෙන් වාර්තා කරන්න.
- **වැරදි ලෙස පෙනෙන වෙනත් ඕනෑම දෙයක්**: [දෝෂ වාර්තා](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml) පෝරමය භාවිත කරන්න. ඔබේ යතුර හෝ සෞඛ්‍ය දත්ත කිසිදා අමුණන්න එපා.

## වෛද්‍ය උපදෙස් නොවේ

Saltboard පෙන්වන්නේ ඔබේ Garmin උපාංගයේ ප්‍රවණතා මිස වෛද්‍ය උපදෙස් නොවේ. එය සාමාන්‍ය යහපැවැත්ම සඳහා වන යෙදුමක් මිස වෛද්‍ය උපාංගයක් නොවේ; එය කිසිදු රෝගී තත්ත්වයක් හඳුනා නොගනී, ප්‍රතිකාර නොකරයි, වළක්වන්නේද නැත. ඔබට අසනීපයක් දැනේ නම් වෛද්‍යවරයෙකු හමු වන්න.

---

අනෙක් සියල්ල [ඉංග්‍රීසි README ගොනුවේ](../../README.md) ඇත.
