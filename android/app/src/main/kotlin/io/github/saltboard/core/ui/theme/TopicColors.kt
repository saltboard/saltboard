// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DetailMetric

/** What a card is about; each has its own colours and badge shape ([SaltboardTopicColors]). */
enum class Topic { Activity, Sleep, Heart, Energy, Fitness, Body, Water }

/** What the metric is about: its colours and badge shape. */
val DetailMetric.topic: Topic
    get() = when (this) {
        DetailMetric.Steps, DetailMetric.Distance, DetailMetric.Calories -> Topic.Activity
        DetailMetric.Intensity, DetailMetric.Vo2Max, DetailMetric.FitnessAge -> Topic.Fitness
        DetailMetric.HeartRate, DetailMetric.Hrv, DetailMetric.Spo2 -> Topic.Heart
        DetailMetric.Sleep -> Topic.Sleep
        DetailMetric.BodyBattery, DetailMetric.Stress -> Topic.Energy
        DetailMetric.Weight -> Topic.Body
    }

/**
 * The colours of one card: its [container], the text on it, the quieter text on it, and the many
 * marks of a chart that a line in the text colour stands out from ([quietMark]).
 */
@Immutable
data class CardTone(
    val container: Color,
    val content: Color,
    val secondaryContent: Color,
    val quietMark: Color = secondaryContent,
) {
    /** All its text in one ink; the [quietMark]s stay as they are. */
    internal fun withMoreContrast(): CardTone = copy(secondaryContent = content)
}

/**
 * One topic's tokens. A colour never stands alone: the name and the [badgeShape] come with it, as
 * two topics can look the same to a colour-blind person (sleep and energy).
 */
@Immutable
data class TopicColors(
    /** The card filled with the topic's colour; the neutral card for a topic that has no block. */
    val block: CardTone,
    /** Fills the badge; at least 3:1 on [block] and on the neutral card. */
    val accent: Color,
    /** The glyph on [accent]. */
    val onAccent: Color,
    val badgeShape: SaltboardShape,
) {
    /** Bars and lines of the topic's charts: the accent, which stands out on either card. */
    val series: Color get() = accent
}

/**
 * Data shapes that need a tone of their own beside the topics' accents, each at least 3:1 on the
 * card it is drawn on: the stages on the sleep block, the bars of the days on the hero, the others
 * on the neutral card. Neighbours
 * of one bar differ in height or pattern too, as their tones alone are close.
 */
@Immutable
data class DataTones(
    val sleepDeep: Color,
    val sleepLight: Color,
    val sleepRem: Color,
    val sleepAwake: Color,
    val stressRest: Color,
    val caloriesResting: Color,
    /** The moderate minutes, a quieter green beside the vigorous ones in the accent of fitness. */
    val intensityModerate: Color,
    /** The days on the hero of Trends, and the text on them. */
    val heroBar: Color,
    val onHeroBar: Color,
    /**
     * What is reached on the hero: the days at the goal in a month, with their numbers and dots in
     * [onHeroDay], and the filled part of the steps bar.
     */
    val heroDay: Color,
    val onHeroDay: Color,
    /**
     * How far the empty part of the steps bar goes from the hero's colour to its text colour, 0 to
     * 1: [heroDay] stands out at least 3:1 on it.
     */
    val heroTrackStrength: Float,
)

/**
 * Topic colours and the neutral card (android/docs/design.md §2.1), light and dark. They never
 * follow the wallpaper, so a topic keeps its colour on every phone. TopicColorsTest checks the
 * contrast of every pair and simulates colour blindness.
 */
@Immutable
data class SaltboardTopicColors(
    /** The card without a topic colour; the topic then shows in the badge alone. */
    val neutral: CardTone,
    /** A tile inside a [neutral] card: one quiet step of the same grey. */
    val inner: CardTone,
    /**
     * The strong card of a screen about activity: the steps of Today, and of Me in the first weeks.
     * Its badge takes the text colour; its bars and days are in [DataTones].
     */
    val hero: CardTone,
    /**
     * The strong card of Me: VO2max. As [hero], in the colour of fitness; never both on a screen.
     */
    val fitnessHero: CardTone,
    val data: DataTones,
    private val topics: Map<Topic, TopicColors>,
    private val sports: Map<ActivityGroup, CardTone>,
    private val sportHeroes: Map<ActivityGroup, CardTone>,
) {
    /** The empty part of the steps bar on the [hero]. */
    val heroTrack: Color = lerp(hero.container, hero.content, data.heroTrackStrength)

    fun of(topic: Topic): TopicColors = topics.getValue(topic)

    /**
     * The card of an activity of [sport] in the activity list, where the colour names the sport.
     */
    fun of(sport: ActivityGroup): CardTone = sports.getValue(sport)

    /** The strong card of the screen of one activity of [sport], or of joined ones. */
    fun heroOf(sport: ActivityGroup): CardTone = sportHeroes.getValue(sport)

    /** Every card with its quieter text as strong as the other. */
    internal fun withMoreContrast(): SaltboardTopicColors = copy(
        neutral = neutral.withMoreContrast(),
        inner = inner.withMoreContrast(),
        hero = hero.withMoreContrast(),
        fitnessHero = fitnessHero.withMoreContrast(),
        topics = topics.mapValues { (_, it) -> it.copy(block = it.block.withMoreContrast()) },
        sports = sports.mapValues { (_, it) -> it.withMoreContrast() },
        sportHeroes = sportHeroes.mapValues { (_, it) -> it.withMoreContrast() },
    )
}

/*
 * The values of ColorStyle.Vivid; those of ColorStyle.Calm are in CalmColors.kt.
 */

private val LightNeutral = CardTone(Color(0xFFFFFFFF), Color(0xFF182028), Color(0xFF485058))
private val DarkNeutral = CardTone(Color(0xFF1A2630), Color(0xFFE8F0F0), Color(0xFFB8C4C8))
private val LightInner = LightNeutral.copy(container = Color(0xFFEEF1F4))
private val DarkInner = DarkNeutral.copy(container = Color(0xFF263541))

val SaltboardLightTopicColors = SaltboardTopicColors(
    neutral = LightNeutral,
    inner = LightInner,
    hero = CardTone(Color(0xFFFFC048), Color(0xFF402800), Color(0xFF5D3F0B)),
    fitnessHero = CardTone(Color(0xFF88D878), Color(0xFF082808), Color(0xFF1F451B)),
    data = DataTones(
        sleepDeep = Color(0xFF2C1C88),
        sleepLight = Color(0xFF7A62D8),
        sleepRem = Color(0xFF4C34B0),
        sleepAwake = Color(0xFFA85800),
        stressRest = Color(0xFF5C94D0),
        caloriesResting = Color(0xFFC08747),
        intensityModerate = Color(0xFF5EA050),
        heroBar = Color(0xFFA05000),
        onHeroBar = Color(0xFFFFFFFF),
        heroDay = Color(0xFF402800),
        onHeroDay = Color(0xFFFFC048),
        heroTrackStrength = 0.24f,
    ),
    topics = mapOf(
        Topic.Activity to lightTopic(
            CardTone(Color(0xFFFFD890), Color(0xFF402800), Color(0xFF6A4F20)),
            accent = Color(0xFFA85800),
            SaltboardShape.Sunny,
        ),
        Topic.Sleep to lightTopic(
            CardTone(Color(0xFFD8D0FF), Color(0xFF201850), Color(0xFF484076)),
            accent = Color(0xFF6048C0),
            SaltboardShape.Circle,
        ),
        // Heart cards stay neutral: a red block reads as an alarm.
        Topic.Heart to lightTopic(
            LightNeutral,
            accent = Color(0xFFC03028),
            SaltboardShape.Cookie4,
        ),
        Topic.Energy to lightTopic(
            CardTone(Color(0xFFC0E0FF), Color(0xFF002848), Color(0xFF2A5070)),
            accent = Color(0xFF0060C0),
            SaltboardShape.Pill,
        ),
        Topic.Fitness to lightTopic(
            CardTone(Color(0xFFC8F0B8), Color(0xFF103010), Color(0xFF385A35)),
            accent = Color(0xFF287028),
            SaltboardShape.Arch,
        ),
        Topic.Body to lightTopic(
            CardTone(Color(0xFFE8E0D0), Color(0xFF302820), Color(0xFF585047)),
            accent = Color(0xFF786048),
            SaltboardShape.Square,
        ),
        Topic.Water to lightTopic(
            CardTone(Color(0xFFA0F0E0), Color(0xFF003030), Color(0xFF235A57)),
            accent = Color(0xFF007870),
            SaltboardShape.Cookie9,
        ),
    ),
    sports = LightSportTones,
    sportHeroes = LightSportHeroes,
)

val SaltboardDarkTopicColors = SaltboardTopicColors(
    neutral = DarkNeutral,
    inner = DarkInner,
    hero = CardTone(Color(0xFFF0A838), Color(0xFF301C00), Color(0xFF4D3108)),
    fitnessHero = CardTone(Color(0xFF7CCB6C), Color(0xFF062006), Color(0xFF1B3E16)),
    data = DataTones(
        sleepDeep = Color(0xFFCFC6FF),
        sleepLight = Color(0xFF8878D8),
        sleepRem = Color(0xFFA898F8),
        sleepAwake = Color(0xFFFFB040),
        stressRest = Color(0xFF5E8CC4),
        caloriesResting = Color(0xFF987239),
        intensityModerate = Color(0xFF478C40),
        heroBar = Color(0xFF7A3E00),
        onHeroBar = Color(0xFFFFFFFF),
        heroDay = Color(0xFF301C00),
        onHeroDay = Color(0xFFF0A838),
        heroTrackStrength = 0.24f,
    ),
    topics = mapOf(
        Topic.Activity to darkTopic(
            CardTone(Color(0xFF503000), Color(0xFFFFE0B0), Color(0xFFD8B989)),
            accent = Color(0xFFFFB040),
            SaltboardShape.Sunny,
        ),
        Topic.Sleep to darkTopic(
            CardTone(Color(0xFF302860), Color(0xFFE0D8FF), Color(0xFFB9B1DC)),
            accent = Color(0xFFB0A0FF),
            SaltboardShape.Circle,
        ),
        Topic.Heart to darkTopic(
            DarkNeutral,
            accent = Color(0xFFFF9080),
            SaltboardShape.Cookie4,
        ),
        Topic.Energy to darkTopic(
            CardTone(Color(0xFF003060), Color(0xFFD0E8FF), Color(0xFFA2C0DC)),
            accent = Color(0xFF70B0FF),
            SaltboardShape.Pill,
        ),
        Topic.Fitness to darkTopic(
            CardTone(Color(0xFF184018), Color(0xFFD0F8C8), Color(0xFFA8D0A1)),
            accent = Color(0xFF80D870),
            SaltboardShape.Arch,
        ),
        Topic.Body to darkTopic(
            CardTone(Color(0xFF403830), Color(0xFFF0E8D8), Color(0xFFC9C1B3)),
            accent = Color(0xFFD8B898),
            SaltboardShape.Square,
        ),
        Topic.Water to darkTopic(
            CardTone(Color(0xFF004040), Color(0xFFB8F8F0), Color(0xFF90D0C9)),
            accent = Color(0xFF40D8C8),
            SaltboardShape.Cookie9,
        ),
    ),
    sports = DarkSportTones,
    sportHeroes = DarkSportHeroes,
)

/** A light topic: a white glyph on the dark accent. */
internal fun lightTopic(block: CardTone, accent: Color, badgeShape: SaltboardShape) =
    TopicColors(block, accent, onAccent = Color(0xFFFFFFFF), badgeShape)

/** A dark topic: a near-black glyph on the bright accent. */
internal fun darkTopic(block: CardTone, accent: Color, badgeShape: SaltboardShape) =
    TopicColors(block, accent, onAccent = Color(0xFF101818), badgeShape)

val LocalSaltboardTopicColors = staticCompositionLocalOf { SaltboardLightTopicColors }
