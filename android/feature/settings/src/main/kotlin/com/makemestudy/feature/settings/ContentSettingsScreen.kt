package com.makemestudy.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.makemestudy.core.designsystem.theme.MakeMeStudyTheme
import com.makemestudy.core.model.ContentStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ContentSettingsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ContentSettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ContentSettingsScreen(uiState = uiState, onBack = onBack, onSyncNow = viewModel::syncNow, modifier = modifier)
}

@Composable
fun ContentSettingsScreen(
    uiState: ContentSettingsUiState,
    onBack: () -> Unit,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                TextButton(onClick = onBack) { Text("戻る") }
                Text("問題データ", style = MaterialTheme.typography.titleLarge)
            }
            when (uiState) {
                ContentSettingsUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                is ContentSettingsUiState.Ready -> ContentStatusBody(uiState, onSyncNow)
            }
        }
    }
}

@Composable
private fun ContentStatusBody(state: ContentSettingsUiState.Ready, onSyncNow: () -> Unit) {
    val status = state.status
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(
            text = "新しい問題は、1日1回（ネットにつながっているとき）自動でダウンロードされます。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoRow("出せる問題", "${status.totalQuestions}問")
                InfoRow("ダウンロードしたパック", "${status.downloadedPacks}個")
                InfoRow("最後に確かめた日時", status.lastSyncedAt?.toDateTimeText() ?: "まだ")
            }
        }
        status.lastError?.let { error ->
            NoticeCard("前回の更新はうまくいきませんでした：$error")
        }
        if (status.skippedPacks.isNotEmpty()) {
            NoticeCard("形式がまちがっていて使っていないパック：\n" + status.skippedPacks.joinToString("\n"))
        }
        Button(onClick = onSyncNow, enabled = !status.syncing, modifier = Modifier.fillMaxWidth()) {
            if (status.syncing) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text("  確かめています…")
            } else {
                Text("今すぐ更新")
            }
        }
        state.resultMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun NoticeCard(text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
    }
}

private val DATE_TIME = DateTimeFormatter.ofPattern("M月d日 H:mm")

private fun Instant.toDateTimeText(): String = atZone(ZoneId.systemDefault()).format(DATE_TIME)

@Preview(showBackground = true)
@Composable
private fun ContentSettingsScreenPreview() {
    MakeMeStudyTheme(dynamicColor = false) {
        ContentSettingsScreen(
            uiState = ContentSettingsUiState.Ready(
                status = ContentStatus(
                    totalQuestions = 354,
                    downloadedPacks = 2,
                    lastSyncedAt = Instant.parse("2026-12-10T03:00:00Z"),
                    lastError = null,
                    skippedPacks = emptyList(),
                    syncing = false,
                ),
                resultMessage = "新しいパックを1個入れました",
            ),
            onBack = {},
            onSyncNow = {},
        )
    }
}
