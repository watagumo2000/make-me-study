package com.makemestudy.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.makemestudy.core.data.database.MakeMeStudyDatabase
import com.makemestudy.core.data.repository.DefaultQuestionRepository
import com.makemestudy.core.data.repository.DefaultStatsRepository
import com.makemestudy.core.data.repository.RoomTimeAccountRepository
import com.makemestudy.core.domain.economy.AnsweredQuestion
import com.makemestudy.core.domain.economy.EconomyRules
import com.makemestudy.core.domain.economy.TimeEconomy
import com.makemestudy.core.domain.quiz.QuestionPicker
import com.makemestudy.core.domain.quiz.SkillLevelCalculator
import com.makemestudy.core.domain.stats.StudyStatsCalculator
import com.makemestudy.core.model.RecoveryTier
import com.makemestudy.core.model.Skill
import com.makemestudy.core.testing.MutableClock
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StatsRepositoryTest {

    private val dispatcher = StandardTestDispatcher()
    private val testScope = TestScope(dispatcher)
    private val clock = MutableClock(Instant.parse("2026-12-10T03:00:00Z"))
    private val economy = TimeEconomy(EconomyRules(zone = ZoneId.of("Asia/Tokyo")))
    private lateinit var database: MakeMeStudyDatabase
    private lateinit var questions: DefaultQuestionRepository
    private lateinit var account: RoomTimeAccountRepository
    private lateinit var stats: DefaultStatsRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MakeMeStudyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val source = questionSource(context, dispatcher)
        questions =
            DefaultQuestionRepository(
                source,
                database.answerDao(),
                QuestionPicker(),
                SkillLevelCalculator(),
                economy,
                clock,
            )
        account = RoomTimeAccountRepository(database.timeAccountDao(), economy, clock)
        stats = DefaultStatsRepository(
            answerDao = database.answerDao(),
            timeAccountDao = database.timeAccountDao(),
            questionSource = source,
            calculator = StudyStatsCalculator(economy),
            skillLevelCalculator = SkillLevelCalculator(),
            economy = economy,
            clock = clock,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `英訳和訳の点数を保存し、復習の状況に反映する`() = testScope.runTest {
        val (low, high) = questions.pickQuestions(RecoveryTier.TRANSLATION)
        questions.recordAnswer(low.id, correct = false, tier = RecoveryTier.TRANSLATION, score = 4)
        questions.recordAnswer(high.id, correct = true, tier = RecoveryTier.TRANSLATION, score = 9)
        assertEquals(listOf(4, 9), database.answerDao().getAll().map { it.score })

        clock.advance(15.minutes)

        // 点が低い文だけ、10分後に予定日が来る
        val review = stats.stats.first().review
        assertEquals(2, review.learning)
        assertEquals(1, review.due)
        assertEquals(low.id, questions.pickQuestions(RecoveryTier.TRANSLATION).first().id)
    }

    @Test
    fun `解答と家計簿から統計を作る`() = testScope.runTest {
        // 昨日1問、今日2問（1問まちがい）
        val question = questions.pickQuestions(RecoveryTier.SMALL).single()
        clock.advance((-1).days)
        questions.recordAnswer(question.id, correct = true, tier = RecoveryTier.SMALL)
        clock.advance(1.days)
        questions.recordAnswer(question.id, correct = true, tier = RecoveryTier.SMALL)
        questions.recordAnswer(question.id, correct = false, tier = RecoveryTier.SMALL)
        account.reward(RecoveryTier.SMALL, listOf(AnsweredQuestion(question, correct = true)))
        account.spend(1.minutes, "com.example.video")

        val result = stats.stats.first()

        assertEquals(3, result.totalAnswers)
        assertEquals(2, result.totalCorrect)
        assertEquals(2, result.currentStreak)
        assertEquals(2, result.recentDays.last().answers)
        assertEquals(economy.rewardOf(question), result.recentDays.last().earned)
        assertEquals(1.minutes, result.recentDays.last().used)
        // 問題データの分野（tags）が使われている
        assertTrue(result.categories.isNotEmpty())
        // 分野ごとの実力：答えた問題の分野だけ、3問ぶん動いている
        assertEquals(Skill.entries, result.skillLevels.map { it.skill })
        assertEquals(3, result.skillLevels.single { it.skill == question.type.skill }.answers)
        // 復習：まちがえたばかりの1問は「学習中」で、出し直しは30分後なので、まだ予定日は来ていない
        assertEquals(1, result.review.learning)
        assertEquals(0, result.review.due)
        assertEquals(0, result.review.memorized)
        assertTrue(result.review.total > 100)
    }
}
