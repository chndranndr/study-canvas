package dev.studycanvas.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.studycanvas.app.data.*
import dev.studycanvas.app.grammar.LevelPack
import dev.studycanvas.app.ink.*
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WritingStorageJourneyTest {
    @Test fun newHigherLevelWritingPadsAllowForeignKeySafeReadbackAndIdempotentReopen() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "study-writing-test-${UUID.randomUUID()}"
        val group = LevelPack.load(ctx, "N2").kanjiGroups.first()
        val ch = group.characters.first()
        val pad = "${ch.id}:trace"
        fun open() = Room.databaseBuilder(ctx, AppDatabase::class.java, name).build()
        var db = open()
        try {
            db.writingGroupDao().prepare(group, listOf("trace","freehand"))
            val repository = LocalInkRepository(db.inkDao())
            repository.saveStroke(group.id, pad, InkStroke(id = "test-stroke", sequence = 0,
                points = listOf(InkPoint(1f,2f,0), InkPoint(9f,12f,10))))
            db.attemptDao().insertAttempt(ExerciseAttemptEntity(id = "attempt", lessonId = group.id,
                exerciseElementId = pad, recognizedText = ch.character, correct = true))
            db.close()
            db = open()
            db.writingGroupDao().prepare(group, listOf("trace","freehand"))
            assertEquals("test-stroke", LocalInkRepository(db.inkDao()).loadStrokes(group.id,pad).single().id)
            assertTrue(db.attemptEvidenceDao().getLatestAttempt(DEFAULT_LEARNER_ID,group.id,pad)!!.correct)
            assertEquals(group.id, db.attemptEvidenceDao().getAttemptEvidence(DEFAULT_LEARNER_ID).single().lessonId)
            assertNull(db.attemptEvidenceDao().getLatestAttempt(DEFAULT_LEARNER_ID,group.id,"${ch.id}:freehand"))
        } finally { db.close(); ctx.deleteDatabase(name) }
        Unit
    }
}
