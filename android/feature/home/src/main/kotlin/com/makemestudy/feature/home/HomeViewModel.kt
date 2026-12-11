package com.makemestudy.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makemestudy.core.data.apps.InstalledAppsSource
import com.makemestudy.core.data.di.IoDispatcher
import com.makemestudy.core.data.repository.GuardStatusRepository
import com.makemestudy.core.data.repository.QuestionRepository
import com.makemestudy.core.data.repository.TimeAccountRepository
import com.makemestudy.core.data.usage.UnsavedUsage
import com.makemestudy.core.domain.stats.LedgerHistory
import com.makemestudy.core.domain.stats.StudyStatsCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ホーム画面の状態を持つ ViewModel。
 * Web でいうと「コンポーネントの外にある状態ストア」。画面が回転しても状態が消えない。
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val timeAccountRepository: TimeAccountRepository,
    guardStatusRepository: GuardStatusRepository,
    unsavedUsage: UnsavedUsage,
    questionRepository: QuestionRepository,
    installedApps: InstalledAppsSource,
    @param:IoDispatcher ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    /** 回復メニューの目安。問題データは変わらないので1回だけ計算する（計算が終わるまでは空） */
    private val rewardEstimates = flow { emit(questionRepository.estimatedRewards()) }
        .onStart { emit(emptyMap()) }

    /** 履歴にアプリ名を出すため。PackageManager への問い合わせは重いので、IO スレッドで1回だけ */
    private val appLabels = flow { emit(installedApps.launchableApps().associate { it.packageName to it.label }) }
        .flowOn(ioDispatcher)
        .onStart { emit(emptyMap()) }

    /**
     * 最近の履歴。使用時間は30秒ごとに保存しているので、多めに読んでから続けて使った分をまとめる
     * （[LedgerHistory]）
     */
    private val recentHistory = timeAccountRepository.recentEntries(limit = RECENT_LEDGER_READ_COUNT)
        .map { LedgerHistory.group(it).take(RECENT_ENTRY_COUNT) }

    private val guardState = combine(
        guardStatusRepository.isGuardEnabled,
        guardStatusRepository.isUsageAccessGranted,
        unsavedUsage.amount,
        ::Triple,
    )

    /**
     * 口座・履歴・監視の状態と未保存の使用時間・回復メニューの目安・アプリ名の Flow を合わせて、画面の状態を作る。
     * WhileSubscribed(5秒)：画面が見えなくなって5秒たったら監視を止める（画面回転では止めない）。
     */
    val uiState: StateFlow<HomeUiState> = combine(
        timeAccountRepository.account,
        recentHistory,
        guardState,
        rewardEstimates,
        appLabels,
    ) { account, entries, (guardEnabled, usageAccess, unsaved), estimates, labels ->
        HomeUiState.Ready(
            // 保存は30秒ごとなので、まだ保存していない使用時間も引いて、1秒ごとに減って見えるようにする
            balance = (account.balance - unsaved).coerceAtLeast(Duration.ZERO),
            debt = account.debt,
            recentEntries = entries,
            guardEnabled = guardEnabled,
            usageAccessGranted = usageAccess,
            rewardEstimates = estimates,
            appLabels = labels,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState.Loading,
    )

    init {
        // 毎朝の無料時間を受け取る（同じ日なら何も起きない）。
        // 通常はロック解除のときに時間の監視サービスが受け取るが、監視がオフでも受け取れるよう、ここでも受け取る
        viewModelScope.launch { timeAccountRepository.claimDailyGrant() }
    }

    /** デバッグ版の動作確認用：残高を使い切ってブロック画面を出す */
    fun drainBalanceForDebug() {
        viewModelScope.launch {
            val balance = timeAccountRepository.account.first().balance
            timeAccountRepository.spend(balance, packageName = StudyStatsCalculator.DEBUG_USAGE_NOTE)
        }
    }

    private companion object {
        const val RECENT_ENTRY_COUNT = 20

        /** 30秒ごとの使用が続いても、まとめたあと20行ほど出せるだけ読む（30秒 × 300 ＝ 2時間半ぶん） */
        const val RECENT_LEDGER_READ_COUNT = 300
    }
}
