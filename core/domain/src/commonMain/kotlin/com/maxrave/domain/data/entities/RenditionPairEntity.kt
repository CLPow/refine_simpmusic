package com.maxrave.domain.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "rendition_pair")
data class RenditionPairEntity(
    @PrimaryKey val videoId: String,
    val counterpartId: String?,
    val checkedAt: Long,
)
