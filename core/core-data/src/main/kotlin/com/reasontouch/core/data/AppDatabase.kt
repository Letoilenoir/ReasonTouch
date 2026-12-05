package com.reasontouch.core.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.reasontouch.core.composition.SectionMarker
import com.reasontouch.core.composition.SectionMarkerDao

val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE sessions ADD COLUMN padArchetype TEXT NOT NULL DEFAULT 'SUSTAINED_SWELL'")
    }
}

@Database(
    entities = [
        Session::class,
        MidiTrack::class,
        NoteEvent::class,
        ChordEvent::class,
        StrumPattern::class,
        StrumStep::class,
        SectionMarker::class
    ],
    version = 9,
    exportSchema = false
)
@TypeConverters(PadArchetypeTypeConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun midiTrackDao(): MidiTrackDao
    abstract fun noteEventDao(): NoteEventDao
    abstract fun chordEventDao(): ChordEventDao
    abstract fun strumPatternDao(): StrumPatternDao
    abstract fun strumStepDao(): StrumStepDao
    abstract fun sectionMarkerDao(): SectionMarkerDao
}
