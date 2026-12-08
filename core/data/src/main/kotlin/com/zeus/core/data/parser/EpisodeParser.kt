package com.zeus.core.data.parser

import com.zeus.core.domain.model.ParsedEpisode
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EpisodeParser @Inject constructor() {

    fun parse(rawInput: String): ParsedEpisode {
        val fileOnly = rawInput.substringAfterLast('/').substringAfterLast('\\').trim()
        val baseName = stripVideoExtension(fileOnly)

        var working = baseName
        var leadingGroup: String? = null

        // Extract leading [SubGroup]
        val leadingBracket = LEADING_BRACKET_REGEX.find(working)
        if (leadingBracket != null) {
            leadingGroup = leadingBracket.groupValues[1].trim()
            working = working.removeRange(leadingBracket.range).trim()
        }

        val quality = extractQuality(baseName)
        val language = extractLanguage(baseName)
        val trailingGroup = extractTrailingGroup(baseName)
        val releaseGroup = (leadingGroup ?: trailingGroup)?.takeIf { it.isNotBlank() }

        var season: Int? = null
        var episode: Int? = null
        var episodeEnd: Int? = null
        var isMulti = false
        var cutIndex = working.length

        // 1) Multi-episode S01E05E06 or S01E05-E07 or S01E05-07
        val multiRangeMatch = MULTI_RANGE_REGEX.find(working)
        if (multiRangeMatch != null) {
            season = multiRangeMatch.groupValues[1].toIntOrNull()
            episode = multiRangeMatch.groupValues[2].toIntOrNull()
            episodeEnd = multiRangeMatch.groupValues[3].toIntOrNull()
            isMulti = episode != null && episodeEnd != null && episodeEnd > episode
            cutIndex = minOf(cutIndex, multiRangeMatch.range.first)
        } else {
            val multiRepeatMatch = MULTI_REPEAT_REGEX.find(working)
            if (multiRepeatMatch != null) {
                season = multiRepeatMatch.groupValues[1].toIntOrNull()
                episode = multiRepeatMatch.groupValues[2].toIntOrNull()
                episodeEnd = multiRepeatMatch.groupValues[3].toIntOrNull()
                isMulti = episode != null && episodeEnd != null && episodeEnd > episode
                cutIndex = minOf(cutIndex, multiRepeatMatch.range.first)
            }
        }

        // 2) Standard S01E05 / S01.E05 / S1E5
        if (season == null) {
            val sxe = SXE_REGEX.find(working)
            if (sxe != null) {
                season = sxe.groupValues[1].toIntOrNull()
                episode = sxe.groupValues[2].toIntOrNull()
                cutIndex = minOf(cutIndex, sxe.range.first)
            }
        }

        // 3) 1x05 / 01x05
        if (season == null) {
            val xFormat = X_FORMAT_REGEX.find(working)
            if (xFormat != null) {
                season = xFormat.groupValues[1].toIntOrNull()
                episode = xFormat.groupValues[2].toIntOrNull()
                cutIndex = minOf(cutIndex, xFormat.range.first)
            }
        }

        // 4) Season 1 Episode 5
        if (season == null) {
            val wordMatch = WORD_SEASON_EPISODE_REGEX.find(working)
            if (wordMatch != null) {
                season = wordMatch.groupValues[1].toIntOrNull()
                episode = wordMatch.groupValues[2].toIntOrNull()
                cutIndex = minOf(cutIndex, wordMatch.range.first)
            }
        }

        // 5) Anime / Fansub absolute episode: "Show S2 - 04" or "Show - 12" or "Show EP12"
        if (season == null) {
            val sDashMatch = SEASON_DASH_EP_REGEX.find(working)
            if (sDashMatch != null) {
                season = sDashMatch.groupValues[1].toIntOrNull()
                episode = sDashMatch.groupValues[2].toIntOrNull()
                cutIndex = minOf(cutIndex, sDashMatch.range.first)
            } else {
                val epWordMatch = EP_TOKEN_REGEX.find(working)
                if (epWordMatch != null) {
                    season = 1
                    episode = epWordMatch.groupValues[1].toIntOrNull()
                    cutIndex = minOf(cutIndex, epWordMatch.range.first)
                } else {
                    val dashMatch = ANIME_DASH_REGEX.find(working)
                    if (dashMatch != null) {
                        val candidate = dashMatch.groupValues[1].toIntOrNull()
                        if (candidate != null && candidate !in 1900..2099) {
                            season = 1
                            episode = candidate
                            cutIndex = minOf(cutIndex, dashMatch.range.first)
                        }
                    }
                }
            }
        }

        // 6) Compact 3-4 digit pattern e.g. Show.Name.105.720p (only when surrounded by separators and followed by quality/metadata)
        if (season == null) {
            val compactMatch = COMPACT_SEE_REGEX.find(working)
            if (compactMatch != null) {
                val numStr = compactMatch.groupValues[1]
                val sNum = if (numStr.length == 3) numStr.take(1).toInt() else numStr.take(2).toInt()
                val eNum = numStr.takeLast(2).toInt()
                if (sNum in 1..60 && eNum in 1..99 && numStr.toInt() !in 1900..2099 &&
                    numStr != "720" && numStr != "480" && numStr != "264" && numStr != "265"
                ) {
                    season = sNum
                    episode = eNum
                    cutIndex = minOf(cutIndex, compactMatch.range.first)
                }
            }
        }

        val titleSegment = working.substring(0, cutIndex.coerceIn(0, working.length))
        val yearMatch = YEAR_REGEX.findAll(titleSegment).lastOrNull()
        val year = yearMatch?.groupValues?.get(1)?.toIntOrNull()
        val rawTitle = if (yearMatch != null) {
            val beforeYear = titleSegment.substring(0, yearMatch.range.first)
            if (cleanTitle(beforeYear).isNotBlank()) {
                beforeYear
            } else {
                titleSegment.removeRange(yearMatch.range)
            }
        } else {
            titleSegment
        }

        val cleanedTitle = cleanTitle(rawTitle).ifBlank {
            cleanTitle(titleSegment).ifBlank { cleanTitle(baseName) }
        }

        return ParsedEpisode(
            title = cleanedTitle,
            year = year,
            season = season,
            episode = episode,
            episodeEnd = episodeEnd,
            quality = quality,
            language = language,
            releaseGroup = releaseGroup,
            isMulti = isMulti,
        )
    }

    private fun stripVideoExtension(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return if (ext in VIDEO_EXTENSIONS) {
            name.substringBeforeLast('.')
        } else {
            name
        }
    }

    private fun extractQuality(name: String): String? {
        val resMatch = RESOLUTION_REGEX.find(name)
        if (resMatch != null) {
            val raw = resMatch.value.uppercase()
            return if (raw == "4K" || raw == "UHD") "2160p" else raw.lowercase()
        }
        return SOURCE_QUALITY_REGEX.find(name)?.value
    }

    private fun extractLanguage(name: String): String? {
        val bracketTag = BRACKET_LANG_REGEX.find(name)?.groupValues?.get(1)?.uppercase()
        if (!bracketTag.isNullOrBlank()) return bracketTag
        val tokenTag = LANG_TOKEN_REGEX.find(name)?.groupValues?.get(1)?.uppercase()
        return when (tokenTag) {
            "ARABIC", "AR" -> "AR"
            "ENGLISH", "ENG" -> "EN"
            "MULTI" -> "MULTI"
            "FRENCH", "FR" -> "FR"
            "GERMAN", "DE" -> "DE"
            "SPANISH", "ES" -> "ES"
            "JAPANESE", "JP", "JAP" -> "JP"
            "DUAL" -> "DUAL"
            else -> tokenTag
        }
    }

    private fun extractTrailingGroup(name: String): String? {
        val withoutBrackets = name.replace(ANY_BRACKET_REGEX, "").trim()
        val match = TRAILING_GROUP_REGEX.find(withoutBrackets) ?: return null
        val candidate = match.groupValues[1]
        if (candidate.uppercase() in NON_GROUP_TOKENS) return null
        if (candidate.all { it.isDigit() }) return null
        return candidate
    }

    private fun cleanTitle(raw: String): String {
        var cleaned = raw
            .replace(ANY_BRACKET_REGEX, " ")
            .replace(PAREN_YEAR_REGEX, " ")
            .replace('.', ' ')
            .replace('_', ' ')
        cleaned = NOISE_TOKENS_REGEX.replace(cleaned, " ")
        cleaned = cleaned
            .replace(Regex("""[\s\-–—:]+$"""), "")
            .replace(Regex("""^[\s\-–—:]+"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        return cleaned
    }

    companion object {
        private val VIDEO_EXTENSIONS = setOf(
            "mkv", "mp4", "avi", "mov", "wmv", "flv", "webm", "m4v", "ts", "m2ts",
        )
        private val LEADING_BRACKET_REGEX = Regex("""^\[([^\]]{2,40})]""")
        private val ANY_BRACKET_REGEX = Regex("""\[[^\]]*]""")
        private val PAREN_YEAR_REGEX = Regex("""\((19\d{2}|20\d{2})\)""")
        private val YEAR_REGEX = Regex("""(?:^|[\s._\-(])((?:19|20)\d{2})(?=$|[\s._\-)])""")
        private val MULTI_RANGE_REGEX = Regex("""(?i)\bS(\d{1,2})[.\s_-]?E(\d{1,3})\s*-\s*E?(\d{1,3})\b""")
        private val MULTI_REPEAT_REGEX = Regex("""(?i)\bS(\d{1,2})[.\s_-]?E(\d{1,3})E(\d{1,3})\b""")
        private val SXE_REGEX = Regex("""(?i)\bS(\d{1,2})[.\s_-]?E(\d{1,3})\b""")
        private val X_FORMAT_REGEX = Regex("""(?i)\b(\d{1,2})x(\d{1,3})\b""")
        private val WORD_SEASON_EPISODE_REGEX = Regex("""(?i)\bSeason[.\s_-]?(\d{1,2})[.\s_-]+Episode[.\s_-]?(\d{1,3})\b""")
        private val SEASON_DASH_EP_REGEX = Regex("""(?i)\bS(\d{1,2})\s*[-–]\s*(\d{1,3})\b""")
        private val EP_TOKEN_REGEX = Regex("""(?i)\b(?:EP|E|Episode)[.\s_-]?(\d{1,4})\b""")
        private val ANIME_DASH_REGEX = Regex("""\s[-–]\s(\d{1,3})(?=v\d|\s|\[|\(|$)""")
        private val COMPACT_SEE_REGEX = Regex("""(?i)(?:^|[.\s_-])(\d{3,4})(?=[.\s_-]+(?:2160p|1080p|720p|480p|4K|HDTV|WEB|BluRay|x264|x265|H\.?264|H\.?265|HEVC))""")
        private val RESOLUTION_REGEX = Regex("""(?i)\b(2160p|1080p|720p|480p|4K|UHD)\b""")
        private val SOURCE_QUALITY_REGEX = Regex("""(?i)\b(BluRay|WEB-DL|WEBRip|HDTV|REMUX)\b""")
        private val BRACKET_LANG_REGEX = Regex("""(?i)\[(AR|EN|ENG|FR|DE|ES|JP|MULTI|DUAL|ARABIC)]""")
        private val LANG_TOKEN_REGEX = Regex("""(?i)(?:^|[.\s_-])(ARABIC|ENGLISH|ENG|MULTI|DUAL|FRENCH|GERMAN|SPANISH|JAPANESE)(?=$|[.\s_-])""")
        private val TRAILING_GROUP_REGEX = Regex("""-([A-Za-z0-9]{2,16})$""")
        private val NON_GROUP_TOKENS = setOf(
            "DL", "RIP", "X264", "X265", "H264", "H265", "HEVC", "AAC", "AC3", "DTS",
            "WEB", "HDTV", "BLURAY", "1080P", "720P", "2160P", "480P", "HDR", "10BIT",
        )
        private val NOISE_TOKENS_REGEX = Regex(
            """(?i)\b(2160p|1080p|720p|480p|4K|UHD|WEB-DL|WEBRip|WEB|BluRay|BDRip|HDTV|REMUX|x264|x265|H264|H265|HEVC|AVC|10bit|AAC|AC3|EAC3|DDP5\.?1|DTS|ATMOS|TRUEHD|HDR10\+?|HDR|DV|PROPER|REPACK|INTERNAL|MULTI|SUBBED|DUBBED)\b""",
        )
    }
}
