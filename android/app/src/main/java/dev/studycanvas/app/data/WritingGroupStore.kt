package dev.studycanvas.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Transaction
import dev.studycanvas.app.writing.WritingGroup

@Dao
interface WritingGroupDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMissingGroup(group: LessonEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMissingPads(pads: List<LessonElementEntity>)

    @Transaction
    suspend fun ensurePads(group: LessonEntity, pads: List<LessonElementEntity>) {
        addMissingGroup(group)
        addMissingPads(pads)
    }
}

/** Never REPLACE the group parent: deleting it would cascade to the user's saved ink.
 * The original group/character/mode pair remains the key on strokes and attempts. Only the
 * global elements table needs the group prefix, as a kana may occur in several groups.
 */
suspend fun WritingGroupDao.prepare(group: WritingGroup, modes: List<String>) {
    val pads = group.characters.flatMap { ch -> modes.map { mode ->
        LessonElementEntity(id = "${group.id}/${ch.id}:$mode", lessonId = group.id, kind = "writing",
            x = 0f, y = 0f, width = 0f, height = 0f, movable = false)
    } }
    ensurePads(LessonEntity(id = group.id, title = group.title, status = "writing"), pads)
}
