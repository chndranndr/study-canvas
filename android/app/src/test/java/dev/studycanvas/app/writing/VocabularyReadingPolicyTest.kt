package dev.studycanvas.app.writing

import dev.studycanvas.app.grammar.LevelPack
import dev.studycanvas.app.grammar.StudyLevels
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class VocabularyReadingPolicyTest {
    @Test fun senseAmbiguityAndCopyablePromptsAreNotGraded() {
        val dir = listOf(File("src/main/assets/content"), File("android/app/src/main/assets/content"))
            .first { File(it, "grammar_n5.json").isFile }
        val words = StudyLevels.all.flatMap { level ->
            LevelPack.read(level) { File(dir,it).takeIf { f -> f.isFile }?.readText() }.vocabulary
        }
        val policy = VocabularyReadingPolicy.fromWords(words)
        fun tasks(spelling: String) = words.filter { it.word == spelling }.also { assertTrue(it.isNotEmpty()) }.map(policy::task)
        for (spelling in listOf("金","君","開く")) {
            assertTrue("$spelling must not penalize another reading", tasks(spelling).all { it is ReadingTask.Recall })
        }
        for ((spelling, acceptable) in listOf("行き" to setOf("いき","ゆき"), "湿気" to setOf("しっき","しっけ"),
            "日本" to setOf("にほん","にっぽん"), "銅" to setOf("どう","あかがね"))) {
            for (task in tasks(spelling)) {
                // Different contextual glosses (including cross-level overlaps) may safely downgrade to recall.
                if (task is ReadingTask.Check) assertTrue("$spelling ${task.readings}", task.readings.containsAll(acceptable))
            }
        }
        val stable = tasks("湿気").first() as ReadingTask.Check
        assertTrue(stable.sense.isNotBlank())
        assertTrue(stable.readings.containsAll(listOf("しっき","しっけ")))
        assertTrue(words.filter { it.word == it.reading }.all { policy.task(it) is ReadingTask.Recall })
    }
}
