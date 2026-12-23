package com.newnet.android.core.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadCommandBuilderTest {

    @Test
    fun buildsMp3WithTrimAndMetadataArgs() {
        val args = DownloadCommandBuilder.buildArgs(
            DownloadSpec(
                url = "https://www.youtube.com/watch?v=abc123",
                format = DownloadFormat.AUDIO_MP3,
                outputDir = "/tmp/out",
                trimRange = TrimRange.FIRST_60S,
                options = SealDownloadOptions(
                    embedMetadata = true,
                    embedThumbnail = true,
                    audioQuality = AudioQualityPreset.HIGH,
                ),
            ),
        )
        assertTrue(args.containsKey("-x"))
        assertEquals(listOf("mp3"), args["--audio-format"])
        assertEquals(listOf("0"), args["--audio-quality"])
        assertEquals(listOf("*00:00-01:00"), args["--download-sections"])
        assertTrue(args.containsKey("--force-keyframes-at-cuts"))
        assertTrue(args.containsKey("--embed-metadata"))
        assertTrue(args.containsKey("--embed-thumbnail"))
    }

    @Test
    fun buildsSealVideoOptionsWithSubtitlesSponsorBlockAndPlaylist() {
        val args = DownloadCommandBuilder.buildArgs(
            DownloadSpec(
                url = "https://www.youtube.com/playlist?list=PL123",
                format = DownloadFormat.VIDEO,
                outputDir = "/tmp/out",
                options = SealDownloadOptions(
                    resolution = VideoResolution.HD_720,
                    videoCodecPreset = VideoCodecPreset.QUALITY,
                    mergeToMkv = true,
                    downloadSubtitles = true,
                    embedSubtitles = true,
                    includeAutoSubtitles = true,
                    subtitleLanguage = "en",
                    subtitleFormat = SubtitleFormat.SRT,
                    sponsorBlockEnabled = true,
                    sponsorBlockCategories = "sponsor,intro",
                    downloadPlaylist = true,
                    concurrentFragments = 8,
                    forceIpv4 = true,
                    rateLimitKbps = 2000,
                ),
            ),
        )
        assertEquals(listOf("res:720,vcodec:vp9.2"), args["-S"])
        assertEquals(listOf("mkv"), args["--merge-output-format"])
        assertTrue(args.containsKey("--yes-playlist"))
        assertTrue(args.containsKey("--write-auto-subs"))
        assertTrue(args.containsKey("--embed-subs"))
        assertEquals(listOf("srt"), args["--convert-subs"])
        assertEquals(listOf("sponsor,intro"), args["--sponsorblock-remove"])
        assertEquals(listOf("8"), args["--concurrent-fragments"])
        assertTrue(args.containsKey("-4"))
        assertEquals(listOf("2000K"), args["-r"])
    }

    @Test
    fun blocksUnsafeCustomTemplateFlags() {
        val args = DownloadCommandBuilder.buildArgs(
            DownloadSpec(
                url = "https://youtu.be/abc123",
                format = DownloadFormat.VIDEO,
                outputDir = "/tmp/out",
                options = SealDownloadOptions(
                    customArgs = "--exec 'rm -rf /' --no-check-certificates --sleep-interval 2",
                ),
            ),
        )
        assertFalse(args.containsKey("--exec"))
        assertFalse(args.containsKey("--no-check-certificates"))
        assertEquals(listOf("2"), args["--sleep-interval"])
    }

    @Test
    fun buildsRingtoneDefaultsToFirst30Seconds() {
        val args = DownloadCommandBuilder.buildArgs(
            DownloadSpec(
                url = "https://youtu.be/abc123",
                format = DownloadFormat.RINGTONE,
                outputDir = "/tmp/out",
            ),
        )
        assertEquals(listOf("m4a"), args["--audio-format"])
        assertEquals(listOf("*00:00-00:30"), args["--download-sections"])
    }

    @Test
    fun buildsGifArgs() {
        val args = DownloadCommandBuilder.buildArgs(
            DownloadSpec(
                url = "https://youtu.be/abc123",
                format = DownloadFormat.GIF,
                outputDir = "/tmp/out",
                trimRange = TrimRange(5, 15),
            ),
        )
        assertEquals(listOf("gif"), args["--recode-video"])
        assertEquals(listOf("*00:05-00:15"), args["--download-sections"])
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInsecureUrl() {
        DownloadCommandBuilder.buildArgs(
            DownloadSpec(
                url = "http://insecure.example/video",
                format = DownloadFormat.VIDEO,
                outputDir = "/tmp/out",
            ),
        )
    }
}
