# Saltboard — je Garmin-gegevens, mooi in beeld, op Android

[Bahasa Indonesia](README.id.md) · [Deutsch](README.de.md) · [English](../../README.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · **Nederlands** · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Português (Portugal)](README.pt-PT.md) · [Русский](README.ru.md) · [العربية](README.ar.md) · [සිංහල](README.si.md) · [தமிழ்](README.ta.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md)

Saltboard is een gratis opensource-app voor Android die **je eigen** gegevens uit Garmin Connect rustiger en vriendelijker laat zien. Het is een hobbyproject, onofficieel en niet verbonden aan Garmin.

> **Vroege ontwikkeling.** Zolang de versie met 0 begint (0.x), kan Saltboard tussen versies veel veranderen: functies, schermen en instellingen kunnen verhuizen, veranderen of verdwijnen. 1.0.0 komt er als uit de reacties van gebruikers blijkt dat de app er klaar voor is. Een versie met het achtervoegsel `-beta` (bijvoorbeeld `0.2.0-beta.1`) is een voorproefje van de versie met dat nummer.

## Waarom Saltboard

- **Je gegevens in één oogopslag**: **Vandaag** toont je dag (stappen, slaap, hartslag, HRV, Body Battery, stress), **Trends** een week of een maand, **Activiteiten** je sporten met kaarten, grafieken en ronden, en **Ik** hoe het door de maanden en jaren heen met je gaat, bijvoorbeeld VO2 max en hartslag in rust vergeleken met je eigen gebruikelijke waarden.
- **Privacy als uitgangspunt**: geen account, geen Saltboard-server, geen gebruiksanalyse, geen advertenties. Je gegevens blijven op je telefoon.
- **Je eigen sleutel**: Saltboard leest je gegevens rechtstreeks uit Garmins officiële [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api), met een sleutel die alleen jij hebt.
- **Een aanvulling op Garmin Connect**: de app leest alleen en schrijft nooit iets naar je Garmin-account.
- **Achttien talen**: Arabisch, Chinees (vereenvoudigd en traditioneel), Duits, Engels, Frans, Indonesisch, Italiaans, Japans, Koreaans, Nederlands, Pools, Portugees (Brazilië en Portugal), Russisch, Singalees, Spaans en Tamil.

## Schermafbeeldingen

De gegevens zijn verzonnen en horen bij geen enkel echt persoon. De schermafbeeldingen tonen de app in het Engels.

<table>
<tr>
<td align="center" valign="top" width="33%"><b>Vandaag</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="Vandaag: stappen richting het doel, de activiteit van de dag, Body Battery, intensiteitsminuten, calorieën en slaap" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Trends</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="Trends, een maand: het gemiddelde aantal stappen per dag en een kalender die de dagen markeert waarop het doel is gehaald" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Activiteiten</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="Activiteiten: een lijst met een hardlooprondje, een fietsrit, een zwemsessie en andere sporten, elk met een eigen kleur" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>Een activiteit</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="Een activiteit: een wakesurfsessie met de golven, de tijd op de golf, de afstand en de route op een kaart" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Ik</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="Ik: VO2 max door de jaren heen, fitnessleeftijd en hartslag in rust" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Afbeelding om te delen</b><br>
<a href="../screenshots/share-image.webp"><img alt="Afbeelding om te delen: een hardlooprondje met route, afstand, duur en tempo boven een tekening van iemand die bij zonsondergang op het strand loopt" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## Downloaden

| Kanaal | Wat het is | Download | Versiepagina |
|---|---|---|---|
| **Stabiel** | De nieuwste uitgebrachte versie (tot 1.0.0 een 0.x-bèta). Begin hier. | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [nieuwste versie](https://github.com/saltboard/saltboard/releases/latest) |
| **Nightly** | Eén keer per nacht gebouwd als er iets is veranderd. Kan fouten bevatten. | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [nieuwste nightly](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **Canary** | Na elke wijziging opnieuw gebouwd. De grootste kans op fouten. | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [canary](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **Vereisten**: een telefoon met een 64-bits ARM-processor en Android 12 of nieuwer. Saltboard staat niet in Google Play.
- **Van kanaal wisselen**: alle drie zijn met dezelfde sleutel ondertekend, dus je kunt ertussen wisselen; Android installeert alleen een hogere versie over een lagere. **Instellingen → Updates** kan je nieuwe versies van je kanaal melden (standaard uit).
- **Een download controleren**: in de release-opmerkingen staan de SHA-256 van de APK en de vingerafdruk van het ondertekeningscertificaat.

## Aan de slag

1. **Installeren**: open de gedownloade APK en sta installaties uit die bron toe. Play Protect waarschuwt misschien voor een onbekende ontwikkelaar (_Meer details → Toch installeren_).
2. **Je Personal API-sleutel maken**: log op het web in bij Garmin Connect en open **Settings → Personal API Key** (<https://connect.garmin.com/app/settings/personalApiToken>); de knop **Sleutel maken** in Saltboard opent dezelfde pagina. Tik op **Create Key**, lees en accepteer Garmins voorwaarden voor de Personal API en kopieer de sleutel. Die wordt maar één keer getoond.
3. **Inloggen**: open Saltboard, plak de sleutel en tik op **Inloggen**. De sleutel wordt versleuteld op je telefoon opgeslagen.

### Regels voor je sleutel

Ze komen uit Garmins voorwaarden en veelgestelde vragen over de Personal API:

- **Alleen voor jou**: elke gebruiker heeft een eigen sleutel nodig, voor persoonlijke, niet-commerciële toegang tot de eigen gegevens. Saltboard bevat nooit een sleutel.
- **Deel hem nooit**: niet met vrienden, niet in een melding, niet in een schermafbeelding.
- **Hij verloopt**: na de periode die je bij het maken kiest (30 dagen tot een jaar). Maak dan een nieuwe en gebruik **Instellingen → Sleutel vervangen**. Een kortere periode beperkt de schade als iemand ooit toegang tot je telefoon krijgt.
- **De toegang kan worden beperkt**: Garmin kan de toegang beperken of opschorten. Daarom bewaart Saltboard gegevens op de telefoon en laadt de app een afgeronde dag nooit opnieuw.

## Een aanvulling op Garmin Connect, geen vervanging

Je hebt de app **Garmin Connect** nog steeds nodig. Die synchroniseert je horloge, en daar beheer je apparaten, instellingen, doelen, trainingen, trainingsplannen en alles wat sociaal is. Saltboard **leest** je gegevens alleen en laat ze anders zien; elke activiteit heeft een knop **Openen in Garmin Connect**.

**Onofficieel.** Saltboard is een onafhankelijk project. Het is niet verbonden aan, goedgekeurd door of gesponsord door Garmin. Garmin, Garmin Connect, Body Battery en andere Garmin-merken zijn handelsmerken van Garmin Ltd. of haar dochterondernemingen; Saltboard gebruikt deze namen alleen om aan te geven waar je gegevens vandaan komen en toont geen Garmin-logo.

## Privacy

Je sleutel en je gegevens blijven op je telefoon. Er is geen Saltboard-server en geen gebruiksanalyse, en je gegevens worden nooit gedeeld, verkocht of gebruikt om AI-modellen te trainen. De app maakt alleen verbinding met Garmin (je gegevens), OpenFreeMap (kaarten) en GitHub (hoogstens één keer per dag: of een update nodig is en, als je de updatecontrole aanzet, of er een nieuwere versie is). Als je je Garmin-profielfoto aanzet, wordt die geladen van de server die Garmin ervoor opgeeft. De details staan in het [privacybeleid](../../PRIVACY.md) (in het Engels).

## Gemaakt met AI

Saltboard wordt met AI gemaakt. Ook alle teksten komen van AI: het Engels is met AI geschreven en de andere talen, ook deze pagina, zijn er met AI uit vertaald, zonder controle door moedertaalsprekers. AI kan fouten maken: in de code, in de getallen en in de teksten.

- **Een verkeerd woord**: meld het in de app (**Instellingen → Taal → Vertaalfout melden**) of met het formulier voor [vertaalfouten](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml).
- **Iets anders dat niet klopt**: gebruik het formulier voor [bugmeldingen](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml). Voeg nooit je sleutel of je gezondheidsgegevens toe.

## Geen medisch advies

Saltboard toont trends van je Garmin-apparaat, geen medisch advies. De app is bedoeld voor algemeen welzijn, is geen medisch hulpmiddel en is niet bedoeld om aandoeningen vast te stellen, te behandelen of te voorkomen. Voel je je niet goed, neem dan contact op met een arts.

---

Al het andere staat in de [Engelse README](../../README.md).
