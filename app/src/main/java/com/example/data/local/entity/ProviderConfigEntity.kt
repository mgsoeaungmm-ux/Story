package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "provider_configs")
data class ProviderConfigEntity(
    @PrimaryKey val providerId: String,
    val displayName: String,
    val baseUrl: String,
    val selectedModel: String,
    val isPrimary: Boolean,
    val isEnabled: Boolean = true,
    val supportsVisionConditioning: Boolean,
    val lastValidatedAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis()
)
