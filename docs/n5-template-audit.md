# N5 template audit

The 72 N5 templates have 4,592 possible word combinations. The generator emits 4,419 distinct exercises across the lessons. Every exercise has a written answer containing kanji and a separate all-kana reading. All 58,110 accepted answer forms passed the deterministic checker. Within a lesson, no normalized answer belongs to two different exercises.

## Coverage

The test independently enumerates the Cartesian product of the eligible word groups for each lesson. It compares that set against consecutive ten-question batches until the generator returns to the start. It checks every hint, English article, pattern, reading and answer, including variants. Separate tests run five ordinals per lesson through snapshot storage and retrieval.

| Reason for exclusion | Count | Lessons |
| --- | ---: | --- |
| Repeated words in a contrast, route or comparison | 111 | 18, 32, 65, 66 |
| Verb and object do not form an approved pair | 58 | 44, 45 |
| A written variant repeats a canonical example | 4 | 27, 46, 48 |

## Language review

The review covered each bilingual pattern, its word groups and interactions between slots. Examples below show the changes that constrain meaning. Automated checks cover the full combination set. This is a review of the finite N5 pack, without independent native-speaker certification.

- Lessons 5 and 18 now describe someone's work and contrast two different foods. Lesson 29 limits the time without food to a recent day or part of a day.
- Lessons 27 and 31 avoid trips by train to the station and purchases of personal letters. Lesson 33 uses the counter reading じ for 時 and accepts both ごろ and ぐらいに.
- Lesson 42 limits meal plans to the near future. Lessons 44 and 45 distinguish items that can be borrowed, used or carried. Lesson 51 limits invitations to coffee and tea.
- Lessons 65 and 66 compare two colors of the same product. The question and answer refer to the same product throughout.
- Skills and route descriptions use explicit English phrases. Countable nouns and adjectives supply articles. Time expressions and mass nouns do not receive invented plural forms.

## Reproduce the audit

Run `python scripts/repo.py eval` from the root. The debug test writes `combinations.tsv` and `summary.tsv` under `android/app/build/reports/n5-audit/testDebugUnitTest/`. Each detail row includes the binding, English prompt, written answer, kana reading, vocabulary hint and all accepted variants.

[The checked-in baseline](../android/app/src/test/resources/n5-audit.tsv) records counts and a SHA-256 digest per lesson over sorted UTF-8 rows with LF separators. When a lesson changes, review its new rows and check the source examples before updating the relevant baseline line. An intentional content change should include the input, both generated mirrors, updated tests and the reviewed baseline.

## Results by lesson

The last column shows one actual output per lesson. Counts include all bindings, including those outside the first five batches.

| ID | Candidates | Excluded | Exercises | Answers | English and Japanese example |
| ---: | ---: | ---: | ---: | ---: | --- |
| 1 | 60 | 0 | 60 | 228 | This guitar is expensive. このギターは高いです。 |
| 2 | 60 | 0 | 60 | 456 | This pen is not new. このペンは新しくないです。 |
| 3 | 60 | 0 | 60 | 228 | This watch was small. この時計は小さかったです。 |
| 4 | 60 | 0 | 60 | 456 | This camera was not cheap. このカメラは安くなかったです。 |
| 5 | 40 | 0 | 40 | 160 | My teacher's essay was good. 先生の作文はよかったです。 |
| 6 | 40 | 0 | 40 | 160 | This movie theater is beautiful. この映画館は綺麗です。 |
| 7 | 40 | 0 | 40 | 640 | This station is not quiet. この駅は静かじゃないです。 |
| 8 | 40 | 0 | 40 | 160 | This store was famous. この店は有名でした。 |
| 9 | 40 | 0 | 40 | 640 | This bank was not impressive. この銀行は立派じゃなかったです。 |
| 10 | 50 | 0 | 50 | 760 | I bought a white sweater. 私は白いセーターを買いました。 |
| 11 | 40 | 0 | 40 | 160 | This is a quiet hospital. ここは静かな病院です。 |
| 12 | 160 | 0 | 160 | 624 | This is my friend's shirt. これは友達のシャツです。 |
| 13 | 160 | 0 | 160 | 624 | This camera belongs to my younger sister. このカメラは妹のです。 |
| 14 | 25 | 0 | 25 | 100 | There is a dog in the entrance hall. 玄関に犬がいます。 |
| 15 | 100 | 0 | 100 | 390 | There is a map in the kitchen. 台所に地図があります。 |
| 16 | 25 | 0 | 25 | 100 | There is a desk in the room. 部屋に机があります。 |
| 17 | 80 | 0 | 80 | 320 | My older sister is at the station. 姉は駅にいます。 |
| 18 | 36 | 6 | 30 | 480 | I eat bread, but I do not eat beef. パンは食べますが、牛肉は食べません。 |
| 19 | 32 | 0 | 32 | 256 | My older brother has big feet. 兄は足が大きいです。 |
| 20 | 50 | 0 | 50 | 1920 | Who will go to the bank the day after tomorrow? 明後日、誰が銀行に行きますか。 |
| 21 | 25 | 0 | 25 | 240 | I read a diary last month. 先月、日記を読みました。 |
| 22 | 32 | 0 | 32 | 256 | I walked down the hallway with my mother. 母と廊下を歩きました。 |
| 23 | 80 | 0 | 80 | 1280 | I went to the park with my father. 父と公園に行きました。 |
| 24 | 28 | 0 | 28 | 112 | There is a test on Wednesday. 水曜日にテストがあります。 |
| 25 | 50 | 0 | 50 | 960 | I will go to the movie theater next year. 来年、映画館に行きます。 |
| 26 | 25 | 0 | 25 | 200 | I will read a diary in the classroom. 教室で日記を読みます。 |
| 27 | 45 | 1 | 44 | 704 | I go to the library by bicycle. 自転車で図書館に行きます。 |
| 28 | 72 | 0 | 72 | 576 | My older sister also likes chicken. 姉も鶏肉が好きです。 |
| 29 | 32 | 0 | 32 | 704 | My younger sister did not eat anything this morning. 今朝、妹は何も食べませんでした。 |
| 30 | 80 | 0 | 80 | 320 | Is my younger sister at the hotel? 妹はホテルにいますか。 |
| 31 | 20 | 0 | 20 | 160 | I bought things like a pen and a magazine. ペンや雑誌を買いました。 |
| 32 | 50 | 5 | 45 | 360 | I walked from the hotel to the station. ホテルから駅まで歩きました。 |
| 33 | 64 | 0 | 64 | 2048 | My mother will come home around seven o'clock. 母は七時ごろ帰ります。 |
| 34 | 40 | 0 | 40 | 768 | Where will my younger sister go next month? 来月、妹はどこに行きますか。 |
| 35 | 40 | 0 | 40 | 768 | My father went somewhere the day before yesterday. 一昨日、父はどこかに行きました。 |
| 36 | 80 | 0 | 80 | 1280 | My younger brother will talk to anyone at the library. 弟は図書館で誰とでも話します。 |
| 37 | 50 | 0 | 50 | 380 | This pen is black and inexpensive. このペンは黒くて、安いです。 |
| 38 | 40 | 0 | 40 | 320 | This library is beautiful and large. この図書館は綺麗で、大きいです。 |
| 39 | 45 | 0 | 45 | 720 | I ate pork and then drank milk. 豚肉を食べて、牛乳を飲みました。 |
| 40 | 25 | 0 | 25 | 400 | After drinking coffee, I will read a letter. コーヒーを飲んでから、手紙を読みます。 |
| 41 | 50 | 0 | 50 | 380 | I want a blue wallet. 青い財布が欲しいです。 |
| 42 | 36 | 0 | 36 | 720 | I want to eat fruit next week. 来週、果物を食べたいです。 |
| 43 | 40 | 0 | 40 | 320 | My friend is reading a newspaper. 友達は新聞を読んでいます。 |
| 44 | 100 | 29 | 71 | 274 | Please buy this umbrella. この傘を買ってください。 |
| 45 | 100 | 29 | 71 | 274 | Please do not buy that book. その本を買わないでください。 |
| 46 | 160 | 2 | 158 | 1232 | I received a map from my father. 父に地図をもらいました。 |
| 47 | 140 | 0 | 140 | 546 | I gave a magazine to my younger brother. 弟に雑誌をあげました。 |
| 48 | 160 | 1 | 159 | 620 | My teacher gave me a camera. 先生がカメラをくれました。 |
| 49 | 70 | 0 | 70 | 1120 | Let's go to the university on Friday. 金曜日に大学へ行きましょう。 |
| 50 | 50 | 0 | 50 | 960 | Shall we go to the hotel the day after tomorrow? 明後日、ホテルに行きましょうか。 |
| 51 | 21 | 0 | 21 | 336 | Would you like to have tea with me on Monday? 月曜日に一緒にお茶を飲みませんか。 |
| 52 | 160 | 0 | 160 | 1248 | This is the shirt that my older sister bought. これは姉が買ったシャツです。 |
| 53 | 32 | 0 | 32 | 640 | My teacher is too busy to come tomorrow. 先生は忙しいから、明日は来ません。 |
| 54 | 50 | 0 | 50 | 1480 | This coat is yellow, but that coat is not. このコートは黄色いですが、あのコートは黄色くないです。 |
| 55 | 40 | 0 | 40 | 160 | This school is very new. この学校はとても新しいです。 |
| 56 | 40 | 0 | 40 | 320 | My mother often drinks water. 母はよく水を飲みます。 |
| 57 | 24 | 0 | 24 | 192 | My younger sister has already eaten lunch. 妹はもう昼ご飯を食べました。 |
| 58 | 40 | 0 | 40 | 1280 | My younger brother reads a book quietly in the café. 弟は喫茶店で静かに本を読みます。 |
| 59 | 25 | 0 | 25 | 240 | The kitchen got brighter last year. 去年、台所が明るくなりました。 |
| 60 | 50 | 0 | 50 | 190 | I'll take the blue bag. かばんは青いのにします。 |
| 61 | 40 | 0 | 40 | 640 | My father drinks water when studying. 父は勉強するとき、水を飲みます。 |
| 62 | 40 | 0 | 40 | 1280 | My friend drinks black tea before going to bed. 友達は寝る前に紅茶を飲みます。 |
| 63 | 75 | 0 | 75 | 2880 | Last month, after eating lunch, I read a magazine. 先月、昼ご飯を食べたあとで、雑誌を読みました。 |
| 64 | 160 | 0 | 160 | 2496 | I will go with my mother to buy a notebook. 母とノートを買いに行きます。 |
| 65 | 250 | 50 | 200 | 5920 | The blue pen is more expensive than the yellow one. 青いペンは黄色いペンより高いです。 |
| 66 | 250 | 50 | 200 | 5920 | Which guitar is cheaper, the yellow one or the white one? 黄色いギターと白いギターとどちらが安いですか。 |
| 67 | 72 | 0 | 72 | 1152 | My mother likes meat best. 母は肉が一番好きです。 |
| 68 | 20 | 0 | 20 | 640 | On Sundays, I do things like drink tea and read a magazine. 日曜日はお茶を飲んだり、雑誌を読んだりします。 |
| 69 | 72 | 0 | 72 | 2304 | My friend likes eating fruit. 友達は果物を食べることが好きです。 |
| 70 | 40 | 0 | 40 | 160 | My mother can play the guitar. 母はギターができます。 |
| 71 | 32 | 0 | 32 | 256 | My younger brother can read English. 弟は英語を読むことができます。 |
| 72 | 32 | 0 | 32 | 512 | My friend can write hiragana. 友達は平仮名が書けます。 |

## N5 curriculum recheck (2027-01-01)

The static lesson cards are separate from the generated template exercises above.
The N5 pack has **72 lessons, 288 examples, 216 quiz keys, 738 vocabulary cards
and 80 kanji**. These are counts in this app, not exhaustive official JLPT lists.

- The UI presents choices in their authored order. Previously the first option
  answered **210 of 216** questions correctly. Existing display/plain-text pairs
  were sorted together using SHA-256 of the UTF-8 string
  `<raw lesson id>|<quiz id>|<plain choice>` (ascending digest), without changing
  the key. Now the correct position counts are **52 / 57 / 51 / 56**.
- 41 questions also received substantive edits: explicit tense/polarity, topic
  vs. subject or object, and invitation register where another answer would
  have been valid. ぐらい ceased to be a false option for an approximate clock
  time; it remains a valid approximate-duration answer. Eight example sentences
  or translations were revised, including 一週間(いっしゅうかん).
- 33 vocabulary cards received corrections. Everyday 四つ, 六つ and 八つ have
  small っ; 伯父 is おじ, not おじさん. 人 when **counting** people is にん;
  the nationality suffix is じん. The five cards whose primary readings
  changed keep their original opaque IDs, so existing writing progress survives.
  See Japan Foundation's [counter chart](https://www.erin.jpf.go.jp/materials/key-phrases/download/erin_lesson08_key-phrases_explanation_id.pdf)
  and [Irodori vocabulary](https://www.irodori.jpf.go.jp/assets/data/wordlist_Y.pdf).
- 気 no longer teaches き as a kun reading. For the common on readings キ/ケ see
  [Kanjipedia's dictionary entry](https://www.kanjipedia.jp/kanji/0001184900).
  Readings on the cards are selected for learners, not exhaustive.
- Restored the missing N5 kanji metadata input to the writing-data builder
  from Study Canvas’s shipped metadata, with the reading corrections. All
  **459 ordered paths** across the 80 kanji independently matched the SVG path
  sequences in [KanjiVG r20260714](https://github.com/KanjiVG/kanjivg/tree/d95a97627fd9fe5b2c8d06ca81e38149609c0c1e).
  So did the 433 paths across the 148 individual kana/small-kana glyphs. The
  builder now pins that revision. Path data adapted to JSON from KanjiVG by
  Ulrich Apel are [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/);
  attribution and links travel in both writing assets.
- The raw sources predate this pass. No external textbook exercises were
  imported. The previous source labels in raw grammar metadata are retained
  as historical records, not evidence of an independent review of this revision.
  Automated schema, paired alternatives, kana and stroke checks are not a
  native-speaker certification or a mock-exam score.

Run `python -m unittest discover -s scripts -p 'test_curriculum_pipeline.py'`
and `python scripts/curriculum_pipeline.py --level n5 --verify` for the
offline structural, ID, pinned path ordering and correction regression checks.
