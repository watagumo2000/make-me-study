package com.makemestudy.guard.overlay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makemestudy.core.data.repository.QuestionRepository
import com.makemestudy.core.data.repository.TimeAccountRepository
import com.makemestudy.core.domain.economy.BorrowResult
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.model.RecoveryTier
import kotlin.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 緊急借入の選択肢1つ */
internal data class BorrowOption(
    val amount: Duration,
    /** 借りたときに増える借金（利子込み） */
    val debtAdded: Duration,
    /** 今日の上限の範囲内か */
    val available: Boolean,
)

internal data class BlockUiState(
    val debt: Duration,
    val borrowableToday: Duration,
    val borrowOptions: List<BorrowOption>,
    /** 確認中の借入。null なら確認していない */
    val confirming: BorrowOption?,
    val dailyInterestPercent: Int,
    /** 回復メニューの量ごとの、全問正解でもらえる時間の目安 */
    val rewardEstimates: Map<RecoveryTier, Duration> = emptyMap(),
) {
    val hasDebt: Boolean get() = debt > Duration.ZERO
}

/**
 * ブロック画面（回復メニュー）の ViewModel。
 * 借入は取り消せないので、「選ぶ → 確認 → 借りる」の2段階にする。
 */
internal class BlockViewModel(
    private val timeAccountRepository: TimeAccountRepository,
    private val economy: TimeEconomy,
    questionRepository: QuestionRepository,
) : ViewModel() {

    private val confirming = MutableStateFlow<BorrowOption?>(null)

    private val rewardEstimates = flow { emit(questionRepository.estimatedRewards()) }
        .onStart { emit(emptyMap()) }

    val uiState: StateFlow<BlockUiState?> = combine(
        timeAccountRepository.account,
        confirming,
        rewardEstimates,
    ) { account, confirming, estimates ->
        val borrowable = timeAccountRepository.borrowableToday()
        BlockUiState(
            debt = account.debt,
            borrowableToday = borrowable,
            borrowOptions = economy.borrowOptions.map { amount ->
                BorrowOption(amount, economy.loanDebtFor(amount), available = amount <= borrowable)
            },
            confirming = confirming,
            dailyInterestPercent = economy.dailyInterestPercent,
            rewardEstimates = estimates,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun requestBorrow(option: BorrowOption) {
        if (option.available) confirming.value = option
    }

    fun cancelBorrow() {
        confirming.value = null
    }

    fun confirmBorrow() {
        val option = confirming.value ?: return
        viewModelScope.launch {
            when (timeAccountRepository.borrow(option.amount)) {
                // 残高が増えるので、ブロック画面は時間の監視サービスが自動で閉じる
                is BorrowResult.Success -> confirming.value = null
                // 上限を超えていた（別の画面で先に借りていたなど）：選び直してもらう
                is BorrowResult.Rejected -> confirming.value = null
            }
        }
    }
}
