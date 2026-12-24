package com.maxrave.domain.data.entities

import androidx.room.Embedded
import androidx.room.Entity

@Entity(tableName = "listen_day", primaryKeys = ["day", "videoId"])
data class ListenDayEntity(
    val day: Long,
    val videoId: String,
    val plays: Int,
    val seconds: Int,
)

data class SongPlays(
    @Embedded val song: SongEntity,
    val plays: Long,
    val seconds: Long,
)
