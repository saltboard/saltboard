# Saltboard — seus dados Garmin, lindos de ver, no Android

[Bahasa Indonesia](README.id.md) · [Deutsch](README.de.md) · [English](../../README.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · **Português (Brasil)** · [Português (Portugal)](README.pt-PT.md) · [Русский](README.ru.md) · [العربية](README.ar.md) · [සිංහල](README.si.md) · [தமிழ்](README.ta.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md)

O Saltboard é um app Android gratuito e de código aberto que mostra os **seus próprios** dados do Garmin Connect de um jeito mais tranquilo e agradável. É um projeto feito por hobby, não oficial e não afiliado à Garmin.

> **Início do desenvolvimento.** Enquanto a versão começar com 0 (0.x), o Saltboard pode mudar bastante de uma versão para outra: recursos, telas e configurações podem mudar de lugar, ser alterados ou desaparecer. A versão 1.0.0 chega quando o retorno da comunidade mostrar que o app está pronto. Uma versão com o sufixo `-beta` (por exemplo, `0.2.0-beta.1`) é uma prévia da versão com esse número.

## Por que o Saltboard

- **Seus dados em um relance**: **Hoje** mostra o seu dia (passos, sono, frequência cardíaca, VFC, Body Battery, estresse), **Tendências** mostra uma semana ou um mês, **Atividades** mostra seus esportes com mapas, gráficos e voltas, e **Eu** mostra como você está ao longo dos meses e anos, por exemplo o VO2 máximo e a frequência cardíaca em repouso comparados com os seus valores habituais.
- **Privacidade desde o início**: sem conta, sem servidor do Saltboard, sem rastreamento de uso, sem anúncios. Seus dados ficam no seu celular.
- **Sua própria chave**: o Saltboard lê seus dados diretamente da [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api) oficial da Garmin, com uma chave que só você tem.
- **Um complemento do Garmin Connect**: o app só lê e nunca grava nada na sua conta Garmin.
- **Dezoito idiomas**: alemão, árabe, chinês (simplificado e tradicional), cingalês, coreano, espanhol, francês, holandês, indonésio, inglês, italiano, japonês, polonês, português (Brasil e Portugal), russo e tâmil.

## Capturas de tela

Os dados são inventados e não pertencem a nenhuma pessoa real. As capturas mostram o app em inglês.

<table>
<tr>
<td align="center" valign="top" width="33%"><b>Hoje</b><br>
<a href="../screenshots/today-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/today-dark.webp"><img alt="Hoje: os passos em relação à meta, a atividade do dia, Body Battery, os minutos de intensidade, as calorias e o sono" src="../screenshots/today-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Tendências</b><br>
<a href="../screenshots/trends-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/trends-dark.webp"><img alt="Tendências, um mês: a média de passos por dia e um calendário que marca os dias em que a meta foi atingida" src="../screenshots/trends-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Atividades</b><br>
<a href="../screenshots/activities-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activities-dark.webp"><img alt="Atividades: uma lista com uma corrida, um pedal, um treino de natação e outros esportes, cada um com a sua cor" src="../screenshots/activities-light.webp"></picture></a>
</td>
</tr>
<tr>
<td align="center" valign="top" width="33%"><b>Uma atividade</b><br>
<a href="../screenshots/activity-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/activity-dark.webp"><img alt="Uma atividade: uma sessão de wakesurf com as ondas, o tempo na onda, a distância e o trajeto no mapa" src="../screenshots/activity-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Eu</b><br>
<a href="../screenshots/me-light.webp"><picture><source media="(prefers-color-scheme: dark)" srcset="../screenshots/me-dark.webp"><img alt="Eu: o VO2 máximo ao longo dos anos, a idade de condicionamento físico e a frequência cardíaca em repouso" src="../screenshots/me-light.webp"></picture></a>
</td>
<td align="center" valign="top" width="33%"><b>Imagem para compar&shy;tilhar</b><br>
<a href="../screenshots/share-image.webp"><img alt="Imagem para compartilhar: uma corrida com trajeto, distância, duração e ritmo sobre o desenho de uma pessoa correndo na praia ao pôr do sol" src="../screenshots/share-image.webp"></a>
</td>
</tr>
</table>

## Download

| Canal | O que é | Download | Página da versão |
|---|---|---|---|
| **Estável** | A versão publicada mais recente (uma beta 0.x até a 1.0.0). Comece por aqui. | [Saltboard.apk](https://github.com/saltboard/saltboard/releases/latest/download/Saltboard.apk) | [versão mais recente](https://github.com/saltboard/saltboard/releases/latest) |
| **Nightly** | Gerada uma vez por noite quando algo mudou. Pode ter falhas. | [Saltboard-nightly.apk](https://github.com/saltboard/saltboard/releases/download/nightly-latest/Saltboard-nightly.apk) | [nightly mais recente](https://github.com/saltboard/saltboard/releases/tag/nightly-latest) |
| **Canary** | Gerada de novo depois de cada mudança. É a mais sujeita a falhas. | [Saltboard-canary.apk](https://github.com/saltboard/saltboard/releases/download/canary/Saltboard-canary.apk) | [canary](https://github.com/saltboard/saltboard/releases/tag/canary) |

- **Requisitos**: um celular ARM de 64 bits com Android 12 ou mais recente. O Saltboard não está no Google Play.
- **Trocar de canal**: os três são assinados com a mesma chave, então você pode trocar de um para outro; o Android só instala uma versão mais alta por cima de uma mais baixa. **Configurações → Atualizações** pode avisar sobre novas versões do seu canal (desativado por padrão).
- **Verificar o download**: as notas da versão trazem o SHA-256 do APK e a impressão digital do certificado de assinatura.

## Primeiros passos

1. **Instale**: abra o APK baixado e permita instalações dessa fonte. O Play Protect pode avisar sobre um desenvolvedor desconhecido (_Mais detalhes → Instalar mesmo assim_).
2. **Crie sua chave da Personal API**: entre no Garmin Connect pela web e abra **Settings → Personal API Key** (<https://connect.garmin.com/app/settings/personalApiToken>); o botão **Criar uma chave** do Saltboard abre a mesma página. Toque em **Create Key**, leia e aceite os termos da Personal API da Garmin e copie a chave. Ela é mostrada só uma vez.
3. **Entre**: abra o Saltboard, cole a chave e toque em **Entrar**. A chave fica guardada de forma criptografada no seu celular.

### Regras para a sua chave

Elas vêm dos termos e das perguntas frequentes da Personal API da Garmin:

- **Só sua**: cada pessoa precisa da própria chave, para acesso pessoal e não comercial aos próprios dados. O Saltboard nunca vem com uma chave.
- **Nunca compartilhe**: nem com amigos, nem em um relato de problema, nem em uma captura de tela.
- **Ela expira**: depois do período que você escolhe ao criá-la (de 30 dias a um ano). Crie então uma nova e use **Configurações → Substituir chave**. Um período menor limita os danos se o seu celular for comprometido um dia.
- **O acesso pode ser limitado**: a Garmin pode limitar ou suspender o acesso. Por isso, o Saltboard salva os dados no celular e nunca carrega de novo um dia encerrado.

## Um complemento do Garmin Connect, não um substituto

Você ainda precisa do app **Garmin Connect**. É ele que sincroniza o relógio, e é nele que você gerencia dispositivos, configurações, metas, treinos, planos de treino e tudo o que é social. O Saltboard só **lê** seus dados e os mostra de outra forma; cada atividade tem um botão **Abrir no Garmin Connect**.

**Não oficial.** O Saltboard é um projeto independente. Não é afiliado à Garmin nem endossado ou patrocinado por ela. Garmin, Garmin Connect, Body Battery e outras marcas da Garmin são marcas comerciais da Garmin Ltd. ou de suas subsidiárias; o Saltboard usa esses nomes apenas para indicar de onde vêm seus dados e não mostra nenhum logotipo da Garmin.

## Privacidade

Sua chave e seus dados ficam no seu celular. Não há servidor do Saltboard nem rastreamento de uso, e seus dados nunca são compartilhados, vendidos nem usados para treinar modelos de IA. O app só se conecta à Garmin (seus dados), ao OpenFreeMap (mapas) e ao GitHub (no máximo uma vez por dia: para saber se uma atualização é obrigatória e, se você ativar a verificação de atualizações, se há uma versão mais recente). Se você ativar sua foto de perfil do Garmin, ela é carregada do servidor indicado pela Garmin. Os detalhes estão na [política de privacidade](../../PRIVACY.md) (em inglês).

## Feito com IA

O Saltboard é feito com IA. Todos os textos também são feitos por IA: o inglês é escrito com IA e os outros idiomas, incluindo esta página, são traduzidos do inglês por IA, sem revisão de falantes nativos. A IA pode cometer erros: no código, nos números e nos textos.

- **Uma palavra errada**: informe no app (**Configurações → Idioma → Informar um erro de tradução**) ou pelo formulário de [erro de tradução](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml).
- **Qualquer outra coisa que pareça errada**: use o formulário de [relato de bug](https://github.com/saltboard/saltboard/issues/new?template=bug_report.yml). Nunca anexe sua chave nem seus dados de saúde.

## Não é orientação médica

O Saltboard mostra tendências do seu dispositivo Garmin, não orientação médica. Ele é voltado para o bem-estar geral, não é um dispositivo médico e não serve para diagnosticar, tratar nem prevenir nenhuma doença. Se não se sentir bem, fale com um médico.

---

Todo o resto está no [README em inglês](../../README.md).
