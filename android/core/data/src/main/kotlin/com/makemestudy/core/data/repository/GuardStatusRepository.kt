package com.makemestudy.core.data.repository

import kotlinx.coroutines.flow.Flow

/**
 * 時間の監視（ユーザー補助サービス）が有効かどうか。
 * 実装は :guard モジュールにある（サービスのクラスを知っているのはそこだけなので）。
 */
interface GuardStatusRepository {
    val isGuardEnabled: Flow<Boolean>
}
