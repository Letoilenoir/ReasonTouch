package com.reasontouch.core.data

import androidx.room.TypeConverter

class PadArchetypeTypeConverter {
    @TypeConverter
    fun fromPadArchetype(value: PadArchetype?): String {
        return value?.name ?: PadArchetype.SUSTAINED_SWELL.name
    }

    @TypeConverter
    fun toPadArchetype(value: String?): PadArchetype {
        return runCatching {
            PadArchetype.valueOf(value ?: "SUSTAINED_SWELL")
        }.getOrDefault(PadArchetype.SUSTAINED_SWELL)
    }
}
