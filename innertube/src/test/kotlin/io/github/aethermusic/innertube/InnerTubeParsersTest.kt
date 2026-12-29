package io.github.aethermusic.innertube

import io.github.aethermusic.innertube.model.AudioQuality
import io.github.aethermusic.innertube.model.MediaItemType
import io.github.aethermusic.innertube.model.SearchFilter
import io.github.aethermusic.innertube.parser.BrowseParser
import io.github.aethermusic.innertube.parser.NextParser
import io.github.aethermusic.innertube.parser.PlayerParser
import io.github.aethermusic.innertube.parser.SearchParser
import io.github.aethermusic.innertube.parser.StreamExtractionException
import io.github.aethermusic.innertube.parser.ThumbnailHelper
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InnerTubeParsersTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `browse parser extracts trending and quick picks shelves`() {
        val payload = json.parseToJsonElement(
            """
            {
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [{
                            "musicCarouselShelfRenderer": {
                              "header": {
                                "musicCarouselShelfBasicHeaderRenderer": {
                                  "title": { "runs": [{ "text": "Quick Picks" }] }
                                }
                              },
                              "contents": [{
                                "musicResponsiveListItemRenderer": {
                                  "playlistItemData": { "videoId": "trk_001" },
                                  "flexColumns": [
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Glass Horizon" }] } } },
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Solace" }, { "text": " • " }, { "text": "Nocturne EP" }, { "text": " • " }, { "text": "3:42" }] } } }
                                  ],
                                  "thumbnail": {
                                    "musicThumbnailRenderer": {
                                      "thumbnail": {
                                        "thumbnails": [
                                          { "url": "https://cdn.example.com/art=w120-h120-l90-rj", "width": 120, "height": 120 },
                                          { "url": "https://cdn.example.com/art=w60-h60-l90-rj", "width": 60, "height": 60 }
                                        ]
                                      }
                                    }
                                  }
                                }
                              }]
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
            """.trimIndent(),
        ).jsonObject

        val shelves = BrowseParser.parseHomeShelves(payload)
        assertEquals(1, shelves.size)
        assertEquals("Quick Picks", shelves[0].title)
        val track = shelves[0].items.first()
        assertEquals("trk_001", track.id)
        assertEquals("Glass Horizon", track.title)
        assertEquals("Solace", track.artist)
        assertEquals("Nocturne EP", track.album)
        assertEquals(222_000L, track.durationMs)
        assertEquals("https://cdn.example.com/art=w544-h544-l90-rj", track.artworkUrl)
        assertTrue(track.isPlayable)
    }

    @Test
    fun `search parser extracts songs albums artists and playlists`() {
        val songPayload = json.parseToJsonElement(
            """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [{
                            "musicShelfRenderer": {
                              "contents": [{
                                "musicResponsiveListItemRenderer": {
                                  "playlistItemData": { "videoId": "song_abc" },
                                  "flexColumns": [
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Midnight Drift" }] } } },
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Aurora" }, { "text": " • " }, { "text": "Luminous" }, { "text": " • " }, { "text": "4:05" }] } } }
                                  ]
                                }
                              }],
                              "continuations": [{
                                "nextContinuationData": { "continuation": "cont_token_42" }
                              }]
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
            """.trimIndent(),
        ).jsonObject

        val result = SearchParser.parseSearch("midnight", SearchFilter.SONGS, songPayload)
        assertEquals("midnight", result.query)
        assertEquals(SearchFilter.SONGS, result.filter)
        assertEquals("cont_token_42", result.continuation)
        assertEquals(1, result.items.size)
        assertEquals(MediaItemType.SONG, result.items[0].type)
        assertEquals("song_abc", result.items[0].id)
        assertEquals(245_000L, result.items[0].durationMs)

        val albumPayload = json.parseToJsonElement(
            """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [{
                            "musicShelfRenderer": {
                              "contents": [{
                                "musicResponsiveListItemRenderer": {
                                  "navigationEndpoint": { "browseEndpoint": { "browseId": "MPREb_123" } },
                                  "flexColumns": [
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Echoes" }] } } },
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Album" }, { "text": " • " }, { "text": "Aurora" }, { "text": " • " }, { "text": "2026" }] } } }
                                  ]
                                }
                              }]
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
            """.trimIndent(),
        ).jsonObject

        val albumResult = SearchParser.parseSearch("echoes", SearchFilter.ALBUMS, albumPayload)
        assertEquals(1, albumResult.items.size)
        assertEquals(MediaItemType.ALBUM, albumResult.items[0].type)
        assertEquals("MPREb_123", albumResult.items[0].browseId)
        assertEquals("Aurora", albumResult.items[0].artist)
    }

    @Test
    fun `next parser extracts queue and lyrics browse id`() {
        val nextPayload = json.parseToJsonElement(
            """
            {
              "contents": {
                "singleColumnMusicWatchNextResultsRenderer": {
                  "tabbedRenderer": {
                    "watchNextTabbedResultsRenderer": {
                      "tabs": [
                        {
                          "tabRenderer": {
                            "title": "Up next",
                            "content": {
                              "musicQueueRenderer": {
                                "content": {
                                  "playlistPanelRenderer": {
                                    "contents": [{
                                      "playlistPanelVideoRenderer": {
                                        "videoId": "q_track_1",
                                        "title": { "runs": [{ "text": "Neon Rain" }] },
                                        "longBylineText": { "runs": [{ "text": "Kaito" }, { "text": " • " }, { "text": "Skyline" }] },
                                        "lengthText": { "simpleText": "2:58" }
                                      }
                                    }]
                                  }
                                }
                              }
                            }
                          }
                        },
                        {
                          "tabRenderer": {
                            "title": "Lyrics",
                            "endpoint": { "browseEndpoint": { "browseId": "MPLYt_999" } }
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
            """.trimIndent(),
        ).jsonObject

        val next = NextParser.parseNext(nextPayload)
        assertEquals("MPLYt_999", next.lyricsBrowseId)
        assertEquals(1, next.tracks.size)
        assertEquals("q_track_1", next.tracks[0].id)
        assertEquals("Kaito", next.tracks[0].artist)
        assertEquals(178_000L, next.tracks[0].durationMs)
    }

    @Test
    fun `lyrics browse parser supports timed and plain payloads`() {
        val timedPayload = json.parseToJsonElement(
            """
            {
              "contents": {
                "elementRenderer": {
                  "newElement": {
                    "type": {
                      "componentType": {
                        "model": {
                          "timedLyricsModel": {
                            "lyricsData": {
                              "sourceMessage": "Catalog Sync",
                              "timedLyricsData": [
                                { "lyricLine": "First light fades", "cueRange": { "startTimeMilliseconds": "1200", "endTimeMilliseconds": "4200" } },
                                { "lyricLine": "Through frosted glass", "cueRange": { "startTimeMilliseconds": "4300", "endTimeMilliseconds": "7900" } }
                              ]
                            }
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
            """.trimIndent(),
        ).jsonObject

        val parsed = NextParser.parseLyricsBrowse("MPLYt_999", timedPayload)
        assertEquals("Catalog Sync", parsed.source)
        assertEquals(2, parsed.timedLines.size)
        assertEquals(1200L, parsed.timedLines[0].startTimeMs)
        assertEquals("Through frosted glass", parsed.timedLines[1].text)
    }

    @Test
    fun `player parser extracts stream urls and respects quality selection`() {
        val playerPayload = json.parseToJsonElement(
            """
            {
              "playabilityStatus": { "status": "OK" },
              "videoDetails": {
                "videoId": "vid_777",
                "title": "Still Waters",
                "author": "Vesper",
                "lengthSeconds": "210",
                "thumbnail": {
                  "thumbnails": [{ "url": "https://cdn.example.com/v=w200-h200", "width": 200, "height": 200 }]
                }
              },
              "streamingData": {
                "expiresInSeconds": "18000",
                "adaptiveFormats": [
                  {
                    "itag": 139,
                    "url": "https://stream.example.com/low.m4a",
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.5\"",
                    "averageBitrate": 48000,
                    "contentLength": "1200000"
                  },
                  {
                    "itag": 140,
                    "url": "https://stream.example.com/med.m4a",
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "averageBitrate": 129000,
                    "loudnessDb": -1.5,
                    "audioSampleRate": "44100"
                  },
                  {
                    "itag": 251,
                    "url": "https://stream.example.com/high.webm",
                    "mimeType": "audio/webm; codecs=\"opus\"",
                    "averageBitrate": 160000
                  }
                ]
              }
            }
            """.trimIndent(),
        ).jsonObject

        val high = PlayerParser.parsePlayer(playerPayload, AudioQuality.HIGH)
        assertEquals("vid_777", high.trackId)
        assertEquals("Still Waters", high.title)
        assertEquals(210_000L, high.durationMs)
        assertEquals(18_000L, high.expiresInSeconds)
        assertEquals("https://stream.example.com/high.webm", high.selectedFormat.url)
        assertEquals(3, high.availableFormats.size)

        val low = PlayerParser.parsePlayer(playerPayload, AudioQuality.LOW)
        assertEquals("https://stream.example.com/low.m4a", low.selectedFormat.url)

        val med = PlayerParser.parsePlayer(playerPayload, AudioQuality.MEDIUM)
        assertEquals("https://stream.example.com/med.m4a", med.selectedFormat.url)
        assertEquals("audio/mp4", med.selectedFormat.mimeType)
    }

    @Test(expected = StreamExtractionException::class)
    fun `player parser throws on unplayable track`() {
        val errorPayload = json.parseToJsonElement(
            """{ "playabilityStatus": { "status": "UNPLAYABLE", "reason": "Unavailable" } }""",
        ).jsonObject
        PlayerParser.parsePlayer(errorPayload)
    }

    @Test
    fun `thumbnail helper upgrades cdn size`() {
        assertEquals(
            "https://cdn.example.com/pic=w544-h544-l90-rj",
            ThumbnailHelper.upgradeResolution("https://cdn.example.com/pic=w120-h120-l90-rj"),
        )
    }

    @Test
    fun `player parser skips drm formats and supports hls fallback`() {
        val hlsPayload = json.parseToJsonElement(
            """
            {
              "playabilityStatus": { "status": "OK" },
              "videoDetails": { "videoId": "hls_01", "title": "Live Stream", "author": "Radio", "lengthSeconds": "0" },
              "streamingData": {
                "expiresInSeconds": "14400",
                "hlsManifestUrl": "https://manifest.example.com/live.m3u8",
                "adaptiveFormats": [
                  {
                    "itag": 140,
                    "url": "https://stream.example.com/drm.m4a",
                    "mimeType": "audio/mp4",
                    "bitrate": 128000,
                    "drmFamilies": ["WIDEVINE"]
                  }
                ]
              }
            }
            """.trimIndent(),
        ).jsonObject

        val result = PlayerParser.parsePlayer(hlsPayload, requestHeaders = mapOf("User-Agent" to "TestAgent/1.0"))
        assertTrue(result.isHls)
        assertEquals("https://manifest.example.com/live.m3u8", result.selectedFormat.url)
        assertEquals("application/x-mpegURL", result.selectedFormat.mimeType)
        assertEquals("TestAgent/1.0", result.requestHeaders["User-Agent"])
    }

    @Test
    fun `client sends visionos first and rotates to ios producer when excluded`() = runTest {
        val seenClientIds = mutableListOf<String?>()
        val engine = MockEngine { request ->
            assertTrue(request.url.encodedPath.endsWith("/player"))
            seenClientIds += request.headers["X-YouTube-Client-Name"]
            assertEquals("2", request.headers["X-Goog-Api-Format-Version"])
            assertNotNull(request.headers["X-YouTube-Client-Version"])
            respond(
                content = """
                    {
                      "playabilityStatus": { "status": "OK" },
                      "videoDetails": { "videoId": "mock123", "title": "Mock Track", "author": "Tester", "lengthSeconds": "180" },
                      "streamingData": {
                        "expiresInSeconds": "14400",
                        "adaptiveFormats": [
                          { "itag": 140, "url": "https://stream.example.com/mock.m4a", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 128000 }
                        ]
                      }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        InnerTubeClient(engine = engine).use { client ->
            val first = client.player("mock123")
            assertEquals("VISIONOS", first.clientName)
            assertEquals("https://stream.example.com/mock.m4a", first.selectedFormat.url)
            assertTrue(first.requestHeaders["User-Agent"].orEmpty().contains("Safari"))

            val rotated = client.player("mock123", excludeClientNames = setOf("VISIONOS"))
            assertEquals("IOS_PRODUCER", rotated.clientName)
            assertTrue(rotated.requestHeaders["User-Agent"].orEmpty().contains("producer"))
        }
        assertEquals(listOf("101", "92"), seenClientIds)
    }
}
