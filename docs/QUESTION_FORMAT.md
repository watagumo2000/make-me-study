# 問題データの書き方

問題は JSON ファイル（問題パック）で書きます。置き場所は2つあります。

| 置き場所 | 届き方 | 使いどころ |
|---|---|---|
| `android/core/data/src/main/assets/questions/` | アプリに同梱。アプリを入れ直すと変わる | ネットがなくても出せる、基本の問題 |
| `content/packs/` | **アプリを入れ直さなくても届く**。アプリが1日1回確かめてダウンロードする | 新しく追加する問題 |

どちらも形式は同じです。フォルダ内の `.json` ファイルはすべて読み込まれます（ファイル名の順）。

## ファイルの形式

```json
{
  "schemaVersion": 1,
  "packId": "starter",
  "questions": [
    {
      "id": "g-013",
      "type": "SENTENCE_COMPLETION",
      "level": 2,
      "prompt": "I am looking forward to _____ you.",
      "choices": ["seeing", "see", "saw", "be seen"],
      "answer": 0,
      "explanation": "look forward to の to は前置詞なので、後ろは動名詞 seeing。",
      "tags": ["grammar", "gerund"]
    }
  ]
}
```

| 項目 | 内容 |
|---|---|
| `schemaVersion` | 形式のバージョン。今は `1` |
| `packId` | 問題パックの名前 |
| `id` | 問題の ID。**全ファイルを通して重複しないこと**。解答の記録はこの ID にひもづくので、一度使った ID は変えない |
| `type` | 問題の種類（下の表） |
| `level` | 難しさ。1 = 中3／英検3級、2 = 英検準2級／TOEIC 450、3 = TOEIC 600、4 = TOEIC 730 |
| `prompt` | 問題文。穴埋めの空欄は `_____`（アンダースコア5つ） |
| `choices` | 選択肢（4つ）。重複しないこと。語順並べ替えでは、正しい順に並べた語句（下を参照） |
| `answer` | `choices` の中の正解の位置（0から数える）。語順並べ替えでは書かない |
| `explanation` | 解説（日本語）。答えた後に表示する |
| `tags` | 分野。苦手分野の分析に使う（例：`vocabulary`、`business`、`grammar`、`tense`、`preposition`） |

**選択肢は表示するときにシャッフルされます。** そのため、正解を先頭に書いて `answer` を `0` にしておくと、書くときにまちがえにくくなります（今ある問題はすべてこの書き方です）。

## 問題の種類

| `type` | 内容 | 表示される指示 |
|---|---|---|
| `VOCABULARY_EN_JA` | 英単語 → 日本語の意味 | 意味として正しいものは？ |
| `VOCABULARY_JA_EN` | 日本語 → 英単語 | 英語で言うと？ |
| `SENTENCE_COMPLETION` | 短文の穴埋め（TOEIC Part 5 形式） | 空欄に入るものは？ |
| `WORD_ORDER` | 語順並べ替え。日本語の文に合うように英語の語句を並べる（下を参照） | 日本語に合うように並べかえましょう |
| `TEXT_COMPLETION` | 長文穴埋め（TOEIC Part 6 形式）。`passages` に書く（下を参照） | 本文の空欄に入るものは？ |
| `READING_COMPREHENSION` | 読解（TOEIC Part 7 形式）。`passages` に書く（下を参照） | 本文を読んで答えましょう |
| `LISTENING_RESPONSE` | 応答問題（TOEIC Part 2 形式）。質問と返事を音声で流す（下を参照） | 合う返事を選びましょう |

## 語順並べ替え

`prompt` に日本語の文、`choices` に英語の語句を**正しい順に**書きます。`answer` は書きません。
表示するときは、順番のヒントにならないよう、最初の語句を小文字にし、最後の語句の記号を外します（`I` はそのまま）。
語句はシャッフルされ、タップした順に並びます。置いた語句をもう一度タップすると外せます。

```json
{
  "id": "wo-001",
  "type": "WORD_ORDER",
  "level": 1,
  "prompt": "私は京都に行ったことがありません。",
  "choices": ["I", "have", "never", "been", "to", "Kyoto."],
  "explanation": "have never been to ～ で「～に行ったことがない」。",
  "tags": ["grammar", "tense", "word-order"]
}
```

- 語句は3つ以上。最初の語句は大文字で始め、最後の語句は `.` `?` `!` で終える（句読点は語句にくっつける）
- 同じ語が2回出てもよい（答え合わせは語句の並びで比べるので、どちらの the を先に置いても正解になる）
- 人名や地名など、いつも大文字で書く語で文を始めない（表示するときに小文字になってしまう）
- 正しい並びがなるべく1つに決まる文にする。ほかにも正しい並びがあれば（`every morning` を文の最初に置けるなど）、
  `alternatives` に書く。どれを答えても正解になる。文の終わりの記号は書かない

```json
"choices": ["My", "mother", "drinks", "coffee", "every", "morning."],
"alternatives": ["every morning my mother drinks coffee"]
```


## 答えたあとに見せる情報

答え合わせのあとに、解説と一緒に見せる日本語訳と選択肢の意味を書きます。

```json
"prompt": "_____ the rain, the game was not canceled.",
"choices": ["Despite", "Although", "Because", "However"],
"translation": "雨にもかかわらず、試合は中止になりませんでした。",
"choiceNotes": ["～にもかかわらず（後ろは名詞）", "～だけれども（後ろは文）", "～なので（後ろは文）", "しかし（副詞）"]
```

| 項目 | 書く問題 | 内容 |
|---|---|---|
| `translation` | 短文穴埋め、読解（必須） | 穴埋めなら空欄を埋めた文の訳、読解なら設問の訳 |
| `choiceNotes` | 単語、読解（必須）、意味で選ぶ穴埋め | 選択肢の意味。`choices` と同じ順で同じ数。書かないところは `""` |
| `passages[].translation` | 長文（必須） | 本文の訳。残りの設問の答えがわからないよう、その本文の最後の設問に答えたあとに見せる |

- 単語リスト（`words`）から作る問題の選択肢の意味は、アプリが自動で入れるので書かなくてよい
- 並べ替えは `prompt` が日本語訳なので書かない
- 語形だけがちがう選択肢（close / closed / closing など）には、`choiceNotes` を書かない

## 長文の問題（本文と設問）

読解（Part 7）と長文穴埋め（Part 6）は `questions` ではなく `passages` に、本文ごとに設問をまとめて書きます。
1つのファイルに `questions` と `passages` の両方を書いても、片方だけでもかまいません。

```json
{
  "schemaVersion": 1,
  "packId": "reading-starter",
  "passages": [
    {
      "id": "r-001",
      "level": 1,
      "title": "Notice（お知らせ）",
      "text": "City Library\nNotice to All Visitors\n\nThe library will be closed on Monday, March 3, for cleaning. ...",
      "questions": [
        {
          "id": "r-001-1",
          "prompt": "Why will the library be closed?",
          "choices": ["For cleaning", "For a holiday", "For a book sale", "For a meeting"],
          "answer": 0,
          "explanation": "「closed on Monday, March 3, for cleaning」（清掃のため休館）とある。",
          "tags": ["reading", "detail"]
        }
      ]
    }
  ]
}
```

| 項目 | 内容 |
|---|---|
| `passages[].id` | 本文の ID。本文どうしで重複しないこと |
| `passages[].type` | `READING_COMPREHENSION`（読解。書かなければこれ）か `TEXT_COMPLETION`（長文穴埋め） |
| `passages[].level` | 難しさ。設問のレベルもこれになる |
| `passages[].title` | 文書の種類。「英語（日本語）」の形で書く（例：`Email（Eメール）`） |
| `passages[].text` | 本文。改行は `\n`、段落の区切りは `\n\n` |
| `passages[].questions` | 設問（3つが目安）。書き方は単独の問題と同じだが、`type` と `level` は書かない |

- 「長文」では、本文を1つずつ選び、その設問を書いた順に1問ずつ出します
- 設問の種類の例：目的（What is the purpose of ...?）、詳細（When / Where / Why ...?）、
  推測（What is indicated / probably ...?）、語彙（the word "..." is closest in meaning to）
- 正解の選択肢は、本文の言葉をそのまま使わず言いかえると TOEIC らしくなる（例：bad cold → sick）

### 長文穴埋め（Part 6）

本文の中の空欄を `[1]` `[2]` … と書き、設問の `prompt` にその空欄の印（`"[1]"`）を書きます。
出題画面では、本文の中の今の空欄が目立つように表示されます。

```json
{
  "id": "tc-001",
  "type": "TEXT_COMPLETION",
  "level": 2,
  "title": "Email（Eメール）",
  "text": "Dear Ms. Wong,\n\nThank you for [1] our hotel. ...",
  "questions": [
    {
      "id": "tc-001-1",
      "prompt": "[1]",
      "choices": ["choosing", "choose", "chose", "to choose"],
      "answer": 0,
      "explanation": "前置詞 for のあとは動名詞。",
      "tags": ["grammar", "gerund"]
    }
  ]
}
```

- 設問は4つが目安（本番の Part 6 と同じ）。文法・語彙・つなぎの言葉（However など）・文を入れる問題を混ぜる
- 文を入れる問題は、選択肢に文をそのまま書く。前後の流れで1つに決まるようにする
- 空欄の印は本文の中に必ずある（テストで確かめている）

## リスニングの応答問題（Part 2）

音声ファイルは要りません。端末の読み上げ機能が、`prompt`（質問）と `choices`（返事）をちがう声で読みます。答えるまで、英文は画面に出ません。

```json
{
  "id": "lr1-007",
  "type": "LISTENING_RESPONSE",
  "level": 1,
  "prompt": "How do you go to work?",
  "choices": ["By bicycle.", "At eight in the morning.", "It works well."],
  "answer": 0,
  "translation": "どうやって仕事に行きますか。",
  "choiceNotes": ["自転車でです。", "朝の8時です。", "それはうまく動きます。"],
  "explanation": "How は方法をたずねる。By ＋ 乗り物 で交通手段を答える。work を使った文は音のひっかけ。",
  "tags": ["listening", "wh-question"]
}
```

- `choices` は**3つ**。`translation` と、3つ分の `choiceNotes` が必要
- 読み上げるので、文は必ず `.` `?` `!` で終える。記号（A・B・C）はアプリがつける
- 誤答には、質問と同じ単語や似た音の単語、聞いている疑問詞とちがう答え（When に場所など）を入れる。**会話として通じてしまう誤答がないか**を必ず確かめる
- レベル2以上では、`I'm not sure yet.` のような遠回しな返事を正解に多く入れる（本番の高得点の問題に多い）
- タグ：`wh-question`、`yes-no-question`、`choice-question`、`request`、`tag-question`、`statement`、`indirect-response`（遠回しな返事）

## 単語リスト（words）

単語は、4択の問題を書かずに「英語・意味・レベル」だけの単語リストでも書けます。
アプリが 英→日 と 日→英 の問題を作り、まちがいの選択肢はほかの単語から自動で選びます（[`ReverseVocabulary`](../android/core/domain/src/main/kotlin/com/makemestudy/core/domain/quiz/ReverseVocabulary.kt)）。
数千語を書くので、項目名は短くしています。

```json
{
  "schemaVersion": 1,
  "packId": "words-l3-1",
  "words": [
    { "en": "acquire", "ja": "獲得する、買収する", "level": 3, "note": "acquire a company（会社を買収する）", "similar": ["obtain"] }
  ]
}
```

| 項目 | 必須 | 内容 |
|---|---|---|
| `en` | ○ | 英語。問題の id は英語から決まる（`acquire` → `w-acquire`）ので、あとから変えると覚え具合の記録が引き継がれない |
| `ja` | ○ | 意味。いくつかあれば「、」で並べる。ほかの単語と同じ意味の書き方にしない（日→英 の問題が2つ同じになる） |
| `level` | ○ | 1〜4 |
| `note` | | 解説に足す一言（例文、使い方、似た単語とのちがい） |
| `similar` | | 意味が似ている英単語。選択肢に一緒に出すと、どちらも正解に見えてしまうので出さない |

まちがいの選択肢の選び方：

- 品詞が同じ単語を優先する（日本語の意味の終わり方「〜する」「〜な」「〜に」と、英語の語尾 -ly・-tion・-ous などで見分ける）
- レベルが近い単語を優先する
- 意味に同じ言葉を含む単語（「予算」と「予算案」など）と、`similar` に書いた単語は選ばない
- 選び方は問題の id から決まるので、起動のたびに選択肢は変わらない

## 英訳・和訳の文（sentences）

英訳・和訳は、英文と日本語の文の組を書きます。1つの文から、アプリが英訳（日本語 → 英語）と和訳（英語 → 日本語）の2問を作ります（[`Translations`](../android/core/domain/src/main/kotlin/com/makemestudy/core/domain/quiz/Translations.kt)）。
語順並べ替えの問題からも、同じように英訳・和訳の2問を作ります（並べ替えの問題に書くことは増えません）。

```json
{
  "schemaVersion": 1,
  "packId": "sentences-1",
  "sentences": [
    { "id": "s1-001", "en": "The meeting has been moved to Thursday afternoon.", "ja": "会議は木曜日の午後に変更されました。", "level": 2, "note": "has been moved は現在完了の受け身。" }
  ]
}
```

| 項目 | 必須 | 内容 |
|---|---|---|
| `id` | ○ | 文の id。問題の id はこれに向きをつけたもの（`s1-001~ja-en`、`s1-001~en-ja`） |
| `en` | ○ | 英文（英訳の模範訳）。大文字で始め、記号（. ? !）で終える |
| `ja` | ○ | 日本語の文（和訳の模範訳）。自然な日本語にする |
| `level` | ○ | 1〜4 |
| `note` | | 解説（使っている表現、訳すときのポイント）。答え合わせのときに模範訳の下に出る |

模範訳は1つしか書けませんが、ほかの言い方でも正しければ、自分で高い点（10点満点）をつけます。
迷ったときは、答え合わせの画面の「Claude に採点してもらう」で、問題・自分の訳・模範訳をまとめて Claude のアプリに送れます。

## パックを配信する（content/packs）

1. `content/packs/<packId>.json` にパックを置く（ファイル名は `packId` と同じにする）
2. 一覧を作り直す：`node content/scripts/build-index.ts`（`content/index.json` が更新される）
3. 下の「確認のしかた」のテストを通してから、コミットして main に push する

push した時点で公開され、スマホは次の自動更新（1日1回）か、「問題データ」の画面の「今すぐ更新」で受け取ります。

- アプリは `content/index.json` の `sha256` を見て、中身が変わったパックだけをダウンロードする
- 一覧から消したパックは、スマホからも消える（解答の記録は残る）
- 同梱のパックと同じ `packId` のパックを配信すると、同梱の方の代わりに使われる（同梱の問題のまちがいを、アプリを入れ直さずに直せる）
- 形式がまちがったパックや、ほかのパックと問題の `id` が重なるパックは、スマホでは使われない（「問題データ」の画面に出る）
- CI は `content/index.json` が最新かどうかも確かめる

## 確認のしかた

テストで、同梱と配信中（`content/packs`）のすべての問題が正しく読み込めるか（ID や問題文の重複、選択肢の数、空欄の有無、並べ替えの語句など）を確かめています。

```bash
cd android
./gradlew :core:data:testDebugUnitTest
```

## 問題を作るときの注意

- 公式問題集などの問題は、著作権の関係で使わない。すべて自分たちで作る
- 正解が1つに決まるようにする（例：「by 10 a.m.」も文法的に成り立つなら、その選択肢は避ける）
- まちがいの選択肢は、ありがちな誤り（品詞、時制、似たつづりの単語など）にすると学習効果が高い
