# 画面遷移の引数（QuizDestination.tier）に使う enum。
# リリースビルドの難読化で名前が変わると、遷移先の復元に失敗するので残す。
# RecoveryTier は Android に依存しない core:model にあり @Keep を付けられないため、ここで指定する。
-keep enum com.makemestudy.core.model.RecoveryTier { *; }
