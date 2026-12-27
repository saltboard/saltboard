# Saltboard — 내 Garmin 데이터를 아름답게, Android에서

[Bahasa Indonesia](README.id.md) · [Deutsch](README.de.md) · [English](../../README.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Português (Portugal)](README.pt-PT.md) · [Русский](README.ru.md) · [العربية](README.ar.md) · [සිංහල](README.si.md) · [தமிழ்](README.ta.md) · [日本語](README.ja.md) · **한국어** · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md)

Saltboard는 **내** Garmin Connect 데이터를 더 차분하고 친근한 화면으로 보여 주는 무료 오픈소스 Android 앱이에요. 취미로 만드는 비공식 프로젝트이며 Garmin과 제휴하지 않았어요.

> **초기 개발 단계예요.** 버전이 0으로 시작하는 동안(0.x)에는 릴리스마다 Saltboard가 크게 달라질 수 있어요. 기능, 화면, 설정이 옮겨지거나 바뀌거나 사라질 수 있어요. 1.0.0은 사용자 의견으로 보아 준비가 되었을 때 나와요. `-beta`가 붙은 버전(예: `0.2.0-beta.1`)은 그 번호로 나올 릴리스의 미리보기예요.

## Saltboard를 쓰는 이유

- **한눈에 보는 내 데이터**: **오늘**에서는 하루(걸음 수, 수면, 심박수, HRV, Body Battery, 스트레스)를, **추세**에서는 한 주나 한 달을, **활동**에서는 지도, 차트, 랩과 함께 운동 기록을, **나**에서는 몇 달, 몇 년에 걸친 변화(예: 평소 값과 비교한 VO2 Max와 안정 시 심박수)를 볼 수 있어요.
- **처음부터 개인정보를 지키는 설계**: 계정도, Saltboard 서버도, 사용 분석도, 광고도 없어요. 데이터는 내 휴대전화에만 있어요.
- **나만의 키**: Saltboard는 나만 가진 키로 Garmin의 공식 [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api)에서 데이터를 직접 읽어요.
- **Garmin Connect와 함께 쓰는 앱**: 데이터를 읽기만 하고 Garmin 계정에는 아무것도 쓰지 않아요.
- **18개 언어**: 네덜란드어, 독일어, 러시아어, 스페인어, 싱할라어, 아랍어, 영어, 이탈리아어, 인도네시아어, 일본어, 중국어(간체 및 번체), 타밀어, 포르투갈어(브라질 및 포르투갈), 폴란드어, 프랑스어, 한국어.

## 스크린샷

데이터는 지어낸 것이며 실제 인물의 것이 아니에요. 스크린샷은 영어로 표시된 앱이에요.

<table>
<tr>
<td align="center" valign="top" width="33%"><b>오늘</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="오늘: 목표 대비 걸음 수, 이날의 활동, Body Battery, 강도 운동 시간, 칼로리, 수면" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>추세</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="추세, 한 달: 하루 평균 걸음 수와 목표를 달성한 날이 표시된 달력" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>활동</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="활동: 러닝, 라이딩, 수영 등 여러 스포츠의 목록. 스포츠마다 색이 달라요" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>활동 상세</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="활동 상세: 웨이크서핑 세션의 파도, 파도 탄 시간, 거리, 지도 위의 경로" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>나</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="나: 여러 해의 VO2 Max, 피트니스 연령, 안정 시 심박수" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>공유 이미지</b><br>
<a href="../screenshots/share-image.webp"><img alt="공유 이미지: 해 질 녘 해변을 달리는 사람 그림 위에 러닝 경로, 거리, 시간, 페이스" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## 다운로드

| 채널 | 설명 | 다운로드 | 릴리스 페이지 |
|---|---|---|---|
| **안정 버전** | 최신 릴리스예요(1.0.0 전까지는 0.x 베타). 처음이라면 이 버전을 받으세요. | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [최신 릴리스](https://github.com/saltboard/saltboard/releases/latest) |
| **나이틀리** | 변경 사항이 있으면 매일 밤 한 번 만들어져요. 제대로 작동하지 않을 수 있어요. | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [최신 나이틀리](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **카나리아** | 변경할 때마다 다시 만들어져요. 제대로 작동하지 않을 가능성이 가장 커요. | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [카나리아](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **요구 사항**: Android 12 이상을 실행하는 64비트 ARM 휴대전화. Saltboard는 Google Play에 없어요.
- **채널 바꾸기**: 세 채널 모두 같은 키로 서명되어 서로 바꿔 설치할 수 있어요. 단, Android에서는 설치된 버전보다 높은 버전만 덮어쓸 수 있어요. **설정 → 업데이트**에서 사용 중인 채널의 새 빌드 알림을 켤 수 있어요(기본값은 꺼짐).
- **다운로드한 파일 확인**: 릴리스 노트에 APK의 SHA-256과 서명 인증서의 지문이 있어요.

## 시작하기

1. **설치**: 다운로드한 APK를 열고 해당 출처의 설치를 허용하세요. Play Protect가 알 수 없는 개발자라고 경고할 수 있어요(_세부정보 더보기 → 무시하고 설치하기_).
2. **Personal API 키 만들기**: 웹에서 Garmin Connect에 로그인하고 **Settings → Personal API Key**(<https://connect.garmin.com/app/settings/personalApiToken>)를 여세요. Saltboard의 **키 만들기** 버튼도 같은 페이지를 열어요. **Create Key**를 탭하고 Garmin의 Personal API 약관을 읽고 동의한 뒤 키를 복사하세요. 키는 한 번만 표시돼요.
3. **로그인**: Saltboard를 열고 키를 붙여넣은 다음 **로그인**을 탭하세요. 키는 휴대전화에 암호화되어 저장돼요.

### 키 사용 규칙

Garmin의 Personal API 약관과 FAQ에 나온 규칙이에요.

- **본인 전용**: 사용자마다 자신의 데이터에 개인적, 비상업적으로 접근할 자신의 키가 필요해요. Saltboard에는 키가 들어 있지 않아요.
- **절대 공유 금지**: 친구에게도, 이슈에도, 스크린샷에도 키를 드러내지 마세요.
- **만료됨**: 만들 때 선택한 기간(30일에서 1년)이 지나면 만료돼요. 새 키를 만들고 **설정 → 키 교체**를 사용하세요. 기간이 짧을수록 휴대전화가 침해되었을 때의 피해가 줄어요.
- **접근이 제한될 수 있음**: Garmin이 접근을 제한하거나 중단할 수 있어요. 그래서 Saltboard는 데이터를 휴대전화에 저장하고, 이미 끝난 날은 다시 불러오지 않아요.

## Garmin Connect를 대신하지 않고 함께 쓰는 앱

**Garmin Connect** 앱은 여전히 필요해요. 워치를 동기화하고 기기, 설정, 목표, 운동, 코칭, 소셜 기능을 관리하는 곳은 Garmin Connect예요. Saltboard는 데이터를 **읽어서** 다르게 보여 주기만 해요. 모든 활동에는 **Garmin Connect에서 열기** 버튼이 있어요.

**비공식 앱이에요.** Saltboard는 독립적인 프로젝트예요. Garmin과 제휴하지 않았고 Garmin의 보증이나 후원을 받지 않았어요. Garmin, Garmin Connect, Body Battery 및 기타 Garmin 표시는 Garmin Ltd. 또는 그 자회사의 상표예요. Saltboard는 데이터의 출처를 알리기 위해서만 이 이름을 사용하고 Garmin 로고는 표시하지 않아요.

## 개인정보 보호

키와 데이터는 내 휴대전화에만 있어요. Saltboard 서버도 사용 분석도 없고, 데이터를 공유하거나 판매하거나 AI 모델 학습에 사용하지 않아요. 앱은 Garmin(내 데이터), OpenFreeMap(지도), GitHub(많아야 하루 한 번: 업데이트가 필수인지, 업데이트 확인을 켰다면 새 버전이 나왔는지)와만 통신해요. Garmin 프로필 사진을 켜면 Garmin이 지정한 서버에서 사진을 불러와요. 자세한 내용은 [개인정보처리방침](../../PRIVACY.md)(영어)에 있어요.

## AI로 만들었어요

Saltboard는 AI로 만들어요. 모든 글도 AI가 썼어요. 영어는 AI로 작성하고, 이 페이지를 포함한 다른 언어는 AI가 영어에서 번역했으며 원어민의 검토를 거치지 않았어요. AI는 코드, 숫자, 표현에서 실수할 수 있어요.

- **틀린 표현**: 앱(**설정 → 언어 → 번역 오류 신고**)이나 [번역 오류](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml) 양식으로 알려 주세요.
- **그 밖에 잘못되어 보이는 것**: [버그 신고](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml) 양식을 사용하세요. 키나 건강 데이터는 절대 첨부하지 마세요.

## 의학적 조언이 아니에요

Saltboard는 Garmin 기기의 추세를 보여 주며 의학적 조언이 아니에요. 일반적인 건강 관리를 위한 앱이고, 의료 기기가 아니며, 어떤 질환도 진단하거나 치료하거나 예방하지 않아요. 몸이 좋지 않으면 의사와 상담하세요.

---

그 밖의 모든 내용은 [영어 README](../../README.md)에 있어요.
