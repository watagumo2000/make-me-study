package com.makemestudy.guard.overlay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
import com.makemestudy.core.designsystem.format.toClockText
import com.makemestudy.core.designsystem.theme.MakeMeStudyTheme
import com.makemestudy.core.model.RecoveryTier
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** 残高が0になったときに、どのアプリの上にも重ねて出す画面 */
@Composable
internal fun BlockScreen(
    debt: Duration,
    onStartQuiz: (RecoveryTier) -> Unit,
    onCall: () -> Unit,
    onOpenApp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 48.dp),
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
            if (debt > Duration.ZERO) {
                Text(
                    text = "借金 ${debt.toClockText()}（回復した時間はまず返済に回ります）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onStartQuiz(RecoveryTier.SMALL) },
                modifier = Modifier.fillMaxWidth().height(64.dp),
            ) {
                Text("小回復　1問・正解で +3:00", style = MaterialTheme.typography.titleMedium)
            }
            Button(
                onClick = { onStartQuiz(RecoveryTier.MEDIUM) },
                modifier = Modifier.fillMaxWidth().height(64.dp),
            ) {
                Text("中回復　5問・最大 +20:00", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = onCall, modifier = Modifier.fillMaxWidth()) {
                Text("電話をかける")
            }
            TextButton(onClick = onOpenApp) {
                Text("make-me-study を開く")
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BlockScreenPreview() {
    MakeMeStudyTheme(dynamicColor = false) {
        BlockScreen(debt = 3.minutes, onStartQuiz = {}, onCall = {}, onOpenApp = {})
    }
}
