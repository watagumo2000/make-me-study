# 問題データの書き方

問題は `android/core/data/src/main/assets/questions/` に JSON ファイルで置きます。
フォルダ内の `.json` ファイルはすべて読み込まれます（ファイル名の順）。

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
| `choices` | 選択肢（4つ）。重複しないこと |
| `answer` | `choices` の中の正解の位置（0から数える） |
| `explanation` | 解説（日本語）。答えた後に表示する |
| `tags` | 分野。苦手分野の分析に使う（例：`vocabulary`、`business`、`grammar`、`tense`、`preposition`） |

**選択肢は表示するときにシャッフルされます。** そのため、正解を先頭に書いて `answer` を `0` にしておくと、書くときにまちがえにくくなります（最初の60問はこの書き方です）。

## 問題の種類

| `type` | 内容 | 表示される指示 |
|---|---|---|
| `VOCABULARY_EN_JA` | 英単語 → 日本語の意味 | 意味として正しいものは？ |
| `VOCABULARY_JA_EN` | 日本語 → 英単語 | 英語で言うと？ |
| `SENTENCE_COMPLETION` | 短文の穴埋め（TOEIC Part 5 形式） | 空欄に入るものは？ |

## 確認のしかた

テストで、すべての問題が正しく読み込めるか（ID の重複、選択肢の数、空欄の有無など）を確かめています。

```bash
cd android
./gradlew :core:data:testDebugUnitTest
```

## 問題を作るときの注意

- 公式問題集などの問題は、著作権の関係で使わない。すべて自分たちで作る
- 正解が1つに決まるようにする（例：「by 10 a.m.」も文法的に成り立つなら、その選択肢は避ける）
- まちがいの選択肢は、ありがちな誤り（品詞、時制、似たつづりの単語など）にすると学習効果が高い
