package com.makemestudy.feature.quiz

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.makemestudy.core.designsystem.format.title
import com.makemestudy.core.designsystem.format.toClockText
import com.makemestudy.core.designsystem.theme.MakeMeStudyTheme
import com.makemestudy.core.domain.quiz.BLANK
import com.makemestudy.core.domain.quiz.PresentedQuestion
import com.makemestudy.core.domain.quiz.TranslationScore
import com.makemestudy.core.domain.quiz.alternativeSentences
import com.makemestudy.core.domain.quiz.completedSentence
import com.makemestudy.core.model.Passage
import com.makemestudy.core.model.Question
import com.makemestudy.core.model.QuestionType
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.Skill
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * アプリ内（画面遷移）で使う出題画面の入口。
 * [tier] を ViewModel の組み立て（assisted injection）に渡す。
 */
@Composable
fun QuizRoute(
    tier: RecoveryTier,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: QuizViewModel = hiltViewModel<QuizViewModel, QuizViewModel.Factory>(
        creationCallback = { factory -> factory.create(tier) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 戻るボタンで、答えた分の時間をなくさないようにする（1問以上答えていれば、受け取ってから結果を出す）
    BackHandler {
        if ((uiState as? QuizUiState.Answering)?.canStop == true) viewModel.stop() else onExit()
    }
    QuizContent(viewModel = viewModel, onExit = onExit, modifier = modifier)
}

/**
 * ViewModel と画面をつなぐ部分。
 * ブロック画面（アプリの外に重ねて表示する画面）からも使えるよう、戻るボタンの処理（BackHandler）を含めない。
 *
 * @param exitLabel 結果画面で「戻る」ボタンに出す文字
 */
@Composable
fun QuizContent(
    viewModel: QuizViewModel,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    exitLabel: String = "ホームに戻る",
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val autoSpeak by viewModel.autoSpeak.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val speaker = rememberEnglishSpeaker()
    val answering = uiState as? QuizUiState.Answering
    val spokenWord = answering?.spokenWord
    val listening = answering?.takeIf { it.isListening }
    fun playListening(state: QuizUiState.Answering, rate: Float) =
        speaker.play(state.question.listeningScript(), state.voiceSeed, rate)

    // 問題が変わったら、前の読み上げを止める。リスニングは問題が出たら流し、答えたら止める。
    // 単語は、自動なら読み上げる（日本語 → 英語 は答えたあと）
    LaunchedEffect(answering?.voiceSeed, spokenWord, autoSpeak, listening?.isAnswered) {
        speaker.stop()
        when {
            listening != null && !listening.isAnswered -> playListening(listening, listening.examRate())
            autoSpeak && spokenWord != null -> speaker.speak(spokenWord)
        }
    }
    QuizScreen(
        uiState = uiState,
        actions = QuizActions(
            onSelectChoice = viewModel::selectChoice,
            onGiveUp = viewModel::giveUp,
            onStop = viewModel::stop,
            onPlaceToken = viewModel::placeToken,
            onRemoveToken = viewModel::removeToken,
            onSubmitOrder = viewModel::submitOrder,
            onUpdateTranslation = viewModel::updateTranslation,
            onCheckTranslation = viewModel::checkTranslation,
            onSelectScore = viewModel::selectScore,
            onToggleGuessed = viewModel::toggleGuessed,
            onShareForReview = { (uiState as? QuizUiState.Answering)?.let { shareForReview(context, it) } },
            onNext = viewModel::next,
            onRetry = viewModel::start,
            onSpeak = speaker::speak,
            onSetAutoSpeak = viewModel::setAutoSpeak,
            onReplay = {
                // 音量が0などで聞こえなかったときは、聞き直しの回数に入れない
                if (listening != null && (speaker.problem != null || viewModel.replay())) {
                    playListening(listening, listening.examRate())
                }
            },
            onListenAgain = { slow ->
                listening?.let { playListening(it, if (slow) SLOW_RATE else it.examRate()) }
            },
            onExit = onExit,
        ),
        modifier = modifier,
        exitLabel = exitLabel,
        speech = SpeechUiState(
            autoSpeak = autoSpeak,
            problem = speaker.problem,
            isPlaying = speaker.isPlaying,
            accents = speaker.accents,
        ),
    )
}

private fun QuizUiState.Answering.examRate(): Float = listeningRate(question.question.level, voiceSeed)

/** 出題画面で起きる操作。引数が多くなりすぎないよう、まとめて渡す */
data class QuizActions(
    val onSelectChoice: (Int) -> Unit = {},
    val onGiveUp: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onPlaceToken: (Int) -> Unit = {},
    val onRemoveToken: (Int) -> Unit = {},
    val onSubmitOrder: () -> Unit = {},
    val onUpdateTranslation: (String) -> Unit = {},
    val onCheckTranslation: () -> Unit = {},
    val onSelectScore: (Int) -> Unit = {},
    val onToggleGuessed: () -> Unit = {},
    val onShareForReview: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSpeak: (String) -> Unit = {},
    val onSetAutoSpeak: (Boolean) -> Unit = {},
    /** リスニング：答える前に聞き直す */
    val onReplay: () -> Unit = {},
    /** リスニング：答えたあとに聞く（true ならゆっくり） */
    val onListenAgain: (Boolean) -> Unit = {},
    val onExit: () -> Unit = {},
)

/**
 * 発音の読み上げ。
 *
 * @property autoSpeak 自動で読み上げる
 * @property problem 読み上げられない理由（音声が入っていない、音量が0など）
 * @property isPlaying 読み上げている途中
 * @property accents リスニングの、話し手ごとの国（質問、返事の順）
 */
data class SpeechUiState(
    val autoSpeak: Boolean = false,
    val problem: String? = null,
    val isPlaying: Boolean = false,
    val accents: List<String> = emptyList(),
)

/**
 * 英訳・和訳の答えを、共有メニューでほかのアプリ（Claude など）に送って採点してもらう。
 * ブロック画面（サービスの中）から呼ばれても開けるよう、新しいタスクとして開く
 */
private fun shareForReview(context: Context, state: QuizUiState.Answering) {
    val text = TranslationReviewRequest.build(state.question.question, state.written)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "採点を頼むアプリ").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun QuizScreen(
    uiState: QuizUiState,
    actions: QuizActions,
    modifier: Modifier = Modifier,
    exitLabel: String = "ホームに戻る",
    speech: SpeechUiState = SpeechUiState(),
) {
    Scaffold(modifier = modifier) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                // キーボードが出ている間は、その上の部分だけを使う（「答え合わせ」ボタンが隠れないように）
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            when (uiState) {
                QuizUiState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                QuizUiState.NoQuestions -> NoQuestions(actions.onExit)
                is QuizUiState.Answering -> Answering(uiState, speech, actions)
                is QuizUiState.Finished -> Finished(uiState, actions, exitLabel)
            }
        }
    }
}

@Composable
private fun Answering(state: QuizUiState.Answering, speech: SpeechUiState, actions: QuizActions) {
    val question = state.question.question
    val passage = question.passage
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        QuizHeader(state, actions.onExit, actions.onStop)
        if (passage == null) {
            QuestionArea(state, speech, actions, Modifier.weight(1f))
        } else {
            // 長文：上に本文、下に設問。どちらも別々にスクロールできるので、本文を見ながら答えられる
            val blank = question.prompt.takeIf { question.type == QuestionType.TEXT_COMPLETION }
            PassageCard(passage, highlight = blank, modifier = Modifier.weight(1f))
            QuestionArea(state, speech, actions, Modifier.weight(1f))
        }
    }
}

@Composable
private fun QuizHeader(state: QuizUiState.Answering, onExit: () -> Unit, onStop: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        state.isTranslation && state.endless -> "${state.tier.title()}　${state.questionNumber}文目"
                        state.endless ->
                            "${state.tier.title()}　${state.questionNumber}問目（正解 ${state.correctCount}）"
                        else -> "${state.tier.title()}　${state.questionNumber} / ${state.questionCount}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                // 問題によってもらえる時間が変わるので、答える前に見せる
                Text(
                    text = "この問題 +${state.reward.toClockText()}" + if (state.streakBonus) "（連続正解ボーナス中）" else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            // 「好きなだけ」で1問以上答えていれば、やめても答えた分の時間はもらえる
            if (state.canStop) {
                TextButton(onClick = onStop) { Text("終わる") }
            } else {
                TextButton(onClick = onExit) { Text("やめる") }
            }
        }
        // 「好きなだけ」は終わりがないので、進み具合の帯は出さない
        if (!state.endless) {
            LinearProgressIndicator(
                progress = {
                    val done = state.questionNumber - 1 + if (state.isAnswered) 1 else 0
                    done.toFloat() / state.questionCount
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 長文の本文。[highlight]（長文穴埋めの空欄 "[1]" など）があれば、本文の中で目立たせる */
@Composable
private fun PassageCard(passage: Passage, highlight: String?, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = modifier.fillMaxWidth(),
    ) {
        // 本文が変わったら、スクロール位置を先頭に戻す
        key(passage.id) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = passage.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = highlighted(
                        passage.text,
                        highlight,
                        SpanStyle(
                            background = MaterialTheme.colorScheme.tertiaryContainer,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            fontWeight = FontWeight.Bold,
                        ),
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

private fun highlighted(text: String, target: String?, style: SpanStyle): AnnotatedString {
    if (target.isNullOrEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        var start = 0
        while (true) {
            val found = text.indexOf(target, start)
            if (found < 0) break
            append(text.substring(start, found))
            pushStyle(style)
            append(" $target ")
            pop()
            start = found + target.length
        }
        append(text.substring(start))
    }
}

@Composable
private fun QuestionArea(
    state: QuizUiState.Answering,
    speech: SpeechUiState,
    actions: QuizActions,
    modifier: Modifier = Modifier,
) {
    val question = state.question.question
    // 問題が変わったら、スクロール位置を先頭に戻す
    key(question.id) {
        Column(
            modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = question.type.instruction(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = if (question.passage == null) 16.dp else 0.dp),
            )
            Text(
                text = when {
                    question.type == QuestionType.TEXT_COMPLETION -> "空欄 ${question.prompt}"
                    state.isListening && !state.isAnswered -> "質問と3つの返事が流れます"
                    else -> question.prompt
                },
                style = when (question.type) {
                    QuestionType.SENTENCE_COMPLETION -> MaterialTheme.typography.headlineSmall
                    QuestionType.WORD_ORDER,
                    QuestionType.TRANSLATION_JA_EN,
                    QuestionType.TRANSLATION_EN_JA,
                    -> MaterialTheme.typography.titleLarge
                    QuestionType.READING_COMPREHENSION,
                    QuestionType.TEXT_COMPLETION,
                    QuestionType.LISTENING_RESPONSE,
                    -> MaterialTheme.typography.titleMedium
                    QuestionType.VOCABULARY_EN_JA,
                    QuestionType.VOCABULARY_JA_EN,
                    -> MaterialTheme.typography.displaySmall
                },
                modifier = Modifier.padding(bottom = 8.dp),
            )
            if (question.type.skill == Skill.VOCABULARY) SpeechButtons(state.spokenWord, speech, actions)
            if (state.isListening) ListeningButtons(state, speech, actions)

            if (state.isTranslation) {
                TranslationArea(state, actions)
            } else if (state.question.isWordOrder) {
                WordOrderArea(state, actions)
            } else {
                state.question.choices.forEachIndexed { index, choice ->
                    ChoiceButton(
                        text = when {
                            !state.isListening -> choice
                            // 本番と同じく、答えるまでは記号だけ
                            state.isAnswered -> "${choiceLetter(index)}. $choice"
                            else -> choiceLetter(index)
                        },
                        note = state.question.noteOf(index),
                        result = when {
                            !state.isAnswered -> ChoiceResult.NONE
                            index == state.question.correctIndex -> ChoiceResult.CORRECT
                            index == state.selectedIndex -> ChoiceResult.WRONG
                            else -> ChoiceResult.NONE
                        },
                        answered = state.isAnswered,
                        onClick = { actions.onSelectChoice(index) },
                    )
                }
                if (state.canGiveUp) {
                    TextButton(onClick = actions.onGiveUp, modifier = Modifier.fillMaxWidth()) {
                        Text("わからない（答えを見る）")
                    }
                }
            }

            if (state.isAnswered && !state.isTranslation) AnswerFeedback(state)
            state.passageTranslation?.let { PassageTranslation(it) }
            if (state.canReportGuess) GuessButton(state.guessed, actions.onToggleGuessed)
            // 英訳・和訳は点を選んだら進める（点は「次へ」で確定する）
            if (state.isAnswered || state.canSubmitScore) {
                Button(onClick = actions.onNext, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(if (state.isLastQuestion) "結果を見る" else state.score?.let { "${it}点で次へ" } ?: "次へ")
                }
                if (state.canStop) {
                    OutlinedButton(onClick = actions.onStop, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text("ここで終わって受け取る（${state.completedCount}問分）")
                    }
                }
            }
        }
    }
}

/** 発音を聞くボタンと、自動で読み上げるかの切り替え。[word] が null（答える前の 日本語 → 英語）なら、まだ聞けない */
@Composable
private fun SpeechButtons(word: String?, speech: SpeechUiState, actions: QuizActions) {
    Column {
        // 文字を大きくしている端末では1行に入らないので、入らない分は次の行に送る
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(onClick = { word?.let(actions.onSpeak) }, enabled = word != null) {
                Text(if (word != null) "🔊 発音" else "🔊 答えたあとに")
            }
            FilterChip(
                selected = speech.autoSpeak,
                onClick = { actions.onSetAutoSpeak(!speech.autoSpeak) },
                label = { Text(if (speech.autoSpeak) "✓ 自動で再生" else "自動で再生") },
            )
        }
        speech.problem?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

/** リスニングの聞き直し。答える前は回数を限って報酬を減らし、答えたあとは何度でも、ゆっくりでも聞ける */
@Composable
private fun ListeningButtons(state: QuizUiState.Answering, speech: SpeechUiState, actions: QuizActions) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (state.isAnswered) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = { actions.onListenAgain(false) }) { Text("🔊 もう一度聞く") }
                FilledTonalButton(onClick = { actions.onListenAgain(true) }) { Text("🔊 ゆっくり") }
            }
            if (speech.accents.isNotEmpty()) {
                Text(
                    text = "声の発音：" + speech.accents.zip(listOf("質問", "返事")) { country, part ->
                        "$part ${accentLabel(country)}"
                    }.joinToString("・"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            // 音が出なかったときの聞き直しは、回数に入らない
            val free = speech.problem != null
            FilledTonalButton(onClick = actions.onReplay, enabled = !speech.isPlaying && (free || state.canReplay)) {
                Text(
                    when {
                        speech.isPlaying -> "🔊 再生中…"
                        free -> "🔊 もう一度流す"
                        state.canReplay -> "🔊 聞き直す（あと${state.maxReplays - state.replays}回）"
                        else -> "聞き直しは終わりです"
                    },
                )
            }
            Text(
                text = "本番は1回しか聞けません。聞き直すと、もらえる時間が少し減ります",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        speech.problem?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

/**
 * 語順並べ替え。下の語句をタップすると、上の文の最後に置かれる。
 * 置いた語句をタップすると、下に戻る（まちがえて置いても直せる）。
 */
@Composable
private fun WordOrderArea(state: QuizUiState.Answering, actions: QuizActions) {
    val tokens = state.question.choices
    val sentenceBorder = when (state.result) {
        null -> MaterialTheme.colorScheme.outline
        true -> MaterialTheme.colorScheme.primary
        false -> MaterialTheme.colorScheme.error
    }
    OutlinedCard(border = BorderStroke(2.dp, sentenceBorder), modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.arrangement.isEmpty()) {
                Text(
                    text = "下の語句をタップして、文を作りましょう",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            state.arrangement.forEachIndexed { position, tokenIndex ->
                InputChip(
                    selected = true,
                    onClick = { actions.onRemoveToken(position) },
                    enabled = !state.isAnswered,
                    label = { Text(tokens[tokenIndex], style = MaterialTheme.typography.titleMedium) },
                )
            }
            // 文の終わりの記号は、語句につけずにいつも最後に出す
            if (state.arrangement.isNotEmpty()) {
                Text(
                    text = state.question.endMark,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        }
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.remainingTokens.forEach { tokenIndex ->
            AssistChip(
                onClick = { actions.onPlaceToken(tokenIndex) },
                label = { Text(tokens[tokenIndex], style = MaterialTheme.typography.titleMedium) },
            )
        }
    }
    if (!state.isAnswered) {
        Button(
            onClick = actions.onSubmitOrder,
            enabled = state.canSubmitOrder,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text("答え合わせ")
        }
    }
}

/**
 * 英訳・和訳。訳を書いて答え合わせ → 模範訳と見比べて、10点満点で採点する。
 * 見比べるところで、Claude などに送って点をつけてもらうこともできる
 */
@Composable
private fun TranslationArea(state: QuizUiState.Answering, actions: QuizActions) {
    val question = state.question.question
    val toEnglish = question.type == QuestionType.TRANSLATION_JA_EN
    if (!state.revealed && !state.isAnswered) {
        OutlinedTextField(
            value = state.written,
            onValueChange = actions.onUpdateTranslation,
            label = { Text(if (toEnglish) "英語で書く" else "日本語で書く") },
            minLines = 3,
            // 英訳なら英語のキーボードを出してもらう（キーボードアプリが対応していれば）
            keyboardOptions = KeyboardOptions(
                capitalization = if (toEnglish) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
                hintLocales = LocaleList(if (toEnglish) "en" else "ja"),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = actions.onCheckTranslation,
            enabled = state.canCheckTranslation,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text("答え合わせ")
        }
        if (!state.canCheckTranslation) {
            Text(
                text = "訳を書くと答え合わせできます（点数に関係なく、書けば時間は満額もらえます）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = actions.onGiveUp, modifier = Modifier.fillMaxWidth()) {
            Text("わからない（答えを見る）")
        }
        return
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.written.isNotBlank()) {
                SmallLabel("あなたの訳")
                Text(state.written.trim(), style = MaterialTheme.typography.bodyLarge)
            }
            SmallLabel("模範訳")
            Text(question.answer, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (question.explanation.isNotBlank()) {
                Text(question.explanation, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (state.written.isNotBlank()) {
        OutlinedButton(onClick = actions.onShareForReview, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Claude に採点してもらう")
        }
    }
    if (state.canScore) ScorePicker(state.score, actions.onSelectScore)
}

/** 10点満点の点を選ぶ。選ぶと、その点の目安を下に出す */
@Composable
private fun ScorePicker(selected: Int?, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallLabel("何点？（10点満点）")
        (TranslationScore.MIN..TranslationScore.MAX).chunked(SCORES_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { score ->
                    val modifier = Modifier.weight(1f).height(48.dp)
                    // 幅が狭いので、ボタンの中の余白をなくして「10」も1行に収める
                    if (score == selected) {
                        Button({ onSelect(score) }, modifier, contentPadding = PaddingValues(0.dp)) { Text("$score") }
                    } else {
                        FilledTonalButton({ onSelect(score) }, modifier, contentPadding = PaddingValues(0.dp)) {
                            Text("$score")
                        }
                    }
                }
            }
        }
        Text(
            text = selected?.let(TranslationScore::bandOf)?.let { "${it.label()}：${it.description}" }
                ?: "言い回しが模範訳とちがっても、意味と文法が合っていれば高い点でOK。点が低い文ほど、早くまた出ます",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val SCORES_PER_ROW = 5

@Composable
private fun SmallLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
}

private enum class ChoiceResult { NONE, CORRECT, WRONG }

/** 選択肢。答えたあとは押せなくなり、結果の色と、選択肢の意味 [note] を見せる */
@Composable
private fun ChoiceButton(text: String, note: String?, result: ChoiceResult, answered: Boolean, onClick: () -> Unit) {
    // 読解の選択肢は文になることがあるので、高さは最低56dpで、長ければ折り返して伸ばす
    val modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
    val colors = MaterialTheme.colorScheme
    when {
        !answered -> OutlinedButton(onClick = onClick, modifier = modifier) {
            Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
        result == ChoiceResult.CORRECT -> ResultLabel("✓ $text", note, colors.primaryContainer, modifier)
        result == ChoiceResult.WRONG -> ResultLabel("✗ $text", note, colors.errorContainer, modifier)
        // 選ばなかった選択肢も、意味を読めるように「押せない灰色」にはしない
        else -> ResultLabel(text, note, colors.surfaceContainerLow, modifier, FontWeight.Normal)
    }
}

@Composable
private fun ResultLabel(
    text: String,
    note: String?,
    color: Color,
    modifier: Modifier,
    fontWeight: FontWeight = FontWeight.SemiBold,
) {
    Card(colors = CardDefaults.cardColors(containerColor = color), modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = fontWeight,
                textAlign = TextAlign.Center,
            )
            if (note != null) {
                Text(text = note, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun AnswerFeedback(state: QuizUiState.Answering) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = when {
                    state.isCorrect -> "正解！"
                    state.gaveUp -> "正解は「${state.question.question.answer}」。次に出るときに覚えていれば大丈夫"
                    else -> "不正解… 正解は「${state.question.question.answer}」"
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (state.isCorrect) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            AnswerDetails(state.question.question)
        }
    }
}

/** 答えたあとに見せる情報：完成した英文、日本語訳、ほかの正しい並び、解説（データにあるものだけ） */
@Composable
private fun AnswerDetails(question: Question) {
    question.completedSentence?.let { sentence ->
        SmallLabel("完成した文")
        // 穴埋めは、空欄に入った語を太字にする
        val blankAt = question.prompt.indexOf(BLANK)
        val text = buildAnnotatedString {
            append(sentence)
            if (question.type == QuestionType.SENTENCE_COMPLETION && blankAt >= 0) {
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), blankAt, blankAt + question.answer.length)
            }
        }
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
    if (question.alternativeSentences.isNotEmpty()) {
        SmallLabel("この並びも正解")
        question.alternativeSentences.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
    question.translation?.let {
        SmallLabel(if (question.passage == null) "日本語訳" else "設問の訳")
        Text(it, style = MaterialTheme.typography.bodyMedium)
    }
    if (question.explanation.isNotBlank()) {
        SmallLabel("解説")
        Text(question.explanation, style = MaterialTheme.typography.bodyMedium)
    }
}

/** 本文の日本語訳。長いので、押したときだけ開く */
@Composable
private fun PassageTranslation(translation: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { open = !open }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        Text(if (open) "本文の日本語訳を閉じる" else "本文の日本語訳を見る")
    }
    if (open) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Text(translation, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
        }
    }
}

/** 正解した問題を「勘で当たった」と申告するボタン。もう一度押すと取り消す */
@Composable
private fun GuessButton(guessed: Boolean, onToggle: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val modifier = Modifier.fillMaxWidth().height(48.dp)
        if (guessed) {
            FilledTonalButton(onToggle, modifier) { Text("✓ 勘で当たった（押すと取り消し）") }
            Text(
                text = "まちがえた問題と同じように、早めにもう一度出します。もらえる時間は変わりません",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            TextButton(onToggle, modifier) { Text("勘で当たった") }
        }
    }
}

@Composable
private fun Finished(state: QuizUiState.Finished, actions: QuizActions, exitLabel: String) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = if (state.tier == RecoveryTier.TRANSLATION) {
                "${state.questionCount}文" + state.averageScore?.let { "　平均 %.1f点".format(it) }.orEmpty()
            } else {
                "${state.questionCount}問中 ${state.correctCount}問 正解" +
                    if (state.guessedCount > 0) "（うち勘 ${state.guessedCount}問）" else ""
            },
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = "+${state.earned.toClockText()}",
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text("回復しました", style = MaterialTheme.typography.titleMedium)
        if (state.repaid > Duration.ZERO) {
            Text(
                text = "うち ${state.repaid.toClockText()} は借金の返済に回りました",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        Text("残高 ${state.balanceAfter.toClockText()}", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(24.dp))
        Button(onClick = actions.onRetry, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("もう一度") }
        OutlinedButton(onClick = actions.onExit, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(exitLabel)
        }
    }
}

@Composable
private fun NoQuestions(onExit: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text("出せる問題がありません", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = onExit) { Text("戻る") }
    }
}

private fun QuestionType.instruction(): String = when (this) {
    QuestionType.VOCABULARY_EN_JA -> "意味として正しいものは？"
    QuestionType.VOCABULARY_JA_EN -> "英語で言うと？"
    QuestionType.SENTENCE_COMPLETION -> "空欄に入るものは？"
    QuestionType.WORD_ORDER -> "日本語に合うように並べかえましょう"
    QuestionType.TEXT_COMPLETION -> "本文の空欄に入るものは？"
    QuestionType.READING_COMPREHENSION -> "本文を読んで答えましょう"
    QuestionType.LISTENING_RESPONSE -> "合う返事を選びましょう"
    QuestionType.TRANSLATION_JA_EN -> "英語に訳しましょう"
    QuestionType.TRANSLATION_EN_JA -> "日本語に訳しましょう"
}

private val previewQuestion = Question(
    id = "preview",
    type = QuestionType.SENTENCE_COMPLETION,
    level = 1,
    prompt = "I am looking forward to _____ you.",
    choices = listOf("seeing", "see", "saw", "be seen"),
    answerIndex = 0,
    explanation = "look forward to の to は前置詞なので、後ろは動名詞 seeing。",
)

@Preview(showBackground = true)
@Composable
private fun AnsweringPreview() {
    MakeMeStudyTheme(dynamicColor = false) {
        QuizScreen(
            uiState = QuizUiState.Answering(
                tier = RecoveryTier.MEDIUM,
                questionNumber = 2,
                questionCount = 5,
                question = PresentedQuestion(previewQuestion, previewQuestion.choices, correctIndex = 0),
                reward = 2.minutes + 30.seconds,
                selectedIndex = 1,
                result = false,
                correctCount = 1,
            ),
            actions = QuizActions(),
        )
    }
}

private val previewWordOrder = Question(
    id = "preview-w",
    type = QuestionType.WORD_ORDER,
    level = 1,
    prompt = "私は京都に行ったことがありません。",
    choices = listOf("I", "have", "never", "been", "to", "Kyoto."),
    answerIndex = 0,
    explanation = "have never been to ～ で「～に行ったことがない」。",
)

@Preview(showBackground = true)
@Composable
private fun WordOrderPreview() {
    MakeMeStudyTheme(dynamicColor = false) {
        QuizScreen(
            uiState = QuizUiState.Answering(
                tier = RecoveryTier.SMALL,
                questionNumber = 1,
                questionCount = 1,
                question = PresentedQuestion(
                    previewWordOrder,
                    listOf("been", "I", "Kyoto", "never", "to", "have"),
                    correctIndex = -1,
                ),
                reward = 5.minutes,
                arrangement = listOf(1, 5),
                correctCount = 0,
            ),
            actions = QuizActions(),
        )
    }
}

private val previewReading = Question(
    id = "preview-r",
    type = QuestionType.TEXT_COMPLETION,
    level = 1,
    prompt = "[1]",
    choices = listOf("closed", "opened", "cleaned", "visited"),
    answerIndex = 0,
    explanation = "清掃のため休館する、という内容。",
    passage = Passage(
        id = "preview-p",
        level = 1,
        title = "Notice（お知らせ）",
        text = "City Library\nNotice to All Visitors\n\nThe library will be [1] on Monday, March 3, for cleaning.",
        questionCount = 3,
    ),
)

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun PassagePreview() {
    MakeMeStudyTheme(dynamicColor = false) {
        QuizScreen(
            uiState = QuizUiState.Answering(
                tier = RecoveryTier.LARGE,
                questionNumber = 1,
                questionCount = 6,
                question = PresentedQuestion(previewReading, previewReading.choices, correctIndex = 0),
                reward = 6.minutes + 40.seconds,
                correctCount = 0,
            ),
            actions = QuizActions(),
        )
    }
}

private val previewTranslation = Question(
    id = "preview-t~ja-en",
    type = QuestionType.TRANSLATION_JA_EN,
    level = 2,
    prompt = "ご都合のよい日をお知らせいただけますか。",
    choices = listOf("Could you let me know which day is convenient for you?"),
    answerIndex = 0,
    explanation = "let me know ～ で「～を知らせる」。which day is convenient for you は間接疑問。",
)

@Preview(showBackground = true)
@Composable
private fun TranslationPreview() {
    MakeMeStudyTheme(dynamicColor = false) {
        QuizScreen(
            uiState = QuizUiState.Answering(
                tier = RecoveryTier.TRANSLATION,
                questionNumber = 1,
                questionCount = 3,
                question = PresentedQuestion(previewTranslation, previewTranslation.choices, correctIndex = 0),
                reward = 9.minutes,
                written = "Could you tell me what day is good for you?",
                revealed = true,
                score = 8,
                correctCount = 0,
                endless = true,
            ),
            actions = QuizActions(),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun FinishedPreview() {
    MakeMeStudyTheme(dynamicColor = false) {
        QuizScreen(
            uiState = QuizUiState.Finished(
                tier = RecoveryTier.MEDIUM,
                correctCount = 4,
                questionCount = 5,
                earned = 12.minutes + 36.seconds,
                repaid = 3.minutes,
                balanceAfter = 22.minutes,
            ),
            actions = QuizActions(),
        )
    }
}

/** 答えたあとの画面 */
@Composable
private fun AnsweredPreview(question: Question, selectedIndex: Int) {
    MakeMeStudyTheme(dynamicColor = false) {
        QuizScreen(
            uiState = QuizUiState.Answering(
                tier = RecoveryTier.MEDIUM,
                questionNumber = 1,
                questionCount = 5,
                question = PresentedQuestion(question, question.choices, question.answerIndex),
                reward = 3.minutes,
                selectedIndex = selectedIndex,
                result = selectedIndex == question.answerIndex,
                correctCount = 0,
            ),
            actions = QuizActions(),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AnsweredWordPreview() = AnsweredPreview(
    Question(
        id = "preview-aw",
        type = QuestionType.VOCABULARY_EN_JA,
        level = 2,
        prompt = "postpone",
        choices = listOf("延期する", "見積もる", "承認する", "雇う"),
        answerIndex = 0,
        explanation = "postpone は「延期する」。postpone the meeting（会議を延期する）",
        choiceNotes = listOf("postpone", "estimate", "approve", "hire"),
    ),
    selectedIndex = 1,
)

@Preview(showBackground = true)
@Composable
private fun AnsweredGrammarPreview() = AnsweredPreview(
    Question(
        id = "preview-ag",
        type = QuestionType.SENTENCE_COMPLETION,
        level = 2,
        prompt = "_____ the rain, the game was not canceled.",
        choices = listOf("Despite", "Although", "Because", "However"),
        answerIndex = 0,
        explanation = "後ろが名詞 the rain なので、前置詞 Despite。",
        translation = "雨にもかかわらず、試合は中止になりませんでした。",
        choiceNotes = listOf("～にもかかわらず（後ろは名詞）", "～だけれども（後ろは文）", "～なので（後ろは文）", "しかし（副詞）"),
    ),
    selectedIndex = 0,
)

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun AnsweredReadingPreview() = AnsweredPreview(
    Question(
        id = "preview-ar",
        type = QuestionType.READING_COMPREHENSION,
        level = 1,
        prompt = "Why will the library be closed?",
        choices = listOf("For cleaning", "For a holiday", "For a book sale", "For a meeting"),
        answerIndex = 0,
        explanation = "「closed on Monday, March 3, for cleaning」とある。",
        translation = "図書館はなぜ休館しますか。",
        choiceNotes = listOf("清掃のため", "祝日のため", "本の販売会のため", "会議のため"),
        passage = Passage(
            id = "preview-p2",
            level = 1,
            title = "Notice（お知らせ）",
            text = "City Library\n\nThe library will be closed on Monday, March 3, for cleaning.",
            questionCount = 1,
            translation = "市立図書館\n\n3月3日（月）は清掃のため休館します。",
        ),
    ),
    selectedIndex = 0,
)
