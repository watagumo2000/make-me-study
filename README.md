# make-me-study ⏳

**スマホを使うための「時間」を、英語の問題を解いて稼ぐ Android アプリ。**

毎日コツコツ勉強するのが苦手な人のために、スマホを触りたい気持ちを勉強のきっかけに変えます。
目標は TOEIC 700 点台。中学 3 年レベルから少しずつ難しくしていきます。

> 個人で使うためのアプリです。Android のユーザー補助（Accessibility Service）を本来の目的以外に使うため、Google Play では公開できません。

---

## 目次

- [どんなアプリ？](#どんなアプリ)
- [いまの進み具合](#いまの進み具合)
- [技術スタック](#技術スタック)
- [リポジトリの構成](#リポジトリの構成)
- [開発環境の準備](#開発環境の準備)
- [ビルドと実機へのインストール](#ビルドと実機へのインストール)
- [よく使うコマンド](#よく使うコマンド)
- [コードの書き方のルール](#コードの書き方のルール)
- [CI](#ci)
- [困ったときは](#困ったときは)
- [ドキュメント](#ドキュメント)

---

## どんなアプリ？

### 時間の経済

```
 [問題を解く] ──回復──▶ [時間残高] ──消費──▶ [アプリを使う]
                              │
                        0分になったら
                              ▼
                  ブロック画面（回復メニュー）
        単語 / 文法 / 長文 / リスニング / 英訳・和訳 / 緊急借入
```

- **時間を使う**：対象のアプリを開いていて、画面がついているあいだ、残高が1秒ずつ減ります
- **時間を稼ぐ**：問題に正解すると残高が増えます。不正解でも少しだけ（その問題の20%）増えます
- **もらえる時間は問題ごと**：解くのにかかる目安の時間の10倍です。答える前に「この問題 +3:10」のように表示されます

どの種類も1問ずつ、やめるまで好きなだけ解けます。やめたときに、答えた分の時間をもらえます（3問続けて正解すると、その次の問題から、まちがえるまで1問ごとにボーナス+20%）。

| 回復メニュー | 内容 | 1問正解の目安 |
|---|---|---|
| 単語 | 英→日・日→英。暗記向けの間隔で出す。「わからない」ボタンあり。発音も聞ける | 約+2分 |
| 文法 | 短文穴埋め（Part 5）・語順並べ替え | 約+3〜5分 |
| 長文 | Part 6 の長文穴埋め、Part 7 の読解 | 約+5〜9分 |
| リスニング | Part 2 の応答問題。質問も選択肢も音だけ（端末の読み上げ機能）。2回まで聞き直せるが、1回ごとに報酬が20%減る | 約+3〜5分 |
| 英訳・和訳 | 訳を書いて模範訳と見比べ、10点満点で採点（「Claude に採点してもらう」で共有もできる）。書けば点数に関係なく満額 | 約+5〜10分 |

| 問題の種類 | 1問の報酬の例 |
|---|---|
| 単語 | 約2分 |
| 短文穴埋め（Part 5） | 約3分 |
| 語順並べ替え | 約5分 |
| 長文穴埋め（Part 6）・読解（Part 7）の設問 | 約5〜9分 |

### ルール

| ルール | 内容 |
|---|---|
| 毎朝の無料時間 | 午前4時の区切りのあと、最初にロックを解除したときに10分もらえる |
| 残高の上限 | なし（稼いだ分はすべて持ち越せる） |
| 緊急借入 | 1日60分まで前借りできる。借りた時点で利子30%、日の区切りをまたぐたびに残りの借金に+10%（複利） |
| 返済 | 借金があるあいだ、稼いだ時間はまず返済に回る |
| 寝落ち・つけっぱなし | 時間が減っているのに5分間操作がないと、「まだ使っていますか？」の画面を出し、答えるまで時間を止める。動画を見ているときは、次の確認を30分後に延ばせる |
| 逃げ道 | なし。残高0のあいだは、ホーム画面に戻ってもブロック画面が出続ける |
| ズル対策 | 時間の監視をオフにしていた間に使った時間は、オンに戻したときに端末の利用記録から計算して差し引く。足りない分は借金になる |
| 除外アプリ | 電話・緊急通報などは常に使える。地図や決済なども、設定で対象から外せる |
| 難易度 | 単語・文法・長文の分野ごとに、正解が続くと難しくなり、まちがいが続くとやさしくなる。難しい問題ほどもらえる時間も多い |
| 復習 | 正解が続くほど間をあけて出し直す（文法は 5日 → 12日 → 30日 → …、長文は 30日 → 60日 → …）。一度もまちがえていない問題は、忘れにくいのでもっと長くあける。問題や本文を覚えてしまわないよう、まちがえた問題も文法は3日、長文は14日あけてから出す。復習待ちがたまると復習を増やし、少なければ新しい問題を増やす |
| 勘の申告 | 正解したあと「勘で当たった」を押すと、復習と実力の計算ではまちがいと同じ扱いになり、早めにもう一度出る。もらえる時間は変わらない |
| 単語の暗記 | 単語ごとに間隔を変える（SM-2 方式）。すぐ正解した単語ほど間隔が早く広がる（3日 → 7日 → 約2週間 → …。初めから知っていた単語は1〜2週間後から）。まちがえたり「わからない」を押したりすると1日後にもう一度 |

細かい仕様は [docs/PLAN.md](docs/PLAN.md) にまとめています。
ルールの計算は [`TimeEconomy`](android/core/domain/src/main/kotlin/com/makemestudy/core/domain/economy/TimeEconomy.kt)、数値は [`EconomyRules`](android/core/domain/src/main/kotlin/com/makemestudy/core/domain/economy/EconomyRules.kt) にあります。

---

## いまの進み具合

| フェーズ | 内容 | 状況 |
|---|---|---|
| 0 | 環境構築、プロジェクトの骨組み、CI | ✅ 完了 |
| 1 | 時間の計測、ブロック画面、1問の回復（最小版） | ✅ 完了 |
| 2 | 長文の問題、緊急借入、除外アプリの設定、統計、問題ごとの報酬 | ✅ 完了 |
| 3 | 間隔反復、難易度の自動調整、問題パック、ズル対策 | — |
| 4 | リスニング | Part 2 まで |

---

## 技術スタック

Google 公式の見本アプリ [Now in Android](https://github.com/android/nowinandroid) に近い、今の Android 開発で一般的な構成です。

| 分野 | 技術 | Web でいうと |
|---|---|---|
| 言語 | Kotlin 2.4 | TypeScript |
| 画面（UI） | Jetpack Compose + Material 3 | React + コンポーネントライブラリ |
| 状態管理 | ViewModel + StateFlow | 状態ストア（Zustand など）+ Observable |
| 画面遷移 | Navigation Compose（型安全なルート） | ルーター（React Router など） |
| 依存性の注入 | Hilt（KSP） | DI コンテナ（NestJS の DI など） |
| データベース | Room | ORM（Prisma、Drizzle） |
| 設定の保存 | DataStore | localStorage |
| バックグラウンド処理 | WorkManager（フェーズ2〜） | ジョブキュー、cron |
| テスト | JUnit 4、Turbine、MockK、Robolectric | Jest / Vitest |
| ビルド | Gradle（Kotlin DSL）+ バージョンカタログ + build-logic | monorepo + 共通設定パッケージ |
| コードの品質チェック | ktlint、Android Lint | ESLint、Prettier |
| CI | GitHub Actions | 同じ |
| 問題の生成（フェーズ1〜） | TypeScript、zod、Claude API | — |

### 主なバージョン

| ツール | バージョン |
|---|---|
| Android Gradle Plugin | 9.5.3 |
| Gradle | 9.9.3 |
| Kotlin | 2.4.21 |
| compileSdk / targetSdk / minSdk | 37.2 / 37 / 31（Android 12 以上） |
| Compose BOM | 2026.12.00 |

バージョンはすべて [`android/gradle/libs.versions.toml`](android/gradle/libs.versions.toml) で一元管理しています。

> **Kotlin を 2.5 にしていない理由**：Hilt 2.61 が Kotlin 2.5 のメタデータを読めず、ビルドに失敗するため。Hilt が対応したら上げる予定です。

---

## リポジトリの構成

```
make-me-study/
├── android/                     # Android アプリ（Gradle プロジェクト）
│   ├── app/                     # 起動処理、Hilt の起点、画面遷移（NavHost）
│   ├── build-logic/             # 共通ビルド設定（convention plugins）
│   ├── core/
│   │   ├── data/                # Room（DB）、Repository、同梱の問題データ、問題パックのダウンロード
│   │   │   ├── schemas/         # DB の構造（Room が書き出す JSON）
│   │   │   └── src/main/assets/questions/  # 問題データ（JSON）
│   │   ├── designsystem/        # テーマ（色、文字）、時間の表示形式
│   │   ├── domain/              # 時間の経済のルール（TimeEconomy）、出題順（QuestionPicker）、実力値（SkillRating）
│   │   ├── model/               # 口座、家計簿の行、問題などのデータ型
│   │   └── testing/             # テスト用の偽物のリポジトリなど
│   ├── feature/
│   │   ├── home/                # ホーム画面（残高、回復メニュー、最近の記録）
│   │   ├── quiz/                # 出題画面
│   │   ├── settings/            # 除外アプリの設定、問題データ（ダウンロードと更新）
│   │   └── stats/               # 学習の記録（統計）
│   ├── guard/                   # 時間の監視（ユーザー補助サービス）とブロック画面
│   └── gradle/libs.versions.toml
├── content/                     # ダウンロードで届ける問題パック（このリポジトリは公開）
│   ├── index.json               # 配信しているパックの一覧（scripts/build-index.ts で作る）
│   ├── packs/                   # 問題パック（JSON）
│   └── scripts/build-index.ts
├── docs/
│   ├── PLAN.md                  # 計画書（仕様、決定事項の記録）
│   └── QUESTION_FORMAT.md       # 問題データの書き方
└── .github/workflows/           # CI
```

フェーズが進むと、次のモジュールを追加していきます（詳しくは [PLAN.md の 3.1](docs/PLAN.md)）。

| モジュール | 役割 |
|---|---|
| `core:domain`（追加分） | 間隔反復、難易度の自動調整 |
| `content/`（リポジトリ直下） | 問題を生成するパイプライン（TypeScript） |

### build-logic（共通ビルド設定）

各モジュールの `build.gradle.kts` に同じ設定を何度も書かないよう、設定をプラグインにまとめています。

| プラグイン ID | 使う場所 | やってくれること |
|---|---|---|
| `makemestudy.android.application` | `:app` | SDK バージョン、Java 17 |
| `makemestudy.android.application.compose` | `:app` | 上記 + Compose |
| `makemestudy.android.library` | Android ライブラリ | SDK バージョン、Java 17 |
| `makemestudy.android.library.compose` | UI を持つライブラリ | 上記 + Compose |
| `makemestudy.android.feature` | `:feature:*` | Compose + Hilt + ViewModel + 画面遷移 + データ層 + デザインシステム |
| `makemestudy.android.room` | `:core:data` | Room + KSP、DB の構造を schemas/ に書き出す |
| `makemestudy.jvm.library` | `:core:model` など | 純粋な Kotlin（Android なし） |
| `makemestudy.hilt` | Hilt を使うモジュール | Hilt + KSP |

たとえば新しい画面のモジュールは、これだけで作れます。

```kotlin
// feature/xxx/build.gradle.kts
plugins {
    alias(libs.plugins.makemestudy.android.feature)
}

android {
    namespace = "com.makemestudy.feature.xxx"
}
```

---

## 開発環境の準備

動作確認は **Arch Linux + Android Studio（JDK 25 同梱）** で行っています。

### 1. Android Studio と SDK

1. [Android Studio](https://developer.android.com/studio) をインストールする
2. 初回起動時のウィザードで Android SDK を入れる（標準の場所は `~/Android/Sdk`）
3. `android/` フォルダを Android Studio で開く（リポジトリ直下ではなく `android/` を開く）

足りない SDK（例：Android 37.2）は、初回ビルドで Gradle が自動でダウンロードします。

### 2. 環境変数（コマンドラインでビルドする場合）

`~/.zshrc` などに追加します。

```bash
# Android Studio に同梱されている JDK を使う
export JAVA_HOME=/opt/android-studio/jbr
# Android SDK と adb
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$PATH:$ANDROID_HOME/platform-tools"
```

> システムに入っている JDK（27 など）は、Gradle や AGP がまだ対応していないことがあります。迷ったら Android Studio 同梱の JDK を使ってください。

### 3. スマホ（Nothing Phone (3a)）の準備

1. **開発者向けオプションを有効にする**
   設定 → 端末情報 → ソフトウェア情報 →「ビルド番号」を7回タップ
   （メニューの名前は OS のバージョンによって少し違うことがあります）
2. **USB デバッグをオンにする**
   設定 → システム → 開発者向けオプション →「USB デバッグ」
3. USB ケーブルで PC につなぎ、スマホに出る「USB デバッグを許可しますか？」で許可する
4. PC で接続を確認する

   ```bash
   adb devices
   # List of devices attached
   # XXXXXXXX    device   ← これが出れば OK
   ```

#### ケーブルなしでつなぐ（ワイヤレスデバッグ）

PC とスマホを同じ Wi-Fi につないでおきます。

1. 開発者向けオプション →「ワイヤレス デバッグ」をオン → 「ペア設定コードによるデバイスのペア設定」
2. 画面に出た IP アドレス・ポート・コードを使ってペアリングする

   ```bash
   adb pair 192.168.x.x:ペア設定用ポート   # コードを入力
   adb connect 192.168.x.x:接続用ポート    # ワイヤレスデバッグ画面の上部に出ているポート
   ```

---

## ビルドと実機へのインストール

コマンドはすべて `android/` フォルダで実行します。

```bash
cd android

# デバッグ版をビルドして、つないでいるスマホにインストール
./gradlew installDebug

# アプリを起動
adb shell am start -n com.makemestudy.debug/com.makemestudy.MainActivity
```

Android Studio からなら、上部の ▶（Run）ボタンを押すだけです。

- デバッグ版のアプリ ID は `com.makemestudy.debug` です。リリース版（`com.makemestudy`）と同時に入れられます
- 初回ビルドはライブラリのダウンロードで数分かかります
- デバッグ版のホーム画面には「［デバッグ］残高を0にしてブロック画面を試す」ボタンが出ます

### 時間の監視をオンにする

インストールしただけでは、時間は減りません。ユーザー補助の設定で、時間の監視をオンにします
（ホーム画面にも案内が出ます）。

1. ホーム画面の「ユーザー補助の設定を開く」→「make-me-study 時間の監視」→ オン
2. 灰色で押せないときは、Google Play 以外から入れたアプリへの制限です。
   ホーム画面の「アプリ情報を開く」→ 右上の︙ →「制限付き設定を許可」のあと、1 をやり直す

オンにすると、次のように動きます。

| 状況 | 動き |
|---|---|
| 対象アプリを使っている（小窓の動画も含む） | 残高が1秒ずつ減る（画面の表示は1秒ごと。DB への記録は30秒ごと、またはアプリを切り替えたとき） |
| ホーム画面、除外アプリ、このアプリ | 減らない |
| 残高が0になった | どのアプリの上にもブロック画面が出る。ホーム画面に戻っても出続ける |
| ロック解除 | 毎朝の無料時間を受け取る（1日1回） |

除外アプリは、ホーム画面の一番下「除外アプリの設定」で選べます。

- 必ず除外（変更できない）：電話、設定、キーボード、システムの画面、このアプリ
- 最初から除外（外せる）：カメラ、時計、地図、ウォレット
- 時間切れの間は、除外を増やせません（外すことはできます）
ブロック画面からは「緊急借入」「電話をかける」「make-me-study を開く」が使えます。

確認用のログ：

```bash
adb logcat -s TimeGuardService
```

---

## よく使うコマンド

| やりたいこと | コマンド |
|---|---|
| デバッグ版をビルド | `./gradlew assembleDebug` |
| スマホにインストール | `./gradlew installDebug` |
| 単体テスト（全モジュール） | `./gradlew test` |
| コードの書き方チェック | `./gradlew ktlintCheck` |
| 書き方を自動で直す | `./gradlew ktlintFormat` |
| Android Lint | `./gradlew lintDebug` |
| CI と同じチェックを全部 | `./gradlew ktlintCheck lintDebug test assembleDebug` |
| ログを見る | `adb logcat --pid=$(adb shell pidof com.makemestudy.debug)` |

レポートの場所：

- テスト結果：`android/<モジュール>/build/reports/tests/`
- Lint の結果：`android/<モジュール>/build/reports/lint-results-debug.html`

---

## コードの書き方のルール

- **書式**：ktlint（`android_studio` スタイル、1行120文字まで）。設定は [`.editorconfig`](.editorconfig) にあります
- **画面の作り方**：`XxxRoute`（ViewModel から状態を受け取る）と `XxxScreen`（状態を描くだけ）に分けます。`XxxScreen` は ViewModel なしでプレビューやテストができます
- **状態の流れ**：ViewModel が `StateFlow<XxxUiState>` を公開し、画面はそれを描くだけにします（単方向データフロー）
- **テスト名**：日本語でバッククォートを使って書きます（例：`` fun `残高が0になるとブロックされる`() ``）
- **コメント**：「なぜそうしているか」を日本語で書きます
- **秘密情報**：API キーなどはコミットしません（`.env` は `.gitignore` 済み）

---

## CI

GitHub Actions（[`.github/workflows/android.yml`](.github/workflows/android.yml)）で、`main` への push とプルリクエストのたびに次を実行します。

1. ktlint
2. Android Lint
3. 単体テスト
4. デバッグ版 APK のビルド

ビルドした APK は、Actions の実行結果の「Artifacts」から 14 日間ダウンロードできます。失敗したときは、各種レポートもアップロードされます。

---

## 困ったときは

| 症状 | 対処 |
|---|---|
| `adb: command not found` | `$ANDROID_HOME/platform-tools` に PATH を通す（[環境変数](#2-環境変数コマンドラインでビルドする場合)） |
| `adb devices` に `unauthorized` と出る | スマホの画面に出ている「USB デバッグを許可」を承認する |
| Gradle が JDK のバージョンでエラーになる | `JAVA_HOME=/opt/android-studio/jbr` にする |
| `requires ... compile against version 37.1 or later` | `libs.versions.toml` の `compileSdkMinor` を確認する |
| `kspDebugKotlin` が `Number of loaded files in snapshots differs` で失敗する | KSP の差分処理のバグ。`gradle.properties` の `ksp.incremental=false` で対策済み。それでも出たら `./gradlew clean` してから再ビルド |
| PC が落ちた後、`Unexpected lock protocol found in lock file` で失敗する | Gradle の作業用ファイルが壊れている。`./gradlew --stop` のあと、エラーに出ているキャッシュ（多くは `~/.gradle/caches/<Gradleのバージョン>/transforms`）を消して再ビルド。ダウンロード済みのライブラリから作り直されるので、消しても問題ない |
| Hilt の `Metadata instance has version 2.5.0` | Kotlin を Hilt が対応している版（現在 2.4.x）に戻す |
| ユーザー補助の設定が押せない | アプリ情報 → 右上の︙ →「制限付き設定を許可」 |
| 時間の監視がいつの間にかオフになる | このアプリの電池の設定を「制限なし」にする |
| 不具合でブロック画面から抜けられない | ブロック画面の「make-me-study を開く」→ ホーム画面の一番下「時間の監視の設定」からオフにする |
| それでも抜けられない | PC につないで、下のコマンドで時間の監視だけをオフにする |

```bash
# 有効なユーザー補助サービスの一覧から、make-me-study だけを外す
adb shell settings put secure enabled_accessibility_services \
  "$(adb shell settings get secure enabled_accessibility_services | tr ':' '\n' | grep -v makemestudy | paste -sd: -)"
```

---

## ドキュメント

- [docs/PLAN.md](docs/PLAN.md)：計画書（ルールの詳細、技術的な設計、フェーズごとの作業、決定事項の記録）
