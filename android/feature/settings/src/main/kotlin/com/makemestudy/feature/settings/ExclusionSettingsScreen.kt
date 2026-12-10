package com.makemestudy.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.makemestudy.core.designsystem.theme.MakeMeStudyTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ExclusionSettingsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExclusionSettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ExclusionSettingsScreen(
        uiState = uiState,
        onBack = onBack,
        onQueryChange = viewModel::setQuery,
        onToggle = viewModel::setExcluded,
        modifier = modifier,
    )
}

@Composable
fun ExclusionSettingsScreen(
    uiState: ExclusionSettingsUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onToggle: (AppRow, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                TextButton(onClick = onBack) { Text("戻る") }
                Text("除外アプリ", style = MaterialTheme.typography.titleLarge)
            }
            when (uiState) {
                ExclusionSettingsUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                is ExclusionSettingsUiState.Ready -> AppList(uiState, onQueryChange, onToggle)
            }
        }
    }
}

@Composable
private fun AppList(
    state: ExclusionSettingsUiState.Ready,
    onQueryChange: (String) -> Unit,
    onToggle: (AppRow, Boolean) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item {
            Text(
                text = "オンにしたアプリは、使っても時間が減らず、時間切れのときも使えます。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.blocked) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Text(
                        text = "時間切れの間は、除外アプリを増やせません（外すことはできます）。",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                label = { Text("アプリを探す") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        }
        items(state.apps, key = { it.packageName }) { row ->
            AppRowItem(row = row, onToggle = { onToggle(row, it) })
        }
    }
}

@Composable
private fun AppRowItem(row: AppRow, onToggle: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    ) {
        AppIcon(row.packageName)
        Spacer(Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(row.label, style = MaterialTheme.typography.bodyLarge)
            if (row.locked) {
                Text(
                    text = "常に使えます",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = row.excluded, onCheckedChange = onToggle, enabled = row.toggleEnabled)
    }
}

/** アプリのアイコン。読み込みに時間がかかるので、表示されてから裏で読み込む */
@Composable
private fun AppIcon(packageName: String) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(initialValue = null, packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(packageName).toBitmap(width = 96, height = 96).asImageBitmap()
            }.getOrNull()
        }
    }
    Box(Modifier.size(40.dp)) {
        icon?.let { Image(bitmap = it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
    }
}

@Preview(showBackground = true)
@Composable
private fun ExclusionSettingsScreenPreview() {
    MakeMeStudyTheme(dynamicColor = false) {
        ExclusionSettingsScreen(
            uiState = ExclusionSettingsUiState.Ready(
                apps = listOf(
                    AppRow("a", "設定", excluded = true, locked = true, toggleEnabled = false),
                    AppRow("b", "地図", excluded = true, locked = false, toggleEnabled = true),
                    AppRow("c", "動画", excluded = false, locked = false, toggleEnabled = false),
                ),
                query = "",
                blocked = true,
            ),
            onBack = {},
            onQueryChange = {},
            onToggle = { _, _ -> },
        )
    }
}
