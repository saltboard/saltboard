# Saltboard — deine Garmin-Daten, wunderschön, auf Android

[Bahasa Indonesia](README.id.md) · **Deutsch** · [English](../../README.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Português (Portugal)](README.pt-PT.md) · [Русский](README.ru.md) · [العربية](README.ar.md) · [සිංහල](README.si.md) · [தமிழ்](README.ta.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md)

Saltboard ist eine kostenlose Open-Source-App für Android, die **deine eigenen** Daten aus Garmin Connect ruhiger und freundlicher darstellt. Sie ist ein Hobbyprojekt, inoffiziell und nicht mit Garmin verbunden.

> **Frühe Entwicklungsphase.** Solange die Version mit 0 beginnt (0.x), kann sich Saltboard von Version zu Version stark ändern: Funktionen, Bildschirme und Einstellungen können wandern, sich ändern oder verschwinden. 1.0.0 erscheint, wenn die Rückmeldungen der Nutzer zeigen, dass die App so weit ist. Eine Version mit dem Zusatz `-beta` (zum Beispiel `0.2.0-beta.1`) ist eine Vorschau auf die Version mit dieser Nummer.

## Warum Saltboard

- **Deine Daten auf einen Blick**: **Heute** zeigt deinen Tag (Schritte, Schlaf, Herzfrequenz, HFV, Body Battery, Stress), **Trends** eine Woche oder einen Monat, **Aktivitäten** deine Sportarten mit Karten, Diagrammen und Runden, und **Ich**, wie es über Monate und Jahre läuft, zum Beispiel VO2max und Ruheherzfrequenz im Vergleich zu deinen üblichen Werten.
- **Privat von Grund auf**: kein Konto, kein Saltboard-Server, keine Analyse, keine Werbung. Deine Daten bleiben auf deinem Telefon.
- **Dein eigener Schlüssel**: Saltboard liest deine Daten direkt aus Garmins offizieller [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api), mit einem Schlüssel, den nur du hast.
- **Ein Begleiter zu Garmin Connect**: Die App liest nur und schreibt nie etwas in dein Garmin-Konto.
- **Achtzehn Sprachen**: Arabisch, Chinesisch (vereinfacht und traditionell), Deutsch, Englisch, Französisch, Indonesisch, Italienisch, Japanisch, Koreanisch, Niederländisch, Polnisch, Portugiesisch (Brasilien und Portugal), Russisch, Singhalesisch, Spanisch und Tamil.

## Screenshots

Die Daten sind erfunden und gehören keiner echten Person. Die Screenshots zeigen die App auf Englisch.

<table>
<tr>
<td align="center" valign="top" width="33%"><b>Heute</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="Heute: Schritte bis zum Ziel, die Aktivität des Tages, Body Battery, Intensitätsminuten, Kalorien und Schlaf" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Trends</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="Trends, ein Monat: die durchschnittlichen Schritte pro Tag und ein Kalender, der die Tage mit erreichtem Ziel markiert" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Aktivitäten</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="Aktivitäten: eine Liste mit einem Lauf, einer Radfahrt, einem Schwimmtraining und anderen Sportarten, jede in ihrer eigenen Farbe" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>Eine Aktivität</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="Eine Aktivität: eine Wakesurf-Session mit ihren Wellen, der Zeit auf der Welle, der Distanz und der Strecke auf einer Karte" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Ich</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="Ich: VO2max über die Jahre, Fitnessalter und Ruheherzfrequenz" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Bild zum Teilen</b><br>
<a href="../screenshots/share-image.webp"><img alt="Bild zum Teilen: ein Lauf mit Strecke, Distanz, Dauer und Pace, darunter die Zeichnung einer laufenden Person am Strand bei Sonnenuntergang" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## Download

| Kanal | Was es ist | Download | Versionsseite |
|---|---|---|---|
| **Stabil** | Die neueste veröffentlichte Version (bis 1.0.0 eine 0.x-Beta). Fang hier an. | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [neueste Version](https://github.com/saltboard/saltboard/releases/latest) |
| **Nightly** | Einmal pro Nacht gebaut, wenn sich etwas geändert hat. Kann fehlerhaft sein. | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [neuestes Nightly](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **Canary** | Nach jeder Änderung neu gebaut. Hier sind Fehler am wahrscheinlichsten. | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [Canary](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **Voraussetzungen**: ein Telefon mit 64-Bit-ARM-Prozessor und Android 12 oder neuer. Bei Google Play gibt es Saltboard nicht.
- **Kanal wechseln**: Alle drei sind mit demselben Schlüssel signiert, du kannst also zwischen ihnen wechseln; Android installiert nur eine höhere Version über eine niedrigere. **Einstellungen → Updates** kann dir neue Versionen deines Kanals melden (standardmäßig aus).
- **Download prüfen**: In den Versionshinweisen stehen die SHA-256-Prüfsumme der APK und der Fingerabdruck des Signaturzertifikats.

## Erste Schritte

1. **Installieren**: Öffne die heruntergeladene APK und erlaube die Installation aus dieser Quelle. Play Protect warnt eventuell vor einem unbekannten Entwickler (_Weitere Details → Trotzdem installieren_).
2. **Personal-API-Schlüssel erstellen**: Melde dich im Browser bei Garmin Connect an und öffne **Settings → Personal API Key** (<https://connect.garmin.com/app/settings/personalApiToken>); der Button **Schlüssel erstellen** in Saltboard öffnet dieselbe Seite. Tippe auf **Create Key**, lies und akzeptiere Garmins Bedingungen für die Personal API und kopiere den Schlüssel. Er wird nur einmal angezeigt.
3. **Anmelden**: Öffne Saltboard, füge den Schlüssel ein und tippe auf **Anmelden**. Der Schlüssel wird verschlüsselt auf deinem Telefon gespeichert.

### Regeln für deinen Schlüssel

Sie stammen aus Garmins Bedingungen und FAQ zur Personal API:

- **Nur für dich**: Jeder Nutzer braucht einen eigenen Schlüssel, für den persönlichen, nicht kommerziellen Zugriff auf die eigenen Daten. Saltboard enthält nie einen fertigen Schlüssel.
- **Gib ihn nie weiter**: nicht an Freunde, nicht in einer Fehlermeldung, nicht auf einem Screenshot.
- **Er läuft ab**: nach dem Zeitraum, den du beim Erstellen wählst (30 Tage bis ein Jahr). Erstelle dann einen neuen und nutze **Einstellungen → Schlüssel ersetzen**. Ein kürzerer Zeitraum begrenzt den Schaden, falls dein Telefon je in falsche Hände gerät.
- **Der Zugriff kann eingeschränkt werden**: Garmin kann den Zugriff begrenzen oder sperren. Deshalb speichert Saltboard Daten auf dem Telefon und lädt einen abgeschlossenen Tag nie erneut.

## Ein Begleiter zu Garmin Connect, kein Ersatz

Du brauchst weiterhin die App **Garmin Connect**. Sie synchronisiert deine Uhr, und dort verwaltest du Geräte, Einstellungen, Ziele, Trainings, Trainingspläne und alles Soziale. Saltboard **liest** deine Daten nur und zeigt sie anders; jede Aktivität hat den Button **In Garmin Connect öffnen**.

**Inoffiziell.** Saltboard ist ein unabhängiges Projekt. Es ist nicht mit Garmin verbunden und wird von Garmin weder unterstützt noch gesponsert. Garmin, Garmin Connect, Body Battery und andere Garmin-Marken sind Marken von Garmin Ltd. oder ihren Tochtergesellschaften; Saltboard verwendet diese Namen nur, um anzugeben, woher deine Daten kommen, und zeigt kein Garmin-Logo.

## Datenschutz

Dein Schlüssel und deine Daten bleiben auf deinem Telefon. Es gibt keinen Saltboard-Server und keine Analyse, und deine Daten werden nie weitergegeben, verkauft oder zum Trainieren von KI-Modellen verwendet. Die App verbindet sich nur mit Garmin (deine Daten), OpenFreeMap (Karten) und GitHub (höchstens einmal täglich: ob ein Update erforderlich ist und, wenn du die Update-Prüfung einschaltest, ob es eine neuere Version gibt). Wenn du dein Garmin-Profilbild einschaltest, wird es von dem Server geladen, den Garmin dafür nennt. Die Einzelheiten stehen in der [Datenschutzerklärung](../../PRIVACY.md) (auf Englisch).

## Mit KI entwickelt

Saltboard wird mit KI entwickelt. Auch alle Texte stammen von KI: Das Englische ist mit KI geschrieben, und die anderen Sprachen, auch diese Seite, sind mit KI daraus übersetzt, ohne Prüfung durch Muttersprachler. KI kann Fehler machen: im Code, in den Zahlen und in den Texten.

- **Ein falsches Wort**: Melde es in der App (**Einstellungen → Sprache → Übersetzungsfehler melden**) oder über das Formular für [Übersetzungsfehler](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml).
- **Etwas anderes sieht falsch aus**: Nutze das Formular für [Fehlerberichte](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml). Hänge nie deinen Schlüssel oder deine Gesundheitsdaten an.

## Keine medizinische Beratung

Saltboard zeigt Trends von deinem Garmin-Gerät, keine medizinische Beratung. Die App dient dem allgemeinen Wohlbefinden, ist kein Medizinprodukt und ist nicht dafür gedacht, Krankheiten zu diagnostizieren, zu behandeln oder ihnen vorzubeugen. Wenn du dich unwohl fühlst, sprich mit einer Ärztin oder einem Arzt.

---

Alles Weitere steht im [englischen README](../../README.md).
