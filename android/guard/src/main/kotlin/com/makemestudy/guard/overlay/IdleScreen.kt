package com.makemestudy.guard.overlay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.makemestudy.core.designsystem.format.toClockText
import com.makemestudy.core.designsystem.theme.MakeMeStudyTheme
import com.makemestudy.guard.policy.IdleMonitor
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * しばらく操作がないときの確認画面。出ている間は時間が減らない。
 *
 * @param onContinue 使い続ける。引数は、次に確認するまでの長さ（操作がない時間）
 */
@Composable
internal fun IdleScreen(balance: Duration?, onContinue: (Duration) -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text("💤", style = MaterialTheme.typography.displayLarge)
            Text("まだ使っていますか？", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "しばらく操作がなかったので、時間を止めています",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            balance?.let { Text("残高 ${it.toClockText()}", style = MaterialTheme.typography.titleLarge) }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onContinue(IdleMonitor.DEFAULT_LIMIT) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Text("使っている")
            }
            OutlinedButton(
                onClick = { onContinue(IdleMonitor.LONG_LIMIT) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Text("動画などを見ている（次の確認は${IdleMonitor.LONG_LIMIT.inWholeMinutes}分後）")
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun IdleScreenPreview() {
    MakeMeStudyTheme(dynamicColor = false) {
        IdleScreen(balance = 42.minutes, onContinue = {})
    }
}
