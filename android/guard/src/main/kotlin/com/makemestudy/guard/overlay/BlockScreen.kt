package com.makemestudy.guard.overlay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.makemestudy.core.designsystem.format.contentDescription
import com.makemestudy.core.designsystem.format.estimateLabel
import com.makemestudy.core.designsystem.format.title
import com.makemestudy.core.designsystem.format.toApproximateText
import com.makemestudy.core.designsystem.format.toClockText
import com.makemestudy.core.designsystem.theme.MakeMeStudyTheme
import com.makemestudy.core.model.RecoveryTier
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** 残高が0になったときに、どのアプリの上にも重ねて出す画面 */
@Composable
internal fun BlockScreen(
    state: BlockUiState,
    onStartQuiz: (RecoveryTier) -> Unit,
    onRequestBorrow: (BorrowOption) -> Unit,
    onConfirmBorrow: () -> Unit,
    onCancelBorrow: () -> Unit,
    onCall: () -> Unit,
    onOpenApp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text("⏳", style = MaterialTheme.typography.displayLarge)
            Text("時間切れ", style = MaterialTheme.typography.headlineLarge)
            Text(
                text = "問題を解いて、スマホを使う時間を回復しましょう",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            if (state.hasDebt) {
                Text(
                    text = "借金 ${state.debt.toClockText()}（回復した時間はまず返済に回ります）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }

            // この画面ではキーボードを出せないので、文字を入力する量（英訳・和訳）はアプリで選んでもらう
            RecoveryTier.entries.filterNot { it.needsKeyboard }.forEach { tier ->
                val estimate = state.rewardEstimates[tier]
                Button(
                    onClick = { onStartQuiz(tier) },
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                ) {
                    Text(
                        text = "${tier.title()}　${tier.contentDescription()}" +
                            estimate?.let { "・${tier.estimateLabel()} ${it.toApproximateText()}" }.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            val confirming = state.confirming
            if (confirming == null) {
                BorrowMenu(state, onRequestBorrow)
            } else {
                BorrowConfirmation(confirming, state.dailyInterestPercent, onConfirmBorrow, onCancelBorrow)
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onCall, modifier = Modifier.fillMaxWidth()) {
                Text("電話をかける")
            }
            TextButton(onClick = onOpenApp) {
                Text("make-me-study を開く")
            }
        }
    }
}

@Composable
private fun BorrowMenu(state: BlockUiState, onRequestBorrow: (BorrowOption) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("緊急借入", style = MaterialTheme.typography.titleMedium)
        Text(
            text = if (state.borrowableToday > 0.seconds) {
                "今日はあと ${state.borrowableToday.toClockText()} 借りられます"
            } else {
                "今日はもう借りられません"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            state.borrowOptions.forEach { option ->
                OutlinedButton(
                    onClick = { onRequestBorrow(option) },
                    enabled = option.available,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("${option.amount.inWholeMinutes}分")
                }
            }
        }
    }
}

@Composable
private fun BorrowConfirmation(
    option: BorrowOption,
    dailyInterestPercent: Int,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${option.amount.inWholeMinutes}分 借りますか？", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "借金が ${option.debtAdded.toClockText()} 増えます（利子込み）。" +
                    "返し終えるまで、回復した時間はすべて返済に回ります。" +
                    "午前4時をまたぐたびに、残っている借金に $dailyInterestPercent% の利子がつきます。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("やめる") }
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("借りる")
                }
            }
        }
    }
}

private val previewState = BlockUiState(
    debt = 3.minutes,
    borrowableToday = 50.minutes,
    borrowOptions = listOf(
        BorrowOption(5.minutes, 6.minutes + 30.seconds, available = true),
        BorrowOption(10.minutes, 13.minutes, available = true),
        BorrowOption(15.minutes, 19.minutes + 30.seconds, available = false),
    ),
    confirming = null,
    dailyInterestPercent = 10,
    rewardEstimates = mapOf(
        RecoveryTier.SMALL to 3.minutes,
        RecoveryTier.MEDIUM to 18.minutes,
        RecoveryTier.LARGE to 62.minutes,
        RecoveryTier.WORDS to 24.minutes,
        RecoveryTier.WORDS_ENDLESS to 2.minutes,
    ),
)

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun BlockScreenPreview() {
    MakeMeStudyTheme(dynamicColor = false) {
        BlockScreen(previewState, {}, {}, {}, {}, {}, {})
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun BlockScreenConfirmPreview() {
    MakeMeStudyTheme(dynamicColor = false) {
        BlockScreen(previewState.copy(confirming = previewState.borrowOptions[1]), {}, {}, {}, {}, {}, {})
    }
}
