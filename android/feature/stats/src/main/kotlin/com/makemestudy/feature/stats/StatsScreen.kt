package com.makemestudy.feature.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.makemestudy.core.designsystem.format.toClockText
import com.makemestudy.core.designsystem.theme.MakeMeStudyTheme
import com.makemestudy.core.model.DayStats
import com.makemestudy.core.model.ReviewStats
import com.makemestudy.core.model.Skill
import com.makemestudy.core.model.SkillLevel
import com.makemestudy.core.model.StudyStats
import com.makemestudy.core.model.TagStats
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.minutes

@Composable
fun StatsRoute(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: StatsViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    StatsScreen(uiState = uiState, onBack = onBack, modifier = modifier)
}

@Composable
fun StatsScreen(uiState: StatsUiState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(modifier = modifier) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                TextButton(onClick = onBack) { Text("戻る") }
                Text("学習の記録", style = MaterialTheme.typography.titleLarge)
            }
            when (uiState) {
                StatsUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                is StatsUiState.Ready -> StatsContent(uiState.stats)
            }
        }
    }
}

@Composable
private fun StatsContent(stats: StudyStats) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { StreakCard(stats) }
        item { AccuracyCard(stats) }
        if (stats.skillLevels.isNotEmpty()) item { SkillLevelsCard(stats.skillLevels) }
        if (stats.vocabulary.total > 0) item { VocabularyCard(stats.vocabulary) }
        if (stats.review.total > 0) item { ReviewCard(stats.review) }
        item { RecentDaysCard(stats.recentDays) }
        item { TimeBalanceCard(stats) }
        item { CategoriesCard(stats.categories) }
        item { WeakTagsCard(stats.weakTags) }
    }
}

@Composable
private fun StatCard(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun StreakCard(stats: StudyStats) {
    StatCard("連続日数") {
        Text(
            text = "🔥 ${stats.currentStreak}日連続",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text("最長 ${stats.bestStreak}日", style = MaterialTheme.typography.bodyMedium)
        if (!stats.studiedToday) {
            Text(
                text = if (stats.currentStreak > 0) {
                    "今日はまだ解いていません。1問解くと ${stats.currentStreak + 1}日連続！"
                } else {
                    "今日1問解くと、連続記録が始まります"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun AccuracyCard(stats: StudyStats) {
    StatCard("正答率（これまでの全部）") {
        val accuracy = stats.accuracy
        if (accuracy == null) {
            Text("まだ問題を解いていません", style = MaterialTheme.typography.bodyLarge)
        } else {
            Text(
                accuracy.toPercentText(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text("${stats.totalAnswers}問中 ${stats.totalCorrect}問 正解", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** 直近7日に解いた問題の数を、棒グラフで見せる */
@Composable
private fun RecentDaysCard(days: List<DayStats>) {
    StatCard("直近7日に解いた問題") {
        val max = days.maxOf { it.answers }.coerceAtLeast(1)
        val today = days.last().day
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            days.forEach { day ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("${day.answers}", style = MaterialTheme.typography.labelMedium)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            // 0問の日も、日があることがわかるよう細い線を出す
                            .height((BAR_MAX_HEIGHT * day.answers / max).coerceAtLeast(BAR_MIN_HEIGHT))
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(
                                if (day.day == today) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                },
                            ),
                    )
                    Text(
                        text = if (day.day == today) "今日" else day.day.weekdayLabel(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (day.day == today) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeBalanceCard(stats: StudyStats) {
    StatCard("直近7日の時間") {
        LabeledValue("問題で稼いだ時間", "+${stats.recentEarned.toClockText()}", MaterialTheme.colorScheme.primary)
        LabeledValue("アプリに使った時間", stats.recentUsed.toClockText(), MaterialTheme.colorScheme.onSurface)
        Text(
            text = "毎朝の無料時間と緊急借入は含みません",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LabeledValue(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ReviewCard(review: ReviewStats) {
    ReviewSummaryCard(
        title = "文法・長文・英訳和訳の復習",
        review = review,
        unit = "問",
        note = "正解が続くほど、次に出るまでの間隔が広がります（文法は 5日 → 12日 → 30日 → …、長文は 30日 → 60日 → …）。" +
            "一度もまちがえていない問題は、もっと長く間をあけます。" +
            "まちがえると、文法と英訳和訳は3日、長文は14日たってからもう一度出ます",
    )
}

@Composable
private fun VocabularyCard(vocabulary: ReviewStats) {
    ReviewSummaryCard(
        title = "単語の暗記",
        review = vocabulary,
        unit = "問",
        note = "英→日 と 日→英 は別々に数えます。単語ごとに間隔が変わります。すぐ正解した単語ほど、次に出るまでの間隔が早く広がります" +
            "（3日 → 7日 → 約2週間 → …。初めから知っていた単語は 1〜2週間後から）。まちがえたり「わからない」を押したりすると、1日たってからもう一度出ます",
    )
}

@Composable
private fun ReviewSummaryCard(title: String, review: ReviewStats, unit: String, note: String) {
    StatCard(title) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${review.due}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(" $unit が復習の時期です", style = MaterialTheme.typography.bodyLarge)
        }
        Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ReviewBar(review)
        LabeledValue("覚えた", "${review.memorized}$unit", MaterialTheme.colorScheme.primary)
        LabeledValue("学習中", "${review.learning}$unit", MaterialTheme.colorScheme.tertiary)
        LabeledValue("まだ出ていない", "${review.unseen}$unit", MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 覚えた・学習中・まだ の割合を1本の帯で表す */
@Composable
private fun ReviewBar(review: ReviewStats) {
    val total = review.total.coerceAtLeast(1).toFloat()
    Row(modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
        listOf(
            review.memorized to MaterialTheme.colorScheme.primary,
            review.learning to MaterialTheme.colorScheme.tertiary,
            review.unseen to MaterialTheme.colorScheme.surfaceVariant,
        ).filter { it.first > 0 }.forEach { (count, color) ->
            Box(modifier = Modifier.weight(count / total).fillMaxHeight().background(color))
        }
    }
}

@Composable
private fun SkillLevelsCard(levels: List<SkillLevel>) {
    StatCard("分野ごとのレベル") {
        Text(
            text = "正解が続くと上がり、まちがいが続くと下がります。出る問題の難しさと、もらえる時間も変わります",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        levels.forEach { SkillLevelRow(it) }
    }
}

@Composable
private fun SkillLevelRow(level: SkillLevel) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(level.skill.label(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("L${level.level}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = "  ${levelDescription(level.level)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (level.level < SkillLevel.MAX_LEVEL) {
            LinearProgressIndicator(progress = { level.progressToNext }, modifier = Modifier.fillMaxWidth())
            Text(
                text = "L${level.level + 1} まで ${level.progressToNext.toPercentText()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun Skill.label(): String = when (this) {
    Skill.VOCABULARY -> "単語"
    Skill.GRAMMAR -> "文法（Part 5・並べ替え）"
    Skill.READING -> "長文（Part 6・7）"
    Skill.LISTENING -> "リスニング（Part 2）"
    Skill.TRANSLATION -> "英訳・和訳（自己採点）"
}

/** レベルの目安。問題データの level と同じ（docs/QUESTION_FORMAT.md） */
private fun levelDescription(level: Int): String = when (level) {
    1 -> "中3・英検3級"
    2 -> "英検準2級・TOEIC 450"
    3 -> "TOEIC 600"
    else -> "TOEIC 730"
}

@Composable
private fun CategoriesCard(categories: List<TagStats>) {
    StatCard("分野ごとの正答率") {
        if (categories.isEmpty()) {
            Text("まだ問題を解いていません", style = MaterialTheme.typography.bodyLarge)
        }
        categories.forEach { TagRow(it) }
    }
}

@Composable
private fun WeakTagsCard(weakTags: List<TagStats>) {
    StatCard("苦手なところ") {
        if (weakTags.isEmpty()) {
            Text(
                text = "いまのところありません（同じ分野を3問以上解くと、正答率が8割未満の分野がここに出ます）",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        weakTags.forEach { TagRow(it) }
    }
}

@Composable
private fun TagRow(stats: TagStats) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        Row {
            Text(tagLabel(stats.tag), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                text = "${stats.accuracy.toPercentText()}（${stats.attempts}問）",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        LinearProgressIndicator(progress = { stats.accuracy }, modifier = Modifier.fillMaxWidth())
    }
}

private val BAR_MAX_HEIGHT = 96.dp
private val BAR_MIN_HEIGHT = 2.dp

private fun Float.toPercentText(): String = "${(this * 100).roundToInt()}%"

private fun LocalDate.weekdayLabel(): String = dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.JAPANESE)

@Preview(showBackground = true, heightDp = 1400)
@Composable
private fun StatsScreenPreview() {
    val today = LocalDate.of(2026, 12, 10)
    MakeMeStudyTheme(dynamicColor = false) {
        StatsScreen(
            uiState = StatsUiState.Ready(
                StudyStats(
                    totalAnswers = 120,
                    totalCorrect = 94,
                    currentStreak = 3,
                    bestStreak = 5,
                    studiedToday = false,
                    recentDays = listOf(5, 12, 0, 8, 20, 6, 0).mapIndexed { i, n ->
                        DayStats(today.minusDays(6L - i), n, n * 3 / 4, (n * 3).minutes, (n * 5).minutes)
                    },
                    categories = listOf(
                        TagStats("vocabulary", 50, 44),
                        TagStats("grammar", 40, 30),
                        TagStats("reading", 30, 20),
                    ),
                    weakTags = listOf(TagStats("preposition", 6, 2), TagStats("inference", 4, 2)),
                    review = ReviewStats(due = 12, learning = 140, memorized = 35, total = 300),
                    vocabulary = ReviewStats(due = 8, learning = 60, memorized = 20, total = 160),
                    skillLevels = listOf(
                        SkillLevel(Skill.VOCABULARY, rating = 2.6, answers = 80),
                        SkillLevel(Skill.GRAMMAR, rating = 1.8, answers = 60),
                        SkillLevel(Skill.READING, rating = 1.2, answers = 12),
                    ),
                ),
            ),
            onBack = {},
        )
    }
}
