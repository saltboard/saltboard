# Saltboard — Twoje dane z Garmina, pięknie podane, na Androidzie

[Bahasa Indonesia](README.id.md) · [Deutsch](README.de.md) · [English](../../README.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · **Polski** · [Português (Brasil)](README.pt-BR.md) · [Português (Portugal)](README.pt-PT.md) · [Русский](README.ru.md) · [العربية](README.ar.md) · [සිංහල](README.si.md) · [தமிழ்](README.ta.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md)

Saltboard to darmowa aplikacja open source na Androida, która pokazuje **Twoje własne** dane z Garmin Connect w spokojniejszej, przyjaźniejszej formie. To projekt hobbystyczny, nieoficjalny i niepowiązany z firmą Garmin.

> **Wczesna wersja.** Dopóki numer wersji zaczyna się od 0 (0.x), Saltboard może się mocno zmieniać między wydaniami: funkcje, ekrany i ustawienia mogą zmieniać miejsce, działać inaczej albo znikać. Wersja 1.0.0 pojawi się, gdy z opinii użytkowników będzie wynikać, że aplikacja jest gotowa. Wersja z dopiskiem `-beta` (na przykład `0.2.0-beta.1`) to zapowiedź wydania o tym numerze.

## Dlaczego Saltboard

- **Twoje dane na pierwszy rzut oka**: **Dziś** pokazuje Twój dzień (kroki, sen, tętno, HRV, Body Battery, stres), **Trendy** tydzień albo miesiąc, **Aktywności** Twoje sporty z mapami, wykresami i okrążeniami, a **Ja** to, jak Ci idzie na przestrzeni miesięcy i lat, na przykład VO2max i tętno spoczynkowe w porównaniu z Twoimi zwykłymi wartościami.
- **Prywatność od podstaw**: bez konta, bez serwera Saltboard, bez analityki, bez reklam. Twoje dane zostają na Twoim telefonie.
- **Twój własny klucz**: Saltboard czyta dane bezpośrednio z oficjalnego [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api) Garmina, używając klucza, który masz tylko Ty.
- **Uzupełnienie Garmin Connect**: aplikacja tylko czyta dane i nigdy niczego nie zapisuje na Twoim koncie Garmin.
- **Osiemnaście języków**: angielski, arabski, chiński (uproszczony i tradycyjny), francuski, hiszpański, indonezyjski, japoński, koreański, niderlandzki, niemiecki, polski, portugalski (Brazylia i Portugalia), rosyjski, syngaleski, tamilski i włoski.

## Zrzuty ekranu

Dane są zmyślone i nie należą do żadnej prawdziwej osoby. Zrzuty pokazują angielską wersję aplikacji.

<table>
<tr>
<td align="center" valign="top" width="33%"><b>Dziś</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="Dziś: kroki w stosunku do celu, aktywność dnia, Body Battery, minuty intensywności, kalorie i sen" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Trendy</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="Trendy, miesiąc: średnia liczba kroków dziennie i kalendarz z zaznaczonymi dniami, w których cel został osiągnięty" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Aktywności</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="Aktywności: lista z biegiem, jazdą na rowerze, pływaniem i innymi sportami, każdy sport w swoim kolorze" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>Aktywność</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="Aktywność: sesja wakesurfingu z falami, czasem na fali, dystansem i trasą na mapie" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Ja</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="Ja: VO2max na przestrzeni lat, wiek sprawnościowy i tętno spoczynkowe" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Obraz do udostęp&shy;nienia</b><br>
<a href="../screenshots/share-image.webp"><img alt="Obraz do udostępnienia: bieg z trasą, dystansem, czasem i tempem, a pod nimi rysunek biegacza na plaży o zachodzie słońca" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## Pobieranie

| Kanał | Co to jest | Pobierz | Strona wydania |
|---|---|---|---|
| **Stabilny** | Najnowsze wydanie (do wersji 1.0.0 jest to beta 0.x). Zacznij od niego. | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [najnowsze wydanie](https://github.com/saltboard/saltboard/releases/latest) |
| **Nightly** | Budowany raz w nocy, gdy coś się zmieniło. Może nie działać poprawnie. | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [najnowsza wersja nocna](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **Canary** | Budowany po każdej zmianie. Tu o błędy najłatwiej. | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [canary](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **Wymagania**: telefon z 64-bitowym procesorem ARM i Androidem 12 lub nowszym. Aplikacji Saltboard nie ma w Google Play.
- **Zmiana kanału**: wszystkie trzy są podpisane tym samym kluczem, więc możesz się między nimi przełączać; Android instaluje tylko wyższą wersję na niższej. **Ustawienia → Aktualizacje** mogą informować o nowych wersjach z Twojego kanału (domyślnie wyłączone).
- **Sprawdzenie pobranego pliku**: opis wydania zawiera sumę SHA-256 pliku APK i odcisk certyfikatu, którym go podpisano.

## Pierwsze kroki

1. **Zainstaluj**: otwórz pobrany plik APK i zezwól na instalowanie z tego źródła. Play Protect może ostrzec przed nieznanym deweloperem (_Więcej szczegółów → Zainstaluj mimo to_).
2. **Utwórz swój klucz Personal API**: zaloguj się do Garmin Connect w przeglądarce i otwórz **Settings → Personal API Key** (<https://connect.garmin.com/app/settings/personalApiToken>); tę samą stronę otwiera przycisk **Utwórz klucz** w aplikacji Saltboard. Wybierz **Create Key**, przeczytaj i zaakceptuj warunki Personal API Garmina, a potem skopiuj klucz. Jest pokazywany tylko raz.
3. **Zaloguj się**: otwórz Saltboard, wklej klucz i wybierz **Zaloguj się**. Klucz jest przechowywany na Twoim telefonie w postaci zaszyfrowanej.

### Zasady dotyczące klucza

Wynikają z warunków Personal API Garmina i jego strony z pytaniami i odpowiedziami:

- **Tylko Twój**: każdy użytkownik potrzebuje własnego klucza, do osobistego, niekomercyjnego dostępu do własnych danych. Saltboard nigdy nie zawiera gotowego klucza.
- **Nigdy go nie udostępniaj**: ani znajomym, ani w zgłoszeniu, ani na zrzucie ekranu.
- **Klucz wygasa**: po okresie wybranym przy jego tworzeniu (od 30 dni do roku). Utwórz wtedy nowy i użyj **Ustawienia → Zmień klucz**. Krótszy okres ogranicza szkody, gdyby ktoś przejął kontrolę nad Twoim telefonem.
- **Dostęp może zostać ograniczony**: Garmin może ograniczyć lub zawiesić dostęp. Dlatego Saltboard zapisuje dane na telefonie i nigdy nie pobiera ponownie zakończonego dnia.

## Uzupełnienie Garmin Connect, a nie zamiennik

Nadal potrzebujesz aplikacji **Garmin Connect**. To ona synchronizuje zegarek i to w niej zarządzasz urządzeniami, ustawieniami, celami, treningami, planami treningowymi i funkcjami społecznościowymi. Saltboard tylko **czyta** Twoje dane i pokazuje je inaczej; każda aktywność ma przycisk **Otwórz w Garmin Connect**.

**Nieoficjalna aplikacja.** Saltboard to niezależny projekt. Nie jest powiązany z firmą Garmin ani przez nią popierany czy sponsorowany. Garmin, Garmin Connect, Body Battery i inne oznaczenia Garmin są znakami towarowymi Garmin Ltd. lub jej spółek zależnych; Saltboard używa tych nazw wyłącznie po to, by wskazać, skąd pochodzą Twoje dane, i nie pokazuje logo Garmin.

## Prywatność

Klucz i dane zostają na Twoim telefonie. Nie ma serwera Saltboard ani analityki, a Twoje dane nigdy nie są udostępniane, sprzedawane ani używane do trenowania modeli AI. Aplikacja łączy się tylko z Garminem (Twoje dane), OpenFreeMap (mapy) i GitHubem (najwyżej raz dziennie: czy wymagana jest aktualizacja, a jeśli włączysz sprawdzanie aktualizacji, to także czy jest nowsza wersja). Jeśli włączysz swoje zdjęcie profilowe z Garmina, jest ono pobierane z serwera, który wskazuje Garmin. Szczegóły są w [polityce prywatności](../../PRIVACY.md) (po angielsku).

## Stworzone z pomocą AI

Saltboard powstaje z pomocą AI. Wszystkie teksty też tworzy AI: angielskie są napisane przez AI, a pozostałe języki, także ta strona, są z nich przetłumaczone przez AI i nie sprawdzały ich osoby, dla których są to języki ojczyste. AI może popełniać błędy: w kodzie, w liczbach i w tekstach.

- **Błędne słowo**: zgłoś je w aplikacji (**Ustawienia → Język → Zgłoś błąd w tłumaczeniu**) albo przez formularz [błędu w tłumaczeniu](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml).
- **Coś innego wygląda źle**: użyj formularza [zgłoszenia błędu](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml). Nigdy nie dołączaj swojego klucza ani danych o zdrowiu.

## To nie są porady medyczne

Saltboard pokazuje trendy z urządzenia Garmin, nie porady medyczne. Pomaga dbać o ogólne samopoczucie, nie jest wyrobem medycznym i nie służy do diagnozowania, leczenia ani zapobiegania chorobom. Jeśli źle się czujesz, porozmawiaj z lekarzem.

---

Wszystko inne jest w [angielskim README](../../README.md).
