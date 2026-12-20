package com.makemestudy.guard.overlay

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.makemestudy.core.data.repository.QuestionRepository
import com.makemestudy.core.data.repository.SpeechSettingsRepository
import com.makemestudy.core.data.repository.TimeAccountRepository
import com.makemestudy.core.designsystem.theme.MakeMeStudyTheme
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.feature.quiz.QuizContent
import com.makemestudy.feature.quiz.QuizViewModel
import java.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** ブロック画面で表示しているもの */
internal sealed interface BlockMode {
    data object Menu : BlockMode

    /** @property session 問題セットごとに変わる番号。新しい ViewModel を作るために使う */
    data class Quiz(val tier: RecoveryTier, val session: Int) : BlockMode
}

/**
 * ブロック画面を、他のアプリの上に重ねて表示する（[OverlayWindow]）。
 */
internal class BlockOverlay(
    private val context: Context,
    private val questionRepository: QuestionRepository,
    private val timeAccountRepository: TimeAccountRepository,
    private val speechSettings: SpeechSettingsRepository,
    private val economy: TimeEconomy,
    private val clock: Clock,
) {
    private val window = OverlayWindow(context) { OverlayContent() }
    private var sessionCounter = 0

    private val mode = MutableStateFlow<BlockMode>(BlockMode.Menu)

    /** 問題を解いている途中か（途中なら、残高が回復しても閉じない） */
    private val _quizOpen = MutableStateFlow(false)
    val quizOpen: StateFlow<Boolean> = _quizOpen.asStateFlow()

    fun show() = window.show()

    fun hide() {
        window.hide()
        setMode(BlockMode.Menu)
    }

    private fun setMode(newMode: BlockMode) {
        mode.value = newMode
        _quizOpen.value = newMode is BlockMode.Quiz
    }

    @Composable
    private fun OverlayContent() {
        val currentMode by mode.collectAsStateWithLifecycle()
        // サービスの中では hiltViewModel() が使えないので、必要なものを渡して自分で作る
        val blockViewModel: BlockViewModel = viewModel(
            factory = viewModelFactory {
                initializer { BlockViewModel(timeAccountRepository, economy, questionRepository) }
            },
        )
        val blockState by blockViewModel.uiState.collectAsStateWithLifecycle()

        MakeMeStudyTheme {
            Surface(color = MaterialTheme.colorScheme.background) {
                val modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                when (val m = currentMode) {
                    BlockMode.Menu -> blockState?.let { state ->
                        BlockScreen(
                            state = state,
                            onStartQuiz = { tier -> setMode(BlockMode.Quiz(tier, ++sessionCounter)) },
                            onRequestBorrow = blockViewModel::requestBorrow,
                            onConfirmBorrow = blockViewModel::confirmBorrow,
                            onCancelBorrow = blockViewModel::cancelBorrow,
                            onCall = { launch(Intent(Intent.ACTION_DIAL)) },
                            onOpenApp = {
                                context.packageManager.getLaunchIntentForPackage(context.packageName)?.let(::launch)
                            },
                            modifier = modifier,
                        )
                    }

                    is BlockMode.Quiz -> {
                        // サービスの中では hiltViewModel() が使えないので、必要なものを渡して自分で作る
                        val viewModel: QuizViewModel = viewModel(
                            key = "quiz-${m.session}",
                            factory = viewModelFactory {
                                initializer {
                                    QuizViewModel(
                                        m.tier,
                                        questionRepository,
                                        timeAccountRepository,
                                        speechSettings,
                                        economy,
                                        clock,
                                    )
                                }
                            },
                        )
                        QuizContent(
                            viewModel = viewModel,
                            onExit = { setMode(BlockMode.Menu) },
                            exitLabel = "閉じる",
                            modifier = modifier,
                        )
                    }
                }
            }
        }
    }

    private fun launch(intent: Intent) {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
