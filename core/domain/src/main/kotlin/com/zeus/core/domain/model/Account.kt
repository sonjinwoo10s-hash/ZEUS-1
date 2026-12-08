package com.zeus.core.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class Credentials(
    val providerType: DebridProviderType,
    val apiKey: String,
    val label: String = "",
)

@Immutable
data class Account(
    val id: String,
    val providerType: DebridProviderType,
    val username: String,
    val email: String = "",
    val isPremium: Boolean = true,
    val premiumExpiresEpochMs: Long? = null,
    val points: Long = 0L,
    val storageUsedBytes: Long = 0L,
    val storageTotalBytes: Long = 0L,
    val isActive: Boolean = false,
    val lastSyncedEpochMs: Long = 0L,
)

@Immutable
data class AccountInfo(
    val username: String,
    val email: String,
    val isPremium: Boolean,
    val premiumExpiresEpochMs: Long?,
    val points: Long,
    val storageUsedBytes: Long,
    val storageTotalBytes: Long,
)
