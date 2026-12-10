package com.makemestudy.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.makemestudy.core.designsystem.theme.MakeMeStudyTheme

/**
 * 画面の入口。ViewModel から状態を受け取り、描画だけを行う [HomeScreen] に渡す。
 * こう分けておくと、[HomeScreen] は ViewModel なしでプレビューやテストができる。
 */
@Composable
fun HomeRoute(modifier: Modifier = Modifier, viewModel: HomeViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(uiState = uiState, modifier = modifier)
}

@Composable
fun HomeScreen(uiState: HomeUiState, modifier: Modifier = Modifier) {
    Scaffold(modifier = modifier) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "make-me-study",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = uiState.phaseLabel,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Card {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "進み具合 ${uiState.completedCount} / ${uiState.checklist.size}",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.height(8.dp))
                    uiState.checklist.forEach { item ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (item.done) "✅" else "⬜")
                            Text(item.title, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    MakeMeStudyTheme(dynamicColor = false) {
        HomeScreen(
            uiState = HomeUiState(
                phaseLabel = "プレビュー",
                checklist = listOf(
                    ChecklistItem("終わった作業", done = true),
                    ChecklistItem("まだの作業", done = false),
                ),
            ),
        )
    }
}
