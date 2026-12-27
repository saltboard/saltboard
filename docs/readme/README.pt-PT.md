# Saltboard — os seus dados Garmin, lindos de ver, no Android

[Bahasa Indonesia](README.id.md) · [Deutsch](README.de.md) · [English](../../README.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · **Português (Portugal)** · [Русский](README.ru.md) · [العربية](README.ar.md) · [සිංහල](README.si.md) · [தமிழ்](README.ta.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md)

O Saltboard é uma app Android gratuita e de código aberto que mostra os **seus próprios** dados do Garmin Connect de uma forma mais calma e agradável. É um projeto feito por passatempo, não oficial e não afiliado à Garmin.

> **Início do desenvolvimento.** Enquanto a versão começar por 0 (0.x), o Saltboard pode mudar bastante de versão para versão: funcionalidades, ecrãs e definições podem mudar de sítio, ser alterados ou desaparecer. A versão 1.0.0 chega quando as opiniões da comunidade mostrarem que a app está pronta. Uma versão com o sufixo `-beta` (por exemplo, `0.2.0-beta.1`) é uma pré-visualização da versão com esse número.

## Porquê o Saltboard

- **Os seus dados num relance**: **Hoje** mostra o seu dia (passos, sono, frequência cardíaca, VFC, Body Battery, stress), **Tendências** mostra uma semana ou um mês, **Atividades** mostra os seus desportos com mapas, gráficos e voltas, e **Eu** mostra a sua evolução ao longo dos meses e dos anos, por exemplo o VO2 máximo e a frequência cardíaca em repouso comparados com os seus valores habituais.
- **Privacidade desde a conceção**: sem conta, sem servidor do Saltboard, sem monitorização da utilização, sem anúncios. Os seus dados ficam no seu telemóvel.
- **A sua própria chave**: o Saltboard lê os seus dados diretamente da [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api) oficial da Garmin, com uma chave que mais ninguém tem.
- **Um complemento do Garmin Connect**: a app só lê e nunca escreve nada na sua conta Garmin.
- **Dezoito idiomas**: alemão, árabe, chinês (simplificado e tradicional), cingalês, coreano, espanhol, francês, indonésio, inglês, italiano, japonês, neerlandês, polaco, português (Brasil e Portugal), russo e tâmil.

## Capturas de ecrã

Os dados são inventados e não pertencem a nenhuma pessoa real. As capturas mostram a app em inglês.

<table>
<tr>
<td align="center" valign="top" width="33%"><b>Hoje</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="Hoje: os passos em relação ao objetivo, a atividade do dia, Body Battery, os minutos de intensidade, as calorias e o sono" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Tendências</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="Tendências, um mês: a média de passos por dia e um calendário que assinala os dias em que o objetivo foi atingido" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Atividades</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="Atividades: uma lista com uma corrida, um passeio de bicicleta, uma sessão de natação e outros desportos, cada um com a sua cor" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>Uma atividade</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="Uma atividade: uma sessão de wakesurf com as ondas, o tempo na onda, a distância e o percurso no mapa" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Eu</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="Eu: o VO2 máximo ao longo dos anos, a idade de condição física e a frequência cardíaca em repouso" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Imagem para partilhar</b><br>
<a href="../screenshots/share-image.webp"><img alt="Imagem para partilhar: uma corrida com percurso, distância, duração e ritmo sobre o desenho de uma pessoa a correr na praia ao pôr do sol" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## Transferir

| Canal | O que é | Transferência | Página da versão |
|---|---|---|---|
| **Estável** | A versão publicada mais recente (uma beta 0.x até à 1.0.0). Comece por aqui. | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [versão mais recente](https://github.com/saltboard/saltboard/releases/latest) |
| **Nightly** | Gerada uma vez por noite quando algo mudou. Pode ter falhas. | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [nightly mais recente](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **Canary** | Gerada de novo após cada alteração. É a mais sujeita a falhas. | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [canary](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **Requisitos**: um telemóvel ARM de 64 bits com Android 12 ou posterior. O Saltboard não está no Google Play.
- **Mudar de canal**: os três são assinados com a mesma chave, por isso pode mudar de um para outro; o Android só instala uma versão superior por cima de uma inferior. **Definições → Atualizações** pode avisar de novas versões do seu canal (desativado por predefinição).
- **Verificar o ficheiro transferido**: as notas da versão indicam o SHA-256 do APK e a impressão digital do certificado de assinatura.

## Primeiros passos

1. **Instale**: abra o APK transferido e permita instalações dessa origem. O Play Protect pode alertar para um programador desconhecido (_Mais detalhes → Instalar mesmo assim_).
2. **Crie a sua chave da Personal API**: inicie sessão no Garmin Connect na Web e abra **Settings → Personal API Key** (<https://connect.garmin.com/app/settings/personalApiToken>); o botão **Criar uma chave** do Saltboard abre a mesma página. Toque em **Create Key**, leia e aceite os termos da Personal API da Garmin e copie a chave. Só é mostrada uma vez.
3. **Inicie sessão**: abra o Saltboard, cole a chave e toque em **Iniciar sessão**. A chave é guardada de forma encriptada no seu telemóvel.

### Regras para a sua chave

Provêm dos termos e das perguntas frequentes da Personal API da Garmin:

- **Só sua**: cada utilizador precisa da sua própria chave, para acesso pessoal e não comercial aos seus próprios dados. O Saltboard nunca inclui uma chave.
- **Nunca a partilhe**: nem com amigos, nem na comunicação de um problema, nem numa captura de ecrã.
- **Expira**: após o período que escolher ao criá-la (de 30 dias a um ano). Crie então uma nova e use **Definições → Substituir chave**. Um período mais curto limita os danos se o seu telemóvel for um dia comprometido.
- **O acesso pode ser limitado**: a Garmin pode limitar ou suspender o acesso. Por isso, o Saltboard guarda os dados no telemóvel e nunca volta a carregar um dia terminado.

## Um complemento do Garmin Connect, não um substituto

Continua a precisar da app **Garmin Connect**. É ela que sincroniza o relógio e é nela que gere dispositivos, definições, objetivos, treinos, planos de treino e tudo o que é social. O Saltboard só **lê** os seus dados e mostra-os de outra forma; cada atividade tem um botão **Abrir no Garmin Connect**.

**Não oficial.** O Saltboard é um projeto independente. Não é afiliado à Garmin nem aprovado ou patrocinado por ela. Garmin, Garmin Connect, Body Battery e outras marcas da Garmin são marcas comerciais da Garmin Ltd. ou das suas subsidiárias; o Saltboard usa estes nomes apenas para indicar de onde vêm os seus dados e não mostra nenhum logótipo da Garmin.

## Privacidade

A sua chave e os seus dados ficam no seu telemóvel. Não há servidor do Saltboard nem monitorização da utilização, e os seus dados nunca são partilhados, vendidos nem usados para treinar modelos de IA. A app só comunica com a Garmin (os seus dados), o OpenFreeMap (mapas) e o GitHub (no máximo uma vez por dia: para saber se uma atualização é obrigatória e, se ativar a verificação de atualizações, se há uma versão mais recente). Se ativar a sua foto de perfil do Garmin, esta é carregada a partir do servidor indicado pela Garmin. Os detalhes estão na [política de privacidade](../../PRIVACY.md) (em inglês).

## Feito com IA

O Saltboard é feito com IA. Todos os textos são também feitos por IA: o inglês é escrito com IA e os outros idiomas, incluindo esta página, são traduzidos do inglês por IA, sem revisão de falantes nativos. A IA pode cometer erros: no código, nos números e nos textos.

- **Uma palavra errada**: comunique-a na app (**Definições → Idioma → Comunicar um erro de tradução**) ou através do formulário de [erro de tradução](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml).
- **Qualquer outra coisa que pareça errada**: use o formulário de [comunicação de erros](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml). Nunca anexe a sua chave nem os seus dados de saúde.

## Não é aconselhamento médico

O Saltboard mostra tendências do seu dispositivo Garmin, não aconselhamento médico. Destina-se ao bem-estar geral, não é um dispositivo médico e não serve para diagnosticar, tratar ou prevenir qualquer doença. Se não se sentir bem, fale com um médico.

---

Tudo o resto está no [README em inglês](../../README.md).
