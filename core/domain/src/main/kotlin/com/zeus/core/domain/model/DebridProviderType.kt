package com.zeus.core.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
enum class DebridProviderType(
    val id: String,
    val displayName: String,
    val baseUrl: String,
    val badgeCode: String,
) {
    TORBOX(
        id = "torbox",
        displayName = "TorBox",
        baseUrl = "https://api.torbox.app/",
        badgeCode = "TB",
    ),
    REAL_DEBRID(
        id = "realdebrid",
        displayName = "Real-Debrid",
        baseUrl = "https://api.real-debrid.com/rest/1.0/",
        badgeCode = "RD",
    ),
    ALL_DEBRID(
        id = "alldebrid",
        displayName = "AllDebrid",
        baseUrl = "https://api.alldebrid.com/v4/",
        badgeCode = "AD",
    ),
    PREMIUMIZE(
        id = "premiumize",
        displayName = "Premiumize",
        baseUrl = "https://www.premiumize.me/api/",
        badgeCode = "PM",
    ),
    DEBRID_LINK(
        id = "debridlink",
        displayName = "Debrid-Link",
        baseUrl = "https://debrid-link.com/api/v2/",
        badgeCode = "DL",
    ),
    OFFCLOUD(
        id = "offcloud",
        displayName = "Offcloud",
        baseUrl = "https://offcloud.com/api/",
        badgeCode = "OC",
    ),
    MOCK(
        id = "mock",
        displayName = "Olympus Sandbox",
        baseUrl = "https://mock.zeus.local/",
        badgeCode = "ZS",
    ),
}
