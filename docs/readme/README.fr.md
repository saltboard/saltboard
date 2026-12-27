# Saltboard — vos données Garmin, en beauté, sur Android

[Bahasa Indonesia](README.id.md) · [Deutsch](README.de.md) · [English](../../README.md) · [Español](README.es.md) · **Français** · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Português (Portugal)](README.pt-PT.md) · [Русский](README.ru.md) · [العربية](README.ar.md) · [සිංහල](README.si.md) · [தமிழ்](README.ta.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md)

Saltboard est une app Android gratuite et open source qui affiche **vos propres** données Garmin Connect de façon plus calme et plus agréable. C’est un projet personnel, non officiel et non affilié à Garmin.

> **Début du développement.** Tant que la version commence par 0 (0.x), Saltboard peut beaucoup changer d’une version à l’autre : des fonctionnalités, des écrans et des réglages peuvent être déplacés, modifiés ou supprimés. La version 1.0.0 sortira quand les retours de la communauté montreront que l’app est prête. Une version avec le suffixe `-beta` (par exemple `0.2.0-beta.1`) est un aperçu de la version portant ce numéro.

## Pourquoi Saltboard

- **Vos données en un coup d’œil** : **Aujourd’hui** montre votre journée (pas, sommeil, fréquence cardiaque, VFC, Body Battery, stress), **Tendances** une semaine ou un mois, **Activités** vos sports avec cartes, graphiques et circuits, et **Moi** votre évolution au fil des mois et des années, par exemple la VO2 max. et la fréquence cardiaque au repos comparées à vos valeurs habituelles.
- **Confidentialité dès la conception** : pas de compte, pas de serveur Saltboard, pas d’analyses, pas de publicité. Vos données restent sur votre téléphone.
- **Votre propre clé** : Saltboard lit vos données directement depuis la [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api) officielle de Garmin, avec une clé que personne d’autre ne possède.
- **Un compagnon de Garmin Connect** : l’app ne fait que lire et n’écrit jamais dans votre compte Garmin.
- **Dix-huit langues** : allemand, anglais, arabe, chinois (simplifié et traditionnel), coréen, espagnol, français, indonésien, italien, japonais, néerlandais, polonais, portugais (Brésil et Portugal), russe, singhalais et tamoul.

## Captures d’écran

Les données sont inventées et n’appartiennent à aucune personne réelle. Les captures montrent l’app en anglais.

<table>
<tr>
<td align="center" valign="top" width="33%"><b>Aujourd’hui</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="Aujourd’hui : les pas par rapport à l’objectif, l’activité du jour, Body Battery, les minutes intensives, les calories et le sommeil" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Tendances</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="Tendances, un mois : la moyenne de pas par jour et un calendrier qui signale les jours où l’objectif est atteint" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Activités</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="Activités : une liste avec une course, une sortie à vélo, une séance de natation et d’autres sports, chacun dans sa couleur" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>Une activité</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="Une activité : une session de wakesurf avec ses vagues, le temps sur la vague, la distance et le tracé sur une carte" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Moi</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="Moi : la VO2 max. au fil des années, l’âge physique et la fréquence cardiaque au repos" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Image à partager</b><br>
<a href="../screenshots/share-image.webp"><img alt="Image à partager : une course avec son tracé, sa distance, sa durée et son allure, au-dessus du dessin d’une personne qui court sur une plage au coucher du soleil" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## Téléchargement

| Canal | Contenu | Téléchargement | Page de la version |
|---|---|---|---|
| **Stable** | La dernière version publiée (une bêta 0.x jusqu’à la 1.0.0). Commencez par celle-ci. | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [dernière version](https://github.com/saltboard/saltboard/releases/latest) |
| **Nightly** | Créée une fois par nuit si quelque chose a changé. Peut mal fonctionner. | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [dernière nightly](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **Canary** | Recréée après chaque modification. C’est là que les problèmes sont les plus probables. | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [canary](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **Configuration requise** : un téléphone ARM 64 bits sous Android 12 ou version ultérieure. Saltboard n’est pas sur Google Play.
- **Changer de canal** : les trois sont signés avec la même clé, vous pouvez donc passer de l’un à l’autre ; Android n’installe qu’une version supérieure par-dessus une version inférieure. **Paramètres → Mises à jour** peut vous signaler les nouvelles versions de votre canal (désactivé par défaut).
- **Vérifier le téléchargement** : les notes de version indiquent le SHA-256 de l’APK et l’empreinte du certificat de signature.

## Premiers pas

1. **Installez l’app** : ouvrez l’APK téléchargé et autorisez les installations depuis cette source. Play Protect peut signaler un développeur inconnu (_Plus de détails → Installer quand même_).
2. **Créez votre clé Personal API** : connectez-vous à Garmin Connect sur le Web et ouvrez **Settings → Personal API Key** (<https://connect.garmin.com/app/settings/personalApiToken>) ; le bouton **Créer une clé** de Saltboard ouvre la même page. Touchez **Create Key**, lisez et acceptez les conditions de la Personal API de Garmin, puis copiez la clé. Elle n’est affichée qu’une seule fois.
3. **Connectez-vous** : ouvrez Saltboard, collez la clé et touchez **Se connecter**. La clé est enregistrée sous forme chiffrée sur votre téléphone.

### Règles pour votre clé

Elles viennent des conditions et de la FAQ de la Personal API de Garmin :

- **Rien qu’à vous** : chaque utilisateur a besoin de sa propre clé, pour un accès personnel et non commercial à ses propres données. Saltboard n’est jamais fourni avec une clé.
- **Ne la partagez jamais** : ni avec des amis, ni dans un signalement, ni sur une capture d’écran.
- **Elle expire** : au bout de la durée choisie lors de sa création (de 30 jours à un an). Créez-en alors une nouvelle et utilisez **Paramètres → Remplacer la clé**. Une durée plus courte limite les dégâts si votre téléphone est un jour compromis.
- **L’accès peut être limité** : Garmin peut limiter ou suspendre l’accès. C’est pourquoi Saltboard enregistre les données sur le téléphone et ne recharge jamais une journée terminée.

## Un compagnon de Garmin Connect, pas un remplaçant

Vous avez toujours besoin de l’app **Garmin Connect**. C’est elle qui synchronise votre montre, et c’est là que vous gérez vos appareils, vos réglages, vos objectifs, vos entraînements, votre coaching et tout l’aspect social. Saltboard ne fait que **lire** vos données et les montre autrement ; chaque activité a un bouton **Ouvrir dans Garmin Connect**.

**Non officielle.** Saltboard est un projet indépendant. Il n’est ni affilié à Garmin, ni approuvé, ni sponsorisé par Garmin. Garmin, Garmin Connect, Body Battery et les autres marques Garmin sont des marques de Garmin Ltd. ou de ses filiales ; Saltboard n’utilise ces noms que pour indiquer d’où viennent vos données et n’affiche aucun logo Garmin.

## Confidentialité

Votre clé et vos données restent sur votre téléphone. Il n’y a ni serveur Saltboard ni analyses, et vos données ne sont jamais partagées, vendues ni utilisées pour entraîner des modèles d’IA. L’app ne communique qu’avec Garmin (vos données), OpenFreeMap (les cartes) et GitHub (au plus une fois par jour : pour savoir si une mise à jour est requise et, si vous activez la vérification des mises à jour, si une version plus récente est disponible). Si vous activez votre photo de profil Garmin, elle est chargée depuis le serveur indiqué par Garmin. Les détails se trouvent dans la [politique de confidentialité](../../PRIVACY.md) (en anglais).

## Conçu avec l’IA

Saltboard est conçu avec l’IA. Tous les textes viennent aussi de l’IA : l’anglais est écrit avec l’IA, et les autres langues, cette page comprise, sont traduites de l’anglais par IA, sans relecture par des locuteurs natifs. L’IA peut faire des erreurs : dans le code, dans les chiffres et dans les textes.

- **Un mot incorrect** : signalez-le dans l’app (**Paramètres → Langue → Signaler une erreur de traduction**) ou avec le formulaire d’[erreur de traduction](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml).
- **Autre chose vous semble faux** : utilisez le formulaire de [signalement de bug](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml). Ne joignez jamais votre clé ni vos données de santé.

## Pas un avis médical

Saltboard affiche les tendances de votre appareil Garmin, pas un avis médical. L’app est destinée au bien-être général ; ce n’est pas un dispositif médical et elle ne sert ni à diagnostiquer, ni à traiter, ni à prévenir une maladie. Si vous ne vous sentez pas bien, consultez un médecin.

---

Tout le reste se trouve dans le [README en anglais](../../README.md).
