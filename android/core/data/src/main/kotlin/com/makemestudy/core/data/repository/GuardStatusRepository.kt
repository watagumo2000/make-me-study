package com.makemestudy.core.data.repository

import kotlinx.coroutines.flow.Flow

/**
 * 時間の監視（ユーザー補助サービス）が有効かどうか。
 * 実装は :guard モジュールにある（サービスのクラスを知っているのはそこだけなので）。
 */
interface GuardStatusRepository {
    val isGuardEnabled: Flow<Boolean>

    /**
     * 「使用状況へのアクセス」が許可されているか。
     * ズル対策（監視がオフだった間の使用時間を、あとから計算する）に使う
     */
    val isUsageAccessGranted: Flow<Boolean>
}
