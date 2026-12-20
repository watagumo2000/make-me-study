package com.makemestudy.guard

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.makemestudy.core.data.apps.InstalledAppsSource
import com.makemestudy.core.data.repository.ExclusionSettingsRepository
import com.makemestudy.core.data.repository.QuestionRepository
import com.makemestudy.core.data.repository.SpeechSettingsRepository
import com.makemestudy.core.data.repository.TimeAccountRepository
import com.makemestudy.core.data.usage.GuardHeartbeat
import com.makemestudy.core.data.usage.UnsavedUsage
import com.makemestudy.core.designsystem.theme.MakeMeStudyTheme
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.model.TimeAccount
import com.makemestudy.guard.overlay.BlockOverlay
import com.makemestudy.guard.overlay.IdleScreen
import com.makemestudy.guard.overlay.OverlayWindow
import com.makemestudy.guard.overlay.TouchWatcher
import com.makemestudy.guard.policy.AppClassifier
import com.makemestudy.guard.policy.DeviceState
import com.makemestudy.guard.policy.ForegroundState
import com.makemestudy.guard.policy.GuardPolicy
import com.makemestudy.guard.policy.IdleMonitor
import com.makemestudy.guard.policy.UntrackedUsage
import com.makemestudy.guard.policy.UsageAccumulator
import com.makemestudy.guard.policy.UsageChunk
import dagger.hilt.android.AndroidEntryPoint
import java.time.Clock
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 時間の監視サービス（ユーザー補助サービス）。
 *
 * - 画面に見えているアプリを調べ、対象アプリを使っている間だけ残高を減らす
 * - 残高が0になったら、ブロック画面を重ねて表示する
 * - ロック解除のときに、毎朝の無料時間を受け取る
 * - 寝落ちやつけっぱなし：しばらく操作がなければ確認画面を出し、答えるまで時間を止める（[IdleMonitor]）
 * - ズル対策：監視がオフだった間に使っていた時間を、オンに戻ったときに差し引く（[chargeUntrackedUsage]）
 *
 * 「何を数えるか・いつブロックするか」の判断は [GuardPolicy] と [UsageAccumulator] に任せ、
 * このクラスは Android から情報を集めることと、結果を実行することに専念する。
 */
@AndroidEntryPoint
class TimeGuardService : AccessibilityService() {

    @Inject lateinit var timeAccountRepository: TimeAccountRepository

    @Inject lateinit var questionRepository: QuestionRepository

    @Inject lateinit var installedApps: InstalledAppsSource

    @Inject lateinit var exclusionSettings: ExclusionSettingsRepository

    @Inject lateinit var speechSettings: SpeechSettingsRepository

    @Inject lateinit var economy: TimeEconomy

    @Inject lateinit var unsavedUsage: UnsavedUsage

    @Inject lateinit var clock: Clock

    @Inject lateinit var heartbeat: GuardHeartbeat

    @Inject internal lateinit var usageEvents: UsageEventsSource

    private var scope: CoroutineScope? = null
    private val accumulator = UsageAccumulator()

    /** 保存を始めたが、まだ画面の残高に反映されていない時間 */
    private var savingUsage = Duration.ZERO
    private val deviceState = MutableStateFlow(DeviceState(interactive = true, locked = false))
    private val foregroundState = MutableStateFlow(ForegroundState.NONE)
    private lateinit var classifier: StateFlow<AppClassifier?>

    /** 端末のアプリを調べ直すきっかけ（ロック解除のたびに増やす） */
    private val appsRefresh = MutableStateFlow(0)
    private lateinit var account: StateFlow<TimeAccount?>
    private lateinit var overlay: BlockOverlay

    private val idleMonitor = IdleMonitor()

    /** 「まだ使っていますか？」の確認画面を出すか */
    private val idleAsking = MutableStateFlow(false)
    private val touchWatcher by lazy { TouchWatcher(this, idleMonitor::onTouch) }
    private val idleOverlay by lazy {
        OverlayWindow(this) {
            val current by account.collectAsStateWithLifecycle()
            MakeMeStudyTheme { IdleScreen(balance = current?.balance, onContinue = ::continueUsing) }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            refreshDeviceState()
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    saveUsage(accumulator.flush())
                    idleMonitor.reset()
                    idleAsking.value = false
                }
                Intent.ACTION_USER_PRESENT -> {
                    // ロック解除：毎朝の無料時間（その日の2回目以降は何も起きない）。
                    // 新しく入れたアプリやキーボードに対応するため、端末のアプリも調べ直す
                    appsRefresh.value++
                    scope?.launch { timeAccountRepository.claimDailyGrant() }
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = serviceScope

        classifier = combine(exclusionSettings.excludedPackages, appsRefresh) { excluded, _ ->
            withContext(Dispatchers.IO) { buildClassifier(excluded) }
        }.stateIn(serviceScope, SharingStarted.Eagerly, null)
        account = timeAccountRepository.account.stateIn(serviceScope, SharingStarted.Eagerly, null)
        overlay = BlockOverlay(this, questionRepository, timeAccountRepository, speechSettings, economy, clock)

        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        refreshDeviceState()
        refreshForeground()
        touchWatcher.start()

        serviceScope.launch { timeAccountRepository.claimDailyGrant() }
        serviceScope.launch {
            chargeUntrackedUsage()
            heartbeatLoop()
        }
        serviceScope.launch { meterLoop() }
        serviceScope.launch { overlayLoop() }
        serviceScope.launch { idleOverlayLoop() }
        Log.i(TAG, "時間の監視を開始しました")
    }

    /** 1秒ごとに使用時間を数え、たまったら保存する */
    private suspend fun meterLoop() {
        var last = SystemClock.elapsedRealtime()
        var tick = 0
        while (currentCoroutineContext().isActive) {
            delay(1.seconds)
            val now = SystemClock.elapsedRealtime()
            // スリープなどで長く止まっていた場合に、まとめて大量に減らさないよう上限をつける
            val elapsed = (now - last).milliseconds.coerceAtMost(MAX_TICK)
            last = now

            refreshDeviceState()
            // 小窓の表示などはイベントが来ないことがあるので、ときどき自分でも調べ直す
            if (++tick % FOREGROUND_REFRESH_TICKS == 0) refreshForeground()

            val balance = account.value?.balance ?: continue
            val classifier = classifier.value ?: continue
            if (!deviceState.value.inUse) idleMonitor.reset()
            // ブロック画面で問題を解いている間は、下に対象アプリがあっても時間を減らさない
            val consuming = GuardPolicy.consumingPackage(foregroundState.value, deviceState.value, classifier)
                ?.takeIf { balance > Duration.ZERO && !overlay.quizOpen.value }
            val asking = idleMonitor.tick(consuming, elapsed)
            idleAsking.value = asking
            accumulator.record(consuming.takeUnless { asking }, elapsed, balance).forEach(::saveUsage)
            publishUnsavedUsage()
        }
    }

    /**
     * ズル対策：監視が最後に動いていた時刻から今までの間（監視がオフだった間）に、対象アプリを使っていた時間を
     * 端末の利用記録から計算して差し引く。残高で足りない分は借金になる。
     * 「使用状況へのアクセス」が許可されていなければ計算できないので、何もしない（ホーム画面で許可を案内する）
     */
    private suspend fun chargeUntrackedUsage() {
        val now = clock.instant()
        val lastAlive = heartbeat.lastAliveAt()
        // 計算の途中で落ちても、同じ区間を2回引かないよう、先に「今は動いている」と書いておく
        heartbeat.markAlive(now)
        Log.i(TAG, "監視が止まっていた区間: $lastAlive 〜 $now")
        if (lastAlive == null || java.time.Duration.between(lastAlive, now) < MIN_UNTRACKED_GAP) return

        val classifier = classifier.filterNotNull().first()
        val events = withContext(Dispatchers.IO) {
            // 監視がオフになった瞬間にすでに使っていたアプリを知るため、少し前から読む
            usageEvents.events(lastAlive.minus(EVENT_LOOKBACK), now)
        }
        if (events == null) {
            Log.w(TAG, "使用状況へのアクセスがないので、監視がオフだった間の使用時間を計算できません")
            return
        }
        val usage = UntrackedUsage.calculate(events, lastAlive, now, classifier)
        Log.i(TAG, "利用記録 ${events.size}件から計算した、監視がオフの間の使用: $usage")
        usage.forEach { (packageName, amount) ->
            val seconds = amount.inWholeSeconds.seconds
            if (seconds > Duration.ZERO) timeAccountRepository.chargeUntracked(seconds, packageName)
        }
    }

    /** 監視が動いていることを、ときどき記録する（止まった時刻を、あとで知るため） */
    private suspend fun heartbeatLoop() {
        while (currentCoroutineContext().isActive) {
            delay(HEARTBEAT_INTERVAL)
            heartbeat.markAlive(clock.instant())
        }
    }

    /** 状態が変わるたびに、ブロック画面を出すか閉じるかを決める */
    private suspend fun overlayLoop() {
        combine(
            account.filterNotNull(),
            classifier.filterNotNull(),
            foregroundState,
            deviceState,
            overlay.quizOpen,
        ) { account, classifier, foreground, device, quizOpen ->
            GuardPolicy.shouldShowOverlay(account.balance, foreground, device, classifier, quizOpen)
        }
            .distinctUntilChanged()
            .collect { show -> if (show) overlay.show() else overlay.hide() }
    }

    /** 操作がないときの確認画面を、出すか閉じるか */
    private suspend fun idleOverlayLoop() {
        idleAsking.collect { asking ->
            if (asking) {
                Log.i(TAG, "しばらく操作がないので、時間を止めて確認します")
                pauseMedia()
                idleOverlay.show()
            } else {
                idleOverlay.hide()
            }
        }
    }

    private fun continueUsing(nextLimit: Duration) {
        idleMonitor.confirm(nextLimit)
        idleAsking.value = false
    }

    /** 確認画面の下で動画や音楽が流れ続けないよう、ヘッドホンの停止ボタンと同じ合図を送って止める */
    private fun pauseMedia() {
        val audio = getSystemService<AudioManager>() ?: return
        if (!audio.isMusicActive) return
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            -> refreshForeground()

            else -> Unit
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        saveUsage(accumulator.flush())
        // 監視をオフにした時刻を記録する（オンに戻ったとき、ここからの使用時間を差し引く）
        val stoppedAt = clock.instant()
        CoroutineScope(Dispatchers.IO).launch { withContext(NonCancellable) { heartbeat.markAlive(stoppedAt) } }
        if (::overlay.isInitialized) overlay.hide()
        if (scope != null) {
            unregisterReceiver(screenReceiver)
            idleOverlay.hide()
            touchWatcher.stop()
        }
        scope?.cancel()
        scope = null
        Log.i(TAG, "時間の監視を終了しました")
        super.onDestroy()
    }

    /**
     * アプリの分類を作る。
     * 除外 = 必ず使えるアプリ（電話、設定など）＋ ユーザーが選んだ除外アプリ
     */
    private fun buildClassifier(userExcluded: Set<String>): AppClassifier {
        val launchers = installedApps.launcherPackages()
        return AppClassifier(
            ownPackage = packageName,
            allowedPackages = installedApps.alwaysAllowedPackages() + userExcluded - launchers,
            launcherPackages = launchers,
        )
    }

    /** 画面に見えているアプリ（通常のアプリの窓だけ）を、操作中のものを先頭にして調べる */
    private fun refreshForeground() {
        val appWindows = runCatching { windows }.getOrDefault(emptyList())
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .sortedByDescending { it.isFocused || it.isActive }
            .mapNotNull { window -> window.packageNameOrNull()?.let { window to it } }
        val focused = appWindows.firstOrNull { (window, _) -> window.isFocused || window.isActive }?.second
        foregroundState.value = ForegroundState(
            focusedPackage = focused ?: appWindows.firstOrNull()?.second,
            visiblePackages = appWindows.map { it.second }.distinct(),
        )
    }

    private fun AccessibilityWindowInfo.packageNameOrNull(): String? =
        runCatching { root?.packageName?.toString() }.getOrNull()

    private fun refreshDeviceState() {
        val power = getSystemService<PowerManager>()
        val keyguard = getSystemService<KeyguardManager>()
        deviceState.value = DeviceState(
            interactive = power?.isInteractive ?: true,
            locked = keyguard?.isKeyguardLocked ?: false,
        )
    }

    private fun saveUsage(chunk: UsageChunk?) {
        chunk ?: return
        savingUsage += chunk.amount
        publishUnsavedUsage()
        // サービスが終了する途中でも保存しきれるよう、キャンセルされない形で書き込む
        CoroutineScope(Dispatchers.Main.immediate).launch {
            withContext(NonCancellable) {
                val saved = timeAccountRepository.spend(chunk.amount, chunk.packageName).account
                // 保存した残高が流れてくるまで待ってから、未保存の分から外す。
                // 先に外すと、画面の残高が一瞬だけ増えて見える（別の書き込みと重なったときのために、待つのは1秒まで）
                withTimeoutOrNull(1.seconds) { account.first { it == saved } }
                savingUsage -= chunk.amount
                publishUnsavedUsage()
            }
        }
    }

    /** 画面の残高を1秒ごとに減らして見せるため、まだ保存していない時間を知らせる */
    private fun publishUnsavedUsage() {
        unsavedUsage.update(accumulator.pending + savingUsage)
    }

    private companion object {
        const val TAG = "TimeGuardService"
        val MAX_TICK = 5.seconds

        /** 何秒ごとに、イベントとは別に画面のアプリを調べ直すか */
        const val FOREGROUND_REFRESH_TICKS = 5

        /** 監視が動いていることを記録する間隔 */
        val HEARTBEAT_INTERVAL = 15.seconds

        /** これより短い停止（サービスの再起動など）は、監視がオフだったとみなさない */
        val MIN_UNTRACKED_GAP: java.time.Duration = java.time.Duration.ofSeconds(10)

        /** 監視がオフになった瞬間の様子を知るため、利用記録をどれだけ前から読むか */
        val EVENT_LOOKBACK: java.time.Duration = java.time.Duration.ofHours(12)
    }
}
