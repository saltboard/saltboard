# Saltboard — tus datos de Garmin, con estilo, en Android

[Bahasa Indonesia](README.id.md) · [Deutsch](README.de.md) · [English](../../README.md) · **Español** · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Português (Portugal)](README.pt-PT.md) · [Русский](README.ru.md) · [العربية](README.ar.md) · [සිංහල](README.si.md) · [தமிழ்](README.ta.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md)

Saltboard es una app para Android gratuita y de código abierto que muestra **tus propios** datos de Garmin Connect de una forma más tranquila y agradable. Es un proyecto personal hecho por afición, no oficial y sin afiliación con Garmin.

> **Fase temprana de desarrollo.** Mientras la versión empiece por 0 (0.x), Saltboard puede cambiar mucho de una versión a otra: las funciones, las pantallas y los ajustes pueden cambiar de sitio, modificarse o desaparecer. La 1.0.0 llegará cuando los comentarios de la comunidad indiquen que está lista. Una versión con el sufijo `-beta` (por ejemplo, `0.2.0-beta.1`) es un avance de la versión con ese número.

## Por qué Saltboard

- **Tus datos de un vistazo**: **Hoy** muestra tu día (pasos, sueño, frecuencia cardiaca, VFC, Body Battery, estrés); **Tendencias**, una semana o un mes; **Actividades**, tus deportes con mapas, gráficos y vueltas; y **Yo**, cómo te va a lo largo de los meses y los años, por ejemplo el VO2 máx. y la frecuencia cardiaca en reposo comparados con tus valores habituales.
- **Privacidad desde el diseño**: sin cuenta, sin servidor de Saltboard, sin analíticas, sin anuncios. Tus datos se quedan en tu teléfono.
- **Tu propia clave**: Saltboard lee tus datos directamente de la [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api) oficial de Garmin con una clave que solo tienes tú.
- **Un complemento de Garmin Connect**: solo lee y nunca escribe en tu cuenta de Garmin.
- **Dieciocho idiomas**: alemán, árabe, chino (simplificado y tradicional), cingalés, coreano, español, francés, indonesio, inglés, italiano, japonés, neerlandés, polaco, portugués (Brasil y Portugal), ruso y tamil.

## Capturas de pantalla

Los datos son inventados y no pertenecen a ninguna persona real. Las capturas muestran la app en inglés.

<table>
<tr>
<td align="center" valign="top" width="33%"><b>Hoy</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="Hoy: los pasos respecto al objetivo, la actividad del día, Body Battery, los minutos de intensidad, las calorías y el sueño" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Tendencias</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="Tendencias, un mes: la media de pasos al día y un calendario que marca los días en que se cumplió el objetivo" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Actividades</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="Actividades: una lista con una carrera, una salida en bici, una sesión de natación y otros deportes, cada uno con su color" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>Una actividad</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="Una actividad: una sesión de wakesurf con sus olas, el tiempo en la ola, la distancia y el recorrido en un mapa" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Yo</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="Yo: el VO2 máx. a lo largo de los años, la edad física y la frecuencia cardiaca en reposo" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Imagen para compartir</b><br>
<a href="../screenshots/share-image.webp"><img alt="Imagen para compartir: una carrera con su recorrido, distancia, duración y ritmo sobre el dibujo de una persona que corre por la playa al atardecer" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## Descarga

| Canal | Qué es | Descarga | Página de la versión |
|---|---|---|---|
| **Estable** | La última versión publicada (una beta 0.x hasta la 1.0.0). Empieza por aquí. | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [última versión](https://github.com/saltboard/saltboard/releases/latest) |
| **Nightly** | Se genera una vez por noche si algo ha cambiado. Puede fallar. | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [última nightly](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **Canary** | Se genera después de cada cambio. Es la que más puede fallar. | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [canary](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **Requisitos**: un teléfono ARM de 64 bits con Android 12 o posterior. Saltboard no está en Google Play.
- **Cambiar de canal**: los tres están firmados con la misma clave, así que puedes pasar de uno a otro; Android solo instala una versión superior sobre una inferior. **Ajustes → Actualizaciones** puede avisarte de las novedades de tu canal (desactivado de forma predeterminada).
- **Comprobar la descarga**: las notas de la versión incluyen el SHA-256 del APK y la huella digital del certificado de firma.

## Primeros pasos

1. **Instala la app**: abre el APK descargado y permite las instalaciones desde esa fuente. Play Protect puede avisar de que el desarrollador es desconocido (_Más detalles → Instalar de todas formas_).
2. **Crea tu clave de Personal API**: inicia sesión en Garmin Connect en la web y abre **Settings → Personal API Key** (<https://connect.garmin.com/app/settings/personalApiToken>); el botón **Crear una clave** de Saltboard abre la misma página. Toca **Create Key**, lee y acepta las condiciones de la Personal API de Garmin y copia la clave. Solo se muestra una vez.
3. **Inicia sesión**: abre Saltboard, pega la clave y toca **Iniciar sesión**. La clave se guarda cifrada en tu teléfono.

### Reglas para tu clave

Proceden de las condiciones y las preguntas frecuentes de la Personal API de Garmin:

- **Solo tuya**: cada persona necesita su propia clave, para el acceso personal y no comercial a sus propios datos. Saltboard nunca incluye una clave.
- **No la compartas nunca**: ni con amigos, ni en una incidencia, ni en una captura de pantalla.
- **Caduca**: al terminar el plazo que elijas al crearla (de 30 días a un año). Crea entonces una nueva y usa **Ajustes → Cambiar clave**. Un plazo más corto limita los daños si alguien llega a acceder a tu teléfono.
- **El acceso puede limitarse**: Garmin puede limitar o suspender el acceso. Por eso Saltboard guarda los datos en el teléfono y nunca vuelve a cargar un día terminado.

## Un complemento de Garmin Connect, no un sustituto

Sigues necesitando la app **Garmin Connect**. Es la que sincroniza tu reloj y donde gestionas los dispositivos, los ajustes, los objetivos, los entrenamientos, los planes y todo lo social. Saltboard solo **lee** tus datos y los muestra de otra manera; cada actividad tiene un botón **Abrir en Garmin Connect**.

**No oficial.** Saltboard es un proyecto independiente. No está afiliado a Garmin ni cuenta con su respaldo o patrocinio. Garmin, Garmin Connect, Body Battery y otras marcas de Garmin son marcas comerciales de Garmin Ltd. o sus filiales; Saltboard usa estos nombres solo para indicar de dónde vienen tus datos y no muestra ningún logotipo de Garmin.

## Privacidad

Tu clave y tus datos se quedan en tu teléfono. No hay servidor de Saltboard ni analíticas, y tus datos nunca se comparten, se venden ni se usan para entrenar modelos de IA. La app solo se conecta con Garmin (tus datos), OpenFreeMap (mapas) y GitHub (como máximo una vez al día: para saber si hay una actualización obligatoria y, si activas la comprobación de actualizaciones, si hay una versión más reciente). Si activas tu foto de perfil de Garmin, se carga desde el servidor que indica Garmin. Los detalles están en la [política de privacidad](../../PRIVACY.md) (en inglés).

## Creado con IA

Saltboard se crea con IA. Todos los textos también son obra de la IA: el inglés está escrito con IA y los demás idiomas, incluida esta página, están traducidos del inglés con IA, sin revisión de hablantes nativos. La IA puede cometer errores: en el código, en los números y en los textos.

- **Una palabra incorrecta**: avisa desde la app (**Ajustes → Idioma → Informar de un error de traducción**) o con el formulario de [errores de traducción](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml).
- **Cualquier otra cosa que parezca estar mal**: usa el formulario de [informe de errores](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml). No adjuntes nunca tu clave ni tus datos de salud.

## No es consejo médico

Saltboard muestra tendencias de tu dispositivo Garmin, no consejo médico. Está pensada para el bienestar general, no es un dispositivo médico y no sirve para diagnosticar, tratar ni prevenir ninguna enfermedad. Si no te encuentras bien, consulta a un médico.

---

Todo lo demás está en el [README en inglés](../../README.md).
