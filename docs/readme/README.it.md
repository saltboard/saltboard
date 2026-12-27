# Saltboard — i tuoi dati Garmin, belli da vedere, su Android

[Bahasa Indonesia](README.id.md) · [Deutsch](README.de.md) · [English](../../README.md) · [Español](README.es.md) · [Français](README.fr.md) · **Italiano** · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Português (Portugal)](README.pt-PT.md) · [Русский](README.ru.md) · [العربية](README.ar.md) · [සිංහල](README.si.md) · [தமிழ்](README.ta.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md)

Saltboard è un’app Android gratuita e open source che mostra i **tuoi** dati di Garmin Connect in modo più calmo e piacevole. È un progetto amatoriale, non ufficiale e non affiliato a Garmin.

> **Fase iniziale di sviluppo.** Finché la versione inizia con 0 (0.x), Saltboard può cambiare molto da una versione all’altra: funzioni, schermate e impostazioni possono spostarsi, cambiare o sparire. La 1.0.0 arriverà quando i commenti della comunità diranno che è pronta. Una versione con il suffisso `-beta` (per esempio `0.2.0-beta.1`) è un’anteprima della versione con quel numero.

## Perché Saltboard

- **I tuoi dati a colpo d’occhio**: **Oggi** mostra la tua giornata (passi, sonno, frequenza cardiaca, HRV, Body Battery, stress), **Tendenze** una settimana o un mese, **Attività** i tuoi sport con mappe, grafici e lap, e **Io** come vai nel corso dei mesi e degli anni, per esempio VO2 max e frequenza cardiaca a riposo confrontati con i tuoi valori abituali.
- **Privacy fin dall’inizio**: nessun account, nessun server di Saltboard, nessuna analisi dell’utilizzo, nessuna pubblicità. I tuoi dati restano sul tuo telefono.
- **La tua chiave**: Saltboard legge i tuoi dati direttamente dalla [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api) ufficiale di Garmin, con una chiave che hai solo tu.
- **Da affiancare a Garmin Connect**: legge soltanto e non scrive mai nel tuo account Garmin.
- **Diciotto lingue**: arabo, cinese (semplificato e tradizionale), coreano, francese, giapponese, indonesiano, inglese, italiano, olandese, polacco, portoghese (Brasile e Portogallo), russo, singalese, spagnolo, tamil e tedesco.

## Schermate

I dati sono inventati e non appartengono a nessuna persona reale. Le schermate mostrano l’app in inglese.

<table>
<tr>
<td align="center" valign="top" width="33%"><b>Oggi</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="Oggi: i passi verso l’obiettivo, l’attività del giorno, Body Battery, i minuti di intensità, le calorie e il sonno" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Tendenze</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="Tendenze, un mese: la media dei passi al giorno e un calendario che segna i giorni in cui l’obiettivo è stato raggiunto" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Attività</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="Attività: un elenco con una corsa, un’uscita in bici, una nuotata e altri sport, ciascuno con il suo colore" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>Un’attività</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="Un’attività: una sessione di wakesurf con le sue onde, il tempo sull’onda, la distanza e il percorso su una mappa" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Io</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="Io: il VO2 max nel corso degli anni, l’età di fitness e la frequenza cardiaca a riposo" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Immagine da condividere</b><br>
<a href="../screenshots/share-image.webp"><img alt="Immagine da condividere: una corsa con percorso, distanza, durata e passo sopra il disegno di una persona che corre in spiaggia al tramonto" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## Download

| Canale | Che cos’è | Download | Pagina della versione |
|---|---|---|---|
| **Stabile** | L’ultima versione pubblicata (una beta 0.x fino alla 1.0.0). Comincia da qui. | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [ultima versione](https://github.com/saltboard/saltboard/releases/latest) |
| **Nightly** | Creata una volta per notte se qualcosa è cambiato. Potrebbe non funzionare. | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [ultima nightly](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **Canary** | Creata di nuovo dopo ogni modifica. È quella con più probabilità di non funzionare. | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [canary](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **Requisiti**: un telefono con processore ARM a 64 bit e Android 12 o versioni successive. Saltboard non è su Google Play.
- **Cambiare canale**: tutti e tre sono firmati con la stessa chiave, quindi puoi passare dall’uno all’altro; Android installa solo una versione superiore sopra una inferiore. **Impostazioni → Aggiornamenti** può avvisarti delle nuove versioni del tuo canale (disattivato per impostazione predefinita).
- **Verificare un download**: le note di versione riportano l’SHA-256 dell’APK e l’impronta digitale del certificato di firma.

## Per iniziare

1. **Installa**: apri l’APK scaricato e consenti le installazioni da quella fonte. Play Protect potrebbe avvisarti di uno sviluppatore sconosciuto (_Altri dettagli → Installa comunque_).
2. **Crea la tua chiave Personal API**: accedi a Garmin Connect sul web e apri **Settings → Personal API Key** (<https://connect.garmin.com/app/settings/personalApiToken>); il pulsante **Crea una chiave** di Saltboard apre la stessa pagina. Tocca **Create Key**, leggi e accetta i termini della Personal API di Garmin e copia la chiave. Viene mostrata una sola volta.
3. **Accedi**: apri Saltboard, incolla la chiave e tocca **Accedi**. La chiave viene salvata cifrata sul tuo telefono.

### Regole per la tua chiave

Vengono dai termini e dalle domande frequenti della Personal API di Garmin:

- **Solo tua**: ogni persona ha bisogno della propria chiave, per l’accesso personale e non commerciale ai propri dati. Saltboard non contiene mai una chiave.
- **Non condividerla mai**: né con gli amici, né in una segnalazione, né in uno screenshot.
- **Scade**: dopo il periodo che scegli quando la crei (da 30 giorni a un anno). A quel punto creane una nuova e usa **Impostazioni → Sostituisci chiave**. Un periodo più breve limita i danni se qualcuno dovesse accedere al tuo telefono.
- **L’accesso può essere limitato**: Garmin può limitare o sospendere l’accesso. Per questo Saltboard salva i dati sul telefono e non carica mai di nuovo un giorno concluso.

## Da affiancare a Garmin Connect, non da usare al suo posto

L’app **Garmin Connect** ti serve ancora. È quella che sincronizza l’orologio e in cui gestisci dispositivi, impostazioni, obiettivi, allenamenti, piani e tutto ciò che è social. Saltboard **legge** soltanto i tuoi dati e li mostra in modo diverso; ogni attività ha un pulsante **Apri in Garmin Connect**.

**Non ufficiale.** Saltboard è un progetto indipendente. Non è affiliato a Garmin, né approvato o sponsorizzato da Garmin. Garmin, Garmin Connect, Body Battery e gli altri marchi Garmin sono marchi di Garmin Ltd. o delle sue società affiliate; Saltboard usa questi nomi solo per indicare da dove vengono i tuoi dati e non mostra alcun logo Garmin.

## Privacy

La tua chiave e i tuoi dati restano sul tuo telefono. Non c’è nessun server di Saltboard e nessuna analisi dell’utilizzo, e i tuoi dati non vengono mai condivisi, venduti o usati per addestrare modelli di IA. L’app comunica solo con Garmin (i tuoi dati), OpenFreeMap (le mappe) e GitHub (al massimo una volta al giorno: per sapere se è necessario un aggiornamento e, se attivi il controllo degli aggiornamenti, se è uscita una versione più recente). Se attivi la tua foto del profilo Garmin, viene caricata dal server indicato da Garmin. I dettagli sono nell’[informativa sulla privacy](../../PRIVACY.md) (in inglese).

## Creata con l’IA

Saltboard è creata con l’IA. Anche tutti i testi sono opera dell’IA: l’inglese è scritto con l’IA e le altre lingue, compresa questa pagina, sono tradotte dall’inglese con l’IA, senza la revisione di madrelingua. L’IA può commettere errori: nel codice, nei numeri e nei testi.

- **Una parola sbagliata**: segnalala nell’app (**Impostazioni → Lingua → Segnala un errore di traduzione**) o con il modulo per gli [errori di traduzione](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml).
- **Qualsiasi altra cosa che sembra sbagliata**: usa il modulo di [segnalazione dei bug](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml). Non allegare mai la tua chiave o i tuoi dati sulla salute.

## Non è un consiglio medico

Saltboard mostra gli andamenti del tuo dispositivo Garmin, non consigli medici. È pensata per il benessere generale, non è un dispositivo medico e non serve a diagnosticare, curare o prevenire alcuna malattia. Se non ti senti bene, parla con un medico.

---

Tutto il resto è nel [README in inglese](../../README.md).
