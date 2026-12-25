package com.example

import com.example.browser.BrowserAdBlocker
import com.example.browser.BrowserBookmark
import com.example.browser.CapturedMediaFormat
import com.example.browser.HlsParseResult
import com.example.browser.HlsPlaylistParser
import com.example.browser.HtmlVideoExtractor
import com.example.browser.HttpHeadersBundle
import com.example.browser.MediaContentTag
import com.example.browser.MediaSnifferFilter
import com.example.browser.SniffDecision
import com.example.core.DownloadErrorMapper
import com.example.core.DownloadErrorType
import com.example.core.SystemChecks
import com.example.core.VideoQualityOption
import com.example.core.VideoQualityPreference
import com.example.data.DownloadStatus
import com.example.data.SettingsRepository
import com.example.ui.BrowserViewModel
import com.example.worker.DownloadProgressParser
import com.example.worker.HttpHeaderFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.UnknownHostException

class CoreLogicUnitTest {

    @Test
    fun `extractValidUrl parses shared text with title and URL`() {
        val shared = "Harika ders videosu https://example.org/watch?v=abc123 izleyin!"
        assertEquals("https://example.org/watch?v=abc123", SystemChecks.extractValidUrl(shared))
    }

    @Test
    fun `extractValidUrl rejects non-http inputs`() {
        assertNull(SystemChecks.extractValidUrl("sadece metin"))
        assertNull(SystemChecks.extractValidUrl("ftp://example.org/file.mp4"))
        assertNull(SystemChecks.extractValidUrl(""))
    }

    @Test
    fun `error mapper classifies network, storage, unsupported, and DRM errors`() {
        assertEquals(
            DownloadErrorType.NoInternet,
            DownloadErrorMapper.classify(UnknownHostException("unable to resolve host"))
        )
        assertEquals(
            DownloadErrorType.StorageFull,
            DownloadErrorMapper.classify(RuntimeException("ENOSPC: no space left on device"))
        )
        assertEquals(
            DownloadErrorType.UnsupportedSite,
            DownloadErrorMapper.classify(RuntimeException("ERROR: Unsupported URL: https://foo.bar"))
        )
        assertEquals(
            DownloadErrorType.DrmOrProtected,
            DownloadErrorMapper.classify(RuntimeException("This video is DRM protected (Widevine)"))
        )
    }

    @Test
    fun `progress parser extracts download speed and FFmpeg merge stage`() {
        val downloading = DownloadProgressParser.parseLine(
            "[download]  42.5% of ~35.20MiB at  4.12MiB/s ETA 00:05",
            ""
        )
        assertEquals(DownloadStatus.DOWNLOADING, downloading.status)
        assertEquals("4.12 MB/sn", downloading.speedText)

        val merging = DownloadProgressParser.parseLine(
            "[Merger] Merging formats into \"output.mp4\"",
            downloading.speedText
        )
        assertEquals(DownloadStatus.PROCESSING, merging.status)
    }

    @Test
    fun `sniffer filter handles disguised extensions, Content-Type, #EXTM3U peek, blob filtering, and DRM`() {
        // Extensionless URL identified by Content-Type
        val extensionlessMp4 = MediaSnifferFilter.classifyCandidate(
            rawUrl = "https://cdn.example.org/stream/849201",
            contentType = "video/mp4; charset=binary",
            contentLength = 4L * 1024L * 1024L
        )
        assertTrue(extensionlessMp4 is SniffDecision.Captured && extensionlessMp4.format == CapturedMediaFormat.MP4)

        // Disguised .txt / .jpg playlist identified by #EXTM3U first line
        val disguisedHls = MediaSnifferFilter.classifyCandidate(
            rawUrl = "https://cdn.example.org/hls/master.txt?token=xyz",
            contentType = "text/plain",
            bodyPeek = "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-STREAM-INF:BANDWIDTH=2800000\n720.txt"
        )
        assertTrue(disguisedHls is SniffDecision.Captured && disguisedHls.format == CapturedMediaFormat.HLS)

        // HLS .ts and .m4s segments must be ignored
        assertEquals(
            SniffDecision.Ignored,
            MediaSnifferFilter.classifyCandidate("https://stream.example.org/live/seg-001.ts")
        )
        assertEquals(
            SniffDecision.Ignored,
            MediaSnifferFilter.classifyCandidate("https://stream.example.org/live/chunk_12.m4s")
        )

        // Ads and files under 100 KB must be ignored
        assertEquals(
            SniffDecision.Ignored,
            MediaSnifferFilter.classifyCandidate("https://pubads.g.doubleclick.net/video/preroll.mp4")
        )
        assertEquals(
            SniffDecision.Ignored,
            MediaSnifferFilter.classifyCandidate(
                "https://cdn.example.org/tiny.mp4",
                contentType = "video/mp4",
                contentLength = 50L * 1024L
            )
        )

        // blob: URLs must be silently filtered (Ignored) so real underlying .m3u8/.mpd is captured
        assertEquals(
            SniffDecision.Ignored,
            MediaSnifferFilter.classifyCandidate("blob:https://player.example.org/1234-5678")
        )

        // Explicit DRM endpoints must be blocked with clear Turkish warning
        val drm = MediaSnifferFilter.classifyCandidate("https://drm.example.org/widevine/license?id=1")
        assertTrue(drm is SniffDecision.BlockedDrm && drm.reason == MediaSnifferFilter.DRM_WARNING_MESSAGE)
    }

    @Test
    fun `canonicalizeUrl deduplicates rotating query tokens for the same stream`() {
        val urlA = "https://cdn.example.org/vod/movie/master.m3u8?quality=hd&token=aaa111&expires=1700000100"
        val urlB = "https://cdn.example.org/vod/movie/master.m3u8?expires=1700000900&token=bbb222&quality=hd"
        assertEquals(
            MediaSnifferFilter.canonicalizeUrl(urlA),
            MediaSnifferFilter.canonicalizeUrl(urlB)
        )
    }

    @Test
    fun `shouldProbeForDisguisedMedia probes disguised media XHRs and skips normal images and scripts`() {
        assertTrue(
            MediaSnifferFilter.shouldProbeForDisguisedMedia(
                "https://player.example.org/hls/index.txt?t=123",
                requestAcceptHeader = "*/*"
            )
        )
        assertTrue(
            MediaSnifferFilter.shouldProbeForDisguisedMedia(
                "https://cdn.example.org/api/stream/9911",
                requestAcceptHeader = "*/*"
            )
        )
        assertFalse(
            MediaSnifferFilter.shouldProbeForDisguisedMedia(
                "https://cdn.example.org/posters/cover.jpg",
                requestAcceptHeader = "image/avif,image/webp,*/*"
            )
        )
        assertFalse(
            MediaSnifferFilter.shouldProbeForDisguisedMedia(
                "https://cdn.example.org/static/app.js",
                requestAcceptHeader = "*/*"
            )
        )
    }

    @Test
    fun `HttpHeaderFormatter formats CRLF FFmpeg headers with user_agent and strips injected newlines`() {
        val headers = HttpHeadersBundle(
            userAgent = "Mozilla/5.0\r\nInjected: bad",
            referer = "https://iframe.example.org/embed/1",
            origin = "https://iframe.example.org",
            cookie = "sid=abc123"
        )

        val ffmpegHeaders = HttpHeaderFormatter.buildFfmpegHeadersString(headers)
        assertEquals(
            "Referer: https://iframe.example.org/embed/1\r\n" +
                "Origin: https://iframe.example.org\r\n" +
                "Cookie: sid=abc123\r\n",
            ffmpegHeaders
        )

        val args = HttpHeaderFormatter.buildFfmpegInputArgs(headers)
        assertEquals("-user_agent", args[0])
        assertEquals("Mozilla/5.0Injected: bad", args[1])
        assertEquals("-headers", args[2])
        assertEquals(ffmpegHeaders, args[3])
    }

    @Test
    fun `hls master playlist parser extracts resolution variants and detects Widevine DRM`() {
        val masterM3u8 = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
            low/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2800000,RESOLUTION=1280x720
            mid/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=5500000,RESOLUTION=1920x1080
            high/index.m3u8
        """.trimIndent()

        val parsed = HlsPlaylistParser.parseMasterPlaylistContent(
            "https://cdn.example.org/hls/master.m3u8",
            masterM3u8
        )
        assertTrue(parsed is HlsParseResult.MasterPlaylist)
        val variants = (parsed as HlsParseResult.MasterPlaylist).variants
        assertEquals(3, variants.size)
        assertEquals("1080p", variants[0].label)
        assertEquals("https://cdn.example.org/hls/high/index.m3u8", variants[0].streamUrl)
        assertEquals("720p", variants[1].label)
        assertEquals("360p", variants[2].label)

        val drmM3u8 = """
            #EXTM3U
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://key",KEYFORMAT="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed"
            #EXTINF:6.0,
            seg0.ts
        """.trimIndent()
        val drmResult = HlsPlaylistParser.parseMasterPlaylistContent(
            "https://cdn.example.org/drm/index.m3u8",
            drmM3u8
        )
        assertTrue(drmResult is HlsParseResult.DrmProtected)
    }

    @Test
    fun `html video extractor parses og video, video source tags, and json ld`() {
        val html = """
            <html>
            <head>
              <meta property="og:title" content="Belgesel Fragmanı" />
              <meta property="og:video" content="/media/trailer.mp4" />
              <script type="application/ld+json">
                {"@type":"VideoObject","name":"JSON-LD Video","contentUrl":"https://cdn.example.org/stream/master.m3u8"}
              </script>
            </head>
            <body>
              <video><source src="https://cdn.example.org/alt/video.webm" type="video/webm" /></video>
            </body>
            </html>
        """.trimIndent()

        val extracted = HtmlVideoExtractor.extractFromHtml("https://example.org/watch/1", html)
        assertEquals("Belgesel Fragmanı", extracted.title)
        assertEquals(3, extracted.mediaUrls.size)
        assertTrue(extracted.mediaUrls.contains("https://example.org/media/trailer.mp4"))
        assertTrue(extracted.mediaUrls.contains("https://cdn.example.org/stream/master.m3u8"))
        assertTrue(extracted.mediaUrls.contains("https://cdn.example.org/alt/video.webm"))
    }

    @Test
    fun `resolveUniqueFileName auto-numbers duplicates and blocks traversal characters`() {
        val existing = setOf("video.mp4", "video(1).mp4")
        assertEquals("video(2).mp4", SystemChecks.resolveUniqueFileName("video", "mp4", existing))
        assertEquals("belgesel hd.mp4", SystemChecks.resolveUniqueFileName("../../belgesel:hd?", "mp4", emptySet()))
        assertNull(BrowserViewModel.normalizeBrowserUrl("file:///etc/passwd"))
        assertNull(BrowserViewModel.normalizeBrowserUrl("javascript:alert(1)"))
    }

    @Test
    fun `hls media playlist stats and bitrate calculation accurately estimate MB and GB sizes`() {
        val mediaPlaylist = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:10
            #EXTINF:10.0,
            seg_001.ts
            #EXTINF:10.0,
            seg_002.ts
            #EXTINF:10.5,
            seg_003.ts
            #EXT-X-ENDLIST
        """.trimIndent()

        val stats = HlsPlaylistParser.parseMediaPlaylistStats(
            "https://cdn.example.org/vod/720p/index.m3u8",
            mediaPlaylist
        )
        assertEquals(31L, stats.totalDurationSeconds)
        assertEquals("https://cdn.example.org/vod/720p/seg_001.ts", stats.firstSegmentUrl)
        assertEquals(10.0, stats.firstSegmentDurationSeconds, 0.01)
        assertFalse(stats.isLiveStream)

        // 4 Mbps over 1 hour (3600s) -> 1,800,000,000 bytes (~1.68 GB)
        val estimatedMovieBytes = HlsPlaylistParser.estimateHlsBytes(
            bandwidthBps = 4_000_000L,
            durationSeconds = 3600L
        )
        assertEquals(1_800_000_000L, estimatedMovieBytes)
        assertEquals("~1.68 GB", SystemChecks.formatBytes(estimatedMovieBytes, approximate = true))
        assertEquals("1.68 GB", SystemChecks.formatBytes(estimatedMovieBytes, approximate = false))
    }

    @Test
    fun `progress parser extracts live total MB and GB bytes from yt-dlp lines`() {
        val mibLine = DownloadProgressParser.parseLine(
            "[download]  42.5% of ~35.20MiB at  4.12MiB/s ETA 00:05",
            ""
        )
        assertTrue(mibLine.totalBytes > 36_000_000L)
        assertEquals("35.2 MB", SystemChecks.formatBytes(mibLine.totalBytes))

        val gibLine = DownloadProgressParser.parseLine(
            "[download]  15.0% of  1.42GiB at  8.50MiB/s ETA 02:10",
            ""
        )
        assertEquals("1.42 GB", SystemChecks.formatBytes(gibLine.totalBytes))
        assertEquals("8.50 MB/sn", gibLine.speedText)
    }

    @Test
    fun `browser ad blocker blocks ad and popup networks while preserving video streams`() {
        assertTrue(BrowserAdBlocker.shouldBlockRequest("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", false))
        assertTrue(BrowserAdBlocker.shouldBlockRequest("https://cdn.popads.net/pop.js", false))
        assertTrue(BrowserAdBlocker.shouldBlockPopupRedirect("https://go.onclasrv.com/click?id=9", "https://example.org/watch"))

        // Video & HLS streams on legitimate CDNs must never be blocked
        assertFalse(BrowserAdBlocker.shouldBlockRequest("https://cdn.example.org/hls/master.m3u8?token=abc", false))
        assertFalse(BrowserAdBlocker.shouldBlockRequest("https://cdn.example.org/video/movie.mp4", false))
        assertFalse(BrowserAdBlocker.shouldBlockPopupRedirect("https://example.org/watch/2", "https://example.org/watch/1"))
    }

    @Test
    fun `settings repository encodes and decodes browser bookmarks cleanly`() {
        val original = listOf(
            BrowserBookmark(url = "https://example.org/video", title = "Örnek Video\tBaşlık", savedAt = 1700000000L),
            BrowserBookmark(url = "https://archive.org/details/movies", title = "Arşiv Filmleri", savedAt = 1700000500L)
        )
        val encoded = SettingsRepository.encodeBookmarks(original)
        val decoded = SettingsRepository.decodeBookmarks(encoded)

        assertEquals(2, decoded.size)
        assertEquals("https://example.org/video", decoded[0].url)
        assertEquals("Örnek Video Başlık", decoded[0].title)
        assertEquals(1700000000L, decoded[0].savedAt)
        assertEquals("https://archive.org/details/movies", decoded[1].url)
        assertEquals("Arşiv Filmleri", decoded[1].title)
    }

    @Test
    fun `boostGainMillibels maps 100 to 200 percent smoothly into 0 to 1500 millibels`() {
        assertEquals(0, SystemChecks.boostGainMillibels(80))
        assertEquals(0, SystemChecks.boostGainMillibels(100))
        assertEquals(375, SystemChecks.boostGainMillibels(125))
        assertEquals(750, SystemChecks.boostGainMillibels(150))
        assertEquals(1500, SystemChecks.boostGainMillibels(200))
        assertEquals(1500, SystemChecks.boostGainMillibels(250))
    }

    @Test
    fun `shouldResumePlayback ignores start and end thresholds while resuming mid-playback`() {
        assertFalse(SystemChecks.shouldResumePlayback(positionMs = 0L, durationMs = 120_000L))
        assertFalse(SystemChecks.shouldResumePlayback(positionMs = 2_500L, durationMs = 120_000L))
        assertTrue(SystemChecks.shouldResumePlayback(positionMs = 45_000L, durationMs = 120_000L))
        assertFalse(SystemChecks.shouldResumePlayback(positionMs = 117_000L, durationMs = 120_000L))
        assertTrue(SystemChecks.shouldResumePlayback(positionMs = 15_000L, durationMs = 0L))
    }

    @Test
    fun `VideoQualityPreference picks best matching resolution for each preset`() {
        val options = listOf(
            VideoQualityOption("f1", "1080p", 1080, 30, 120_000_000L, "bestvideo[height<=1080]+bestaudio/best"),
            VideoQualityOption("f2", "720p", 720, 30, 60_000_000L, "bestvideo[height<=720]+bestaudio/best"),
            VideoQualityOption("f3", "480p", 480, 30, 30_000_000L, "bestvideo[height<=480]+bestaudio/best"),
            VideoQualityOption("f4", "360p", 360, 30, 18_000_000L, "bestvideo[height<=360]+bestaudio/best")
        )
        assertEquals("f1", VideoQualityPreference.BEST.pickBestMatching(options)?.id)
        assertEquals("f1", VideoQualityPreference.P1080.pickBestMatching(options)?.id)
        assertEquals("f2", VideoQualityPreference.P720.pickBestMatching(options)?.id)
        assertEquals("f3", VideoQualityPreference.P480.pickBestMatching(options)?.id)
        assertNull(VideoQualityPreference.BEST.pickBestMatching(emptyList()))
    }

    @Test
    fun `dateGroupFor classifies today, yesterday, this week, and older timestamps accurately`() {
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.MARCH, 20, 15, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val now = cal.timeInMillis
        val oneHourAgo = now - 3_600_000L
        val yesterday = now - 24L * 3_600_000L
        val fourDaysAgo = now - 4L * 24L * 3_600_000L
        val twoWeeksAgo = now - 14L * 24L * 3_600_000L

        assertEquals(SystemChecks.HistoryDateGroup.TODAY, SystemChecks.dateGroupFor(oneHourAgo, now))
        assertEquals(SystemChecks.HistoryDateGroup.YESTERDAY, SystemChecks.dateGroupFor(yesterday, now))
        assertEquals(SystemChecks.HistoryDateGroup.THIS_WEEK, SystemChecks.dateGroupFor(fourDaysAgo, now))
        assertEquals(SystemChecks.HistoryDateGroup.OLDER, SystemChecks.dateGroupFor(twoWeeksAgo, now))
    }

    @Test
    fun `hls master parser extracts dubbing audio tracks, subtitles, and folds child manifest urls`() {
        val masterWithAudioAndSubs = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Türkçe",LANGUAGE="tr",DEFAULT=YES,URI="audio/tr.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",LANGUAGE="en",DEFAULT=NO,URI="audio/en.m3u8"
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs",NAME="Türkçe",LANGUAGE="tr",URI="subs/tr.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080,AUDIO="aud"
            video/1080.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2100000,RESOLUTION=1280x720,AUDIO="aud"
            video/720.m3u8
        """.trimIndent()

        val result = HlsPlaylistParser.parseMasterPlaylistContent(
            "https://cdn.example.org/movie/master.m3u8",
            masterWithAudioAndSubs
        )
        assertTrue(result is HlsParseResult.MasterPlaylist)
        val master = result as HlsParseResult.MasterPlaylist
        assertEquals(2, master.variants.size)
        assertEquals(2, master.audioTracks.size)
        assertEquals("Türkçe (Dublaj)", master.audioTracks[0].label)
        assertEquals("İngilizce (Orijinal)", master.audioTracks[1].label)
        assertEquals(1, master.subtitleTracks.size)
        assertEquals("Türkçe Altyazı • HLS", master.subtitleTracks[0].label)
        // All child manifests (video + audio + subtitle) must be folded so they never appear as duplicate videos
        assertTrue(master.childManifestUrls.contains("https://cdn.example.org/movie/audio/tr.m3u8"))
        assertTrue(master.childManifestUrls.contains("https://cdn.example.org/movie/audio/en.m3u8"))
        assertTrue(master.childManifestUrls.contains("https://cdn.example.org/movie/subs/tr.m3u8"))
        assertTrue(master.childManifestUrls.contains("https://cdn.example.org/movie/video/1080.m3u8"))
    }

    @Test
    fun `dash mpd parser extracts video quality variants, duration, and audio languages`() {
        val mpd = """
            <?xml version="1.0" encoding="UTF-8"?>
            <MPD mediaPresentationDuration="PT1H30M0S" xmlns="urn:mpeg:dash:schema:mpd:2011">
              <Period>
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <Representation id="1" bandwidth="5000000" width="1920" height="1080" />
                  <Representation id="2" bandwidth="2500000" width="1280" height="720" />
                  <Representation id="3" bandwidth="1000000" width="854" height="480" />
                </AdaptationSet>
                <AdaptationSet contentType="audio" mimeType="audio/mp4" lang="tr" />
                <AdaptationSet contentType="audio" mimeType="audio/mp4" lang="en" />
              </Period>
            </MPD>
        """.trimIndent()

        val result = HlsPlaylistParser.parseDashManifestContent(
            "https://cdn.example.org/dash/movie.mpd",
            mpd
        )
        assertTrue(result is HlsParseResult.MasterPlaylist)
        val dash = result as HlsParseResult.MasterPlaylist
        assertEquals(5400L, dash.durationSeconds)
        assertEquals(3, dash.variants.size)
        assertEquals("1080p", dash.variants[0].label)
        assertEquals("720p", dash.variants[1].label)
        assertEquals("480p", dash.variants[2].label)
        assertEquals(2, dash.audioTracks.size)
        assertEquals("Türkçe (Dublaj)", dash.audioTracks[0].label)
        assertEquals("İngilizce (Orijinal)", dash.audioTracks[1].label)
    }

    @Test
    fun `sniffer filter detects vtt and srt subtitles and infers dubbing or subtitle version tags`() {
        val trSub = MediaSnifferFilter.detectSubtitleCandidate(
            rawUrl = "https://cdn.example.org/subs/movie_turkce.vtt?t=123",
            contentType = "text/vtt"
        )
        assertTrue(trSub != null)
        assertEquals("tr", trSub?.language)
        assertEquals("vtt", trSub?.format)
        assertTrue(trSub!!.label.contains("Türkçe Altyazı"))

        val srtSub = MediaSnifferFilter.detectSubtitleCandidate(
            rawUrl = "https://cdn.example.org/subs/en_main.srt"
        )
        assertEquals("en", srtSub?.language)
        assertEquals("srt", srtSub?.format)

        assertEquals(
            MediaContentTag.TR_DUBLAJ,
            MediaSnifferFilter.inferContentTag("https://cdn.example.org/film-tr-dublaj/master.m3u8")
        )
        assertEquals(
            MediaContentTag.TR_ALTYAZI,
            MediaSnifferFilter.inferContentTag("https://cdn.example.org/film/master.m3u8", contextText = "Türkçe Altyazılı")
        )
        assertEquals(
            MediaContentTag.DUAL_AUDIO,
            MediaSnifferFilter.inferContentTag(
                url = "https://cdn.example.org/film/master.m3u8",
                contextText = "Dublaj ve Altyazılı"
            )
        )
    }
}
