package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "conversion_history")
data class ConversionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val outputName: String,
    val outputPath: String,
    val sourceName: String,
    val sourceExtension: String,
    val targetExtension: String,
    val category: String, // VIDEO, IMAGE, AUDIO
    val sourceSizeBytes: Long,
    val outputSizeBytes: Long,
    val savedPublicUri: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)
