package com.zeus.core.data

import com.zeus.core.data.parser.EpisodeParser
import java.util.stream.Stream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

class EpisodeParserTest {

    private val parser = EpisodeParser()

    data class ExpectedParse(
        val input: String,
        val title: String,
        val year: Int? = null,
        val season: Int? = null,
        val episode: Int? = null,
        val episodeEnd: Int? = null,
        val quality: String? = null,
        val language: String? = null,
        val releaseGroup: String? = null,
        val isMulti: Boolean = false,
    )

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("episodeCases")
    fun `parses diverse episode filenames accurately`(expected: ExpectedParse) {
        val actual = parser.parse(expected.input)
        assertEquals(expected.title, actual.title, "Title mismatch for: ${expected.input}")
        assertEquals(expected.year, actual.year, "Year mismatch for: ${expected.input}")
        assertEquals(expected.season, actual.season, "Season mismatch for: ${expected.input}")
        assertEquals(expected.episode, actual.episode, "Episode mismatch for: ${expected.input}")
        assertEquals(expected.episodeEnd, actual.episodeEnd, "EpisodeEnd mismatch for: ${expected.input}")
        assertEquals(expected.quality, actual.quality, "Quality mismatch for: ${expected.input}")
        assertEquals(expected.language, actual.language, "Language mismatch for: ${expected.input}")
        assertEquals(expected.releaseGroup, actual.releaseGroup, "ReleaseGroup mismatch for: ${expected.input}")
        assertEquals(expected.isMulti, actual.isMulti, "isMulti mismatch for: ${expected.input}")
    }

    companion object {
        @JvmStatic
        fun episodeCases(): Stream<Arguments> = listOf(
            // Standard SxxExx (1-10)
            ExpectedParse("Breaking.Bad.S01E01.720p.BluRay.x264-DEMAND.mkv", "Breaking Bad", null, 1, 1, null, "720p", null, "DEMAND"),
            ExpectedParse("Severance.S02E01.Hello.Ms.Cobel.1080p.WEB-DL-NTb.mkv", "Severance", null, 2, 1, null, "1080p", null, "NTb"),
            ExpectedParse("The.Last.of.Us.S01E03.2160p.WEB-DL.H265-FLUX.mkv", "The Last of Us", null, 1, 3, null, "2160p", null, "FLUX"),
            ExpectedParse("Silo.2023.S02E10.4K.HDR.x265-ETHEL.mp4", "Silo", 2023, 2, 10, null, "2160p", null, "ETHEL"),
            ExpectedParse("Fallout.2024.S01E08.UHD.BluRay-SPARKS.mkv", "Fallout", 2024, 1, 8, null, "2160p", null, "SPARKS"),
            ExpectedParse("Andor.S01.E12.Rix.Road.1080p.WEB-DL.mkv", "Andor", null, 1, 12, null, "1080p", null, null),
            ExpectedParse("House.of.the.Dragon.S02E04.1080p.H264-KOGi.mkv", "House of the Dragon", null, 2, 4, null, "1080p", null, "KOGi"),
            ExpectedParse("Succession.S4E10.With.Open.Eyes.720p.mkv", "Succession", null, 4, 10, null, "720p", null, null),
            ExpectedParse("Dark.S03E08.Das.Paradies.GERMAN.1080p.WEB-DL.mkv", "Dark", null, 3, 8, null, "1080p", "DE", null),
            ExpectedParse("Shogun.2024.S01E09.Crimson.Sky.480p.x264.avi", "Shogun", 2024, 1, 9, null, "480p", null, null),

            // 1x05 and Season X Episode Y formats (11-18)
            ExpectedParse("Lost.1x01.Pilot.720p.HDTV.mkv", "Lost", null, 1, 1, null, "720p", null, null),
            ExpectedParse("The.Wire.4x13.Final.Grades.1080p.BluRay.mkv", "The Wire", null, 4, 13, null, "1080p", null, null),
            ExpectedParse("Friends.10x17.The.Last.One.Part.1.480p.mkv", "Friends", null, 10, 17, null, "480p", null, null),
            ExpectedParse("Game.of.Thrones.Season 3 Episode 9.1080p.BluRay.mkv", "Game of Thrones", null, 3, 9, null, "1080p", null, null),
            ExpectedParse("The.Office.US.Season.2.Episode.12.The.Injury.720p.mp4", "The Office US", null, 2, 12, null, "720p", null, null),
            ExpectedParse("Fargo (2014) Season 1 Episode 1 - The Crocodile Dilemma.mkv", "Fargo", 2014, 1, 1, null, null, null, null),
            ExpectedParse("Twin.Peaks.1990.1x08.The.Last.Evening.BluRay.mkv", "Twin Peaks", 1990, 1, 8, null, "BluRay", null, null),
            ExpectedParse("Mr.Robot.S04E07.Proxy.Authentication.Required.1080p.WEBRip.mkv", "Mr Robot", null, 4, 7, null, "1080p", null, null),

            // Multi-episode formats (19-25)
            ExpectedParse("Stranger.Things.S01E01E02.1080p.WEB-DL-NTG.mkv", "Stranger Things", null, 1, 1, 2, "1080p", null, "NTG", true),
            ExpectedParse("The.Witcher.S03E06-E08.2160p.WEB-DL-FLUX.mkv", "The Witcher", null, 3, 6, 8, "2160p", null, "FLUX", true),
            ExpectedParse("Arcane.S01E04-06.1080p.NF.WEB-DL.mkv", "Arcane", null, 1, 4, 6, "1080p", null, null, true),
            ExpectedParse("Chernobyl.S01E01E02.1080p.BluRay-ROVERS.mkv", "Chernobyl", null, 1, 1, 2, "1080p", null, "ROVERS", true),
            ExpectedParse("Avatar.The.Last.Airbender.S03E18-E21.720p.mkv", "Avatar The Last Airbender", null, 3, 18, 21, "720p", null, null, true),
            ExpectedParse("Better.Call.Saul.S06E12E13.1080p.AMZN.WEB-DL.mkv", "Better Call Saul", null, 6, 12, 13, "1080p", null, null, true),
            ExpectedParse("Invincible.S02E01-E04.MULTI.1080p.mkv", "Invincible", null, 2, 1, 4, "1080p", "MULTI", null, true),

            // Anime / Fansub formats (26-34)
            ExpectedParse("[SubsPlease] Jujutsu Kaisen - 24 (1080p) [ABC123].mkv", "Jujutsu Kaisen", null, 1, 24, null, "1080p", null, "SubsPlease"),
            ExpectedParse("[Erai-raws] Solo Leveling - 12 [1080p][Multiple Subtitle].mkv", "Solo Leveling", null, 1, 12, null, "1080p", null, "Erai-raws"),
            ExpectedParse("[Judas] Attack on Titan S4 - 28 [1080p][HEVC].mkv", "Attack on Titan", null, 4, 28, null, "1080p", null, "Judas"),
            ExpectedParse("[HorribleSubs] Demon Slayer - 19 [720p].mkv", "Demon Slayer", null, 1, 19, null, "720p", null, "HorribleSubs"),
            ExpectedParse("Vinland Saga S2 - 09 [1080p].mkv", "Vinland Saga", null, 2, 9, null, "1080p", null, null),
            ExpectedParse("Frieren Beyond Journeys End - 28v2 [1080p].mkv", "Frieren Beyond Journeys End", null, 1, 28, null, "1080p", null, null),
            ExpectedParse("One.Piece.EP1100.1080p.WEB-DL.mkv", "One Piece", null, 1, 1100, null, "1080p", null, null),
            ExpectedParse("Chainsaw.Man.2022.EP01.1080p.CR.WEB-DL-VARYG.mkv", "Chainsaw Man", 2022, 1, 1, null, "1080p", null, "VARYG"),
            ExpectedParse("[ToonsHub] Dandadan - 07 [1080p][DUAL].mkv", "Dandadan", null, 1, 7, null, "1080p", "DUAL", "ToonsHub"),

            // Compact SEE formats (35-38)
            ExpectedParse("The.Simpsons.3502.720p.HDTV.x264-SYNCOPY.mkv", "The Simpsons", null, 35, 2, null, "720p", null, "SYNCOPY"),
            ExpectedParse("South.Park.105.720p.HDTV.mkv", "South Park", null, 1, 5, null, "720p", null, null),
            ExpectedParse("Seinfeld.912.1080p.WEB-DL.mkv", "Seinfeld", null, 9, 12, null, "1080p", null, null),
            ExpectedParse("Dexter.412.720p.BluRay.mkv", "Dexter", null, 4, 12, null, "720p", null, null),

            // Arabic / Multi-language & Folder Paths (39-46)
            ExpectedParse("Al.Hayba.S01E03.ARABIC.1080p.WEB-DL-ZEUS.mkv", "Al Hayba", null, 1, 3, null, "1080p", "AR", "ZEUS"),
            ExpectedParse("[AR] Rawabi.School.for.Girls.S02E06.1080p.WEB-DL.mkv", "Rawabi School for Girls", null, 2, 6, null, "1080p", "AR", "AR"),
            ExpectedParse("Jinn.2019.S01E01.ARABIC.1080p.NF.WEB-DL.mkv", "Jinn", 2019, 1, 1, null, "1080p", "AR", null),
            ExpectedParse("/Series/True.Detective/Season.01/True.Detective.S01E04.Who.Goes.There.1080p.BluRay.mkv", "True Detective", null, 1, 4, null, "1080p", null, null),
            ExpectedParse("C:\\Downloads\\The.Bear\\The.Bear.2022.S03E01.2160p.WEB-DL-FLUX.mkv", "The Bear", 2022, 3, 1, null, "2160p", null, "FLUX"),
            ExpectedParse("Lupin.S01E05.FRENCH.1080p.WEB-DL-FRATERNiTY.mkv", "Lupin", null, 1, 5, null, "1080p", "FR", "FRATERNiTY"),
            ExpectedParse("Money.Heist.S05E10.SPANISH.1080p.REMUX.mkv", "Money Heist", null, 5, 10, null, "1080p", "ES", null),
            ExpectedParse("2099.Show.S01E01.720p.HDTV.mp4", "Show", 2099, 1, 1, null, "720p", null, null),
        ).map { Arguments.of(it) }.stream()
    }
}
