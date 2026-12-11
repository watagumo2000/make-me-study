package com.makemestudy.feature.home

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.makemestudy.core.designsystem.format.contentDescription
import com.makemestudy.core.designsystem.format.estimateLabel
import com.makemestudy.core.designsystem.format.title
import com.makemestudy.core.designsystem.format.toApproximateText
import com.makemestudy.core.designsystem.format.toClockText
import com.makemestudy.core.designsystem.format.toSignedClockText
import com.makemestudy.core.designsystem.theme.MakeMeStudyTheme
import com.makemestudy.core.domain.stats.LedgerHistoryItem
import com.makemestudy.core.model.LedgerEntry
import com.makemestudy.core.model.LedgerEntryType
import com.makemestudy.core.model.RecoveryTier
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * 画面の入口。ViewModel から状態を受け取り、描画だけを行う [HomeScreen] に渡す。
 * こう分けておくと、[HomeScreen] は ViewModel なしでプレビューやテストができる。
 */
@Composable
fun HomeRoute(
    onStartQuiz: (RecoveryTier) -> Unit,
    onOpenExclusionSettings: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenContentSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // デバッグ版（開発中にインストールしたもの）だけ、動作確認用のボタンを出す
    val isDebuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    HomeScreen(
        uiState = uiState,
        onStartQuiz = onStartQuiz,
        onOpenExclusionSettings = onOpenExclusionSettings,
        onOpenStats = onOpenStats,
        onOpenContentSettings = onOpenContentSettings,
        onDrainBalanceForDebug = viewModel::drainBalanceForDebug.takeIf { isDebuggable },
        modifier = modifier,
    )
}

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onStartQuiz: (RecoveryTier) -> Unit,
    modifier: Modifier = Modifier,
    onOpenExclusionSettings: () -> Unit = {},
    onOpenStats: () -> Unit = {},
    onOpenContentSettings: () -> Unit = {},
    onDrainBalanceForDebug: (() -> Unit)? = null,
) {
    Scaffold(modifier = modifier) { innerPadding ->
        when (uiState) {
            HomeUiState.Loading -> Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            is HomeUiState.Ready -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = innerPadding.calculateTopPadding() + 16.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!uiState.guardEnabled) {
                    item { GuardSetupCard() }
                } else if (!uiState.usageAccessGranted) {
                    item { UsageAccessCard() }
                }
                item { BalanceCard(uiState) }
                if (onDrainBalanceForDebug != null) {
                    item {
                        TextButton(onClick = onDrainBalanceForDebug) {
                            Text("［デバッグ］残高を0にしてブロック画面を試す")
                        }
                    }
                }
                item {
                    Text(
                        text = "問題を解いて時間を増やす",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                items(RecoveryTier.entries) { tier ->
                    RecoveryCard(
                        tier = tier,
                        estimate = uiState.rewardEstimates[tier],
                        onClick = { onStartQuiz(tier) },
                    )
                }
                item {
                    OutlinedButton(onClick = onOpenStats, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Text("📊 学習の記録（連続日数・正答率・苦手なところ）")
                    }
                }
                item {
                    Text(
                        text = "最近の記録",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                if (uiState.recentEntries.isEmpty()) {
                    item {
                        Text(
                            text = "まだ記録がありません",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(uiState.recentEntries) { item -> LedgerRow(item, uiState.appLabels) }
                item {
                    TextButton(onClick = onOpenExclusionSettings, modifier = Modifier.padding(top = 16.dp)) {
                        Text("除外アプリの設定（時間が減らないアプリ）")
                    }
                    TextButton(onClick = onOpenContentSettings) {
                        Text("問題データ（新しい問題のダウンロード）")
                    }
                }
                if (uiState.guardEnabled) {
                    // 不具合でブロック画面から抜けられなくなったときの非常口。
                    // ブロック画面の「make-me-study を開く」から、必ずここまで来られる
                    item { GuardSettingsLink() }
                }
            }
        }
    }
}

/** 時間の監視がオフのときに、オンにする手順を案内する */
@Composable
private fun GuardSetupCard() {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("時間の監視がオフです", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "オフの間に使った時間は、オンに戻したときにまとめて差し引かれます（足りない分は借金になります）。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                text = "1.「ユーザー補助の設定」で「make-me-study 時間の監視」を選び、オンにしてください。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "2. オンにできない（灰色で押せない）ときは、「アプリ情報」の右上の︙から" +
                    "「制限付き設定を許可」を押してから、1 をやり直してください。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("ユーザー補助の設定を開く")
            }
            OutlinedButton(
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                ),
                onClick = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("アプリ情報を開く")
            }
        }
    }
}

/**
 * 「使用状況へのアクセス」の許可を案内する。
 * 監視がオフだった間に使っていた時間を、端末の利用記録からあとで計算するのに使う（ズル対策）
 */
@Composable
private fun UsageAccessCard() {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("「使用状況へのアクセス」を許可してください", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "時間の監視が止まっていた間（オフにした、アプリが止まったなど）に使っていた時間を、" +
                    "あとから計算して差し引くために使います。一覧から「make-me-study」を選び、許可をオンにしてください。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = {
                    // Android 10 以降は、package: をつけるとこのアプリの画面を直接開ける（開けない端末では一覧が開く）
                    val direct = Intent(
                        Settings.ACTION_USAGE_ACCESS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                    runCatching { context.startActivity(direct) }
                        .onFailure { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("使用状況へのアクセスを開く")
            }
        }
    }
}

@Composable
private fun GuardSettingsLink() {
    val context = LocalContext.current
    TextButton(
        onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
    ) {
        Text("時間の監視の設定（オン・オフ）")
    }
}

@Composable
private fun BalanceCard(state: HomeUiState.Ready) {
    val containerColor = if (state.isBlocked) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text("使える時間", style = MaterialTheme.typography.labelLarge)
            Text(
                text = state.balance.toClockText(),
                style = MaterialTheme.typography.displayLarge,
            )
            if (state.isBlocked) {
                Text("時間がありません。問題を解いて回復しましょう", style = MaterialTheme.typography.bodyMedium)
            }
            if (state.hasDebt) {
                Text(
                    text = "借金 ${state.debt.toClockText()}（稼いだ時間はまず返済に回ります）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/**
 * 回復メニューの1つ。もらえる時間は出た問題で変わるので、全問正解したときの目安（平均）を出す。
 *
 * @param estimate 全問正解の目安。出せる問題がなければ null（押せなくする）
 */
@Composable
private fun RecoveryCard(tier: RecoveryTier, estimate: Duration?, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        enabled = estimate != null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tier.title(), style = MaterialTheme.typography.titleLarge)
                Text(tier.contentDescription(), style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = estimate?.let { "${tier.estimateLabel()} ${it.toApproximateText()}" } ?: "準備中",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun LedgerRow(item: LedgerHistoryItem, appLabels: Map<String, String>) {
    val entry = item.entry
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.timeText(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = entry.label(appLabels),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            Column(horizontalAlignment = Alignment.End) {
                if (entry.balanceChange != Duration.ZERO || entry.debtChange == Duration.ZERO) {
                    Text(entry.balanceChange.toSignedClockText(), style = MaterialTheme.typography.bodyMedium)
                }
                if (entry.debtChange != Duration.ZERO) {
                    Text(
                        text = "借金 ${entry.debtChange.toSignedClockText()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        HorizontalDivider()
    }
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("M/d HH:mm")
private val CLOCK_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** 使用の行は「12/11 10:02〜10:15」のように使っていた時間帯、それ以外は時刻 */
private fun LedgerHistoryItem.timeText(): String {
    val zone = ZoneId.systemDefault()
    val end = entry.at.atZone(zone)
    val start = startedAt?.atZone(zone) ?: return TIME_FORMAT.format(end)
    if (CLOCK_FORMAT.format(start) == CLOCK_FORMAT.format(end)) return TIME_FORMAT.format(end)
    return "${TIME_FORMAT.format(start)}〜${CLOCK_FORMAT.format(end)}"
}

private fun LedgerEntry.label(appLabels: Map<String, String>): String = when (type) {
    LedgerEntryType.DAILY_GRANT -> "毎朝の無料時間"
    LedgerEntryType.QUIZ_REWARD -> "問題の報酬" + note?.let { "（${it.toRewardNote()}）" }.orEmpty()
    LedgerEntryType.USAGE -> "使用" + note?.let { "（${appLabels[it] ?: it}）" }.orEmpty()
    LedgerEntryType.UNTRACKED_USAGE -> "監視オフ中の使用" + note?.let { "（${appLabels[it] ?: it}）" }.orEmpty()
    LedgerEntryType.LOAN -> "緊急借入"
    LedgerEntryType.INTEREST -> "利子" + note?.let { "（$it）" }.orEmpty()
}

/** "SMALL 1/1" → "さっと 1/1" */
private fun String.toRewardNote(): String {
    val tierName = substringBefore(' ')
    val title = RecoveryTier.entries.firstOrNull { it.name == tierName }?.title() ?: tierName
    return "$title ${substringAfter(' ')}"
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    val now = Instant.parse("2026-12-10T00:00:00Z")
    MakeMeStudyTheme(dynamicColor = false) {
        HomeScreen(
            uiState = HomeUiState.Ready(
                balance = 12.minutes + 34.seconds,
                debt = 3.minutes,
                recentEntries = listOf(
                    LedgerHistoryItem(
                        LedgerEntry(
                            now,
                            LedgerEntryType.USAGE,
                            -(12.minutes),
                            Duration.ZERO,
                            0.minutes,
                            3.minutes,
                            "yt",
                        ),
                        startedAt = now.minusSeconds(12 * 60),
                    ),
                    LedgerHistoryItem(
                        LedgerEntry(
                            now,
                            LedgerEntryType.QUIZ_REWARD,
                            2.minutes,
                            (-1).minutes,
                            12.minutes,
                            3.minutes,
                            "SMALL 1/1",
                        ),
                    ),
                    LedgerHistoryItem(
                        LedgerEntry(now, LedgerEntryType.DAILY_GRANT, 10.minutes, Duration.ZERO, 10.minutes, 4.minutes),
                    ),
                ),
                appLabels = mapOf("yt" to "YouTube"),
                guardEnabled = false,
            ),
            onStartQuiz = {},
        )
    }
}
