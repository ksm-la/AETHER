package io.github.aethermusic.innertube

import io.github.aethermusic.innertube.parser.BrowseParser
import io.github.aethermusic.innertube.parser.VideoBrowseParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryAndShortsParsersTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `BrowseParser parses FEmusic_history musicShelfRenderer and continuation`() {
        val raw = """
            {
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "selected": true,
                      "content": {
                        "sectionListRenderer": {
                          "contents": [{
                            "musicShelfRenderer": {
                              "title": { "runs": [{ "text": "Today" }] },
                              "contents": [{
                                "musicResponsiveListItemRenderer": {
                                  "playlistItemData": { "videoId": "hist_song_1" },
                                  "flexColumns": [
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Softly" }] } } },
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Karan Aujla" }, { "text": " • " }, { "text": "Making Memories" }, { "text": " • " }, { "text": "2:35" }] } } }
                                  ],
                                  "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [{ "url": "https://lh3.googleusercontent.com/art1.jpg", "width": 544, "height": 544 }] } } }
                                }
                              }],
                              "continuations": [{ "nextContinuationData": { "continuation": "TOKEN_MUSIC_2" } }]
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
        """.trimIndent()

        val (items, nextToken) = BrowseParser.parseMusicHistoryWithContinuation(json.parseToJsonElement(raw).jsonObject)
        assertEquals(1, items.size)
        assertEquals("hist_song_1", items[0].id)
        assertEquals("Softly", items[0].title)
        assertEquals("Karan Aujla", items[0].artist)
        assertEquals("TOKEN_MUSIC_2", nextToken)
    }

    @Test
    fun `VideoBrowseParser parses FEhistory videos, reelShelfRenderer shorts, and continuation`() {
        val raw = """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "selected": true,
                      "content": {
                        "sectionListRenderer": {
                          "contents": [
                            {
                              "itemSectionRenderer": {
                                "header": { "itemSectionHeaderRenderer": { "title": { "simpleText": "Today" } } },
                                "contents": [
                                  {
                                    "videoRenderer": {
                                      "videoId": "vid_long_1",
                                      "title": { "runs": [{ "text": "Kotlin Multiplatform Deep Dive" }] },
                                      "ownerText": { "runs": [{ "text": "DevChannel", "navigationEndpoint": { "browseEndpoint": { "browseId": "UC1234567890" } } }] },
                                      "lengthText": { "simpleText": "14:22" },
                                      "thumbnail": { "thumbnails": [{ "url": "https://i.ytimg.com/vi/vid_long_1/hqdefault.jpg", "width": 480, "height": 360 }] }
                                    }
                                  },
                                  {
                                    "reelShelfRenderer": {
                                      "title": { "simpleText": "Shorts" },
                                      "items": [
                                        {
                                          "shortsLockupViewModel": {
                                            "entityId": "shorts-shelf-item-SHRT12345",
                                            "onTap": { "innertubeCommand": { "reelWatchEndpoint": { "videoId": "SHRT12345" } } },
                                            "overlayMetadata": {
                                              "primaryText": { "content": "Quick Cooking Hack" },
                                              "secondRow": { "metadataParts": [{ "text": { "content": "120K views · 1d ago" } }] }
                                            },
                                            "thumbnailViewModel": { "thumbnailViewModel": { "image": { "sources": [{ "url": "https://i.ytimg.com/vi/SHRT12345/oar2.jpg", "width": 405, "height": 720 }] } } }
                                          }
                                        }
                                      ]
                                    }
                                  }
                                ]
                              }
                            },
                            {
                              "continuationItemRenderer": {
                                "continuationEndpoint": {
                                  "continuationCommand": { "token": "TOKEN_HIST_2" }
                                }
                              }
                            }
                          ]
                        }
                      }
                    }
                  }]
                }
              }
            }
        """.trimIndent()

        val (items, nextToken) = VideoBrowseParser.parseVideoHistoryWithContinuation(json.parseToJsonElement(raw).jsonObject)
        assertEquals(2, items.size)
        val longVid = items.first { it.id == "vid_long_1" }
        val shortItem = items.first { it.id == "SHRT12345" }
        assertFalse(longVid.isShort)
        assertTrue(shortItem.isShort)
        assertEquals("Quick Cooking Hack", shortItem.title)
        assertEquals("120K views", shortItem.viewCountText)
        assertEquals("1d ago", shortItem.publishedTimeText)
        assertEquals("TOKEN_HIST_2", nextToken)
    }

    @Test
    fun `VideoBrowseParser parseShortsSearch parses live gridShelfViewModel shortsLockupViewModel`() {
        val raw = """
            {
              "contents": {
                "twoColumnSearchResultsRenderer": {
                  "primaryContents": {
                    "sectionListRenderer": {
                      "contents": [{
                        "itemSectionRenderer": {
                          "contents": [{
                            "gridShelfViewModel": {
                              "contents": [{
                                "shortsLockupViewModel": {
                                  "entityId": "shorts-shelf-item-qXd7M7WzcDI",
                                  "onTap": { "innertubeCommand": { "reelWatchEndpoint": { "videoId": "qXd7M7WzcDI" } } },
                                  "overlayMetadata": {
                                    "primaryText": { "content": "New Punjabi Song Vibe #shorts" },
                                    "secondRow": { "metadataParts": [{ "text": { "content": "283K views · 3mo ago" } }] }
                                  },
                                  "thumbnailViewModel": { "thumbnailViewModel": { "image": { "sources": [{ "url": "https://i.ytimg.com/vi/qXd7M7WzcDI/oar2.jpg", "width": 405, "height": 720 }] } } }
                                }
                              }]
                            }
                          }]
                        }
                      }]
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val shorts = VideoBrowseParser.parseShortsSearch(json.parseToJsonElement(raw).jsonObject)
        assertEquals(1, shorts.size)
        assertEquals("qXd7M7WzcDI", shorts[0].id)
        assertTrue(shorts[0].isShort)
        assertNotNull(shorts[0].artworkUrl)
        assertEquals("283K views", shorts[0].viewCountText)
    }

    @Test
    fun `VideoBrowseParser parseShortsSearchWithContinuation rejects regular videos and parses continuation`() {
        val raw = """
            {
              "onResponseReceivedCommands": [{
                "appendContinuationItemsAction": {
                  "continuationItems": [
                    {
                      "itemSectionRenderer": {
                        "contents": [
                          {
                            "videoRenderer": {
                              "videoId": "regularLong1",
                              "title": { "runs": [{ "text": "Full 20 Minute Podcast Episode" }] },
                              "ownerText": { "runs": [{ "text": "LongChannel" }] },
                              "lengthText": { "simpleText": "20:15" },
                              "thumbnail": { "thumbnails": [{ "url": "https://i.ytimg.com/vi/regularLong1/hqdefault.jpg", "width": 480, "height": 360 }] }
                            }
                          },
                          {
                            "reelItemRenderer": {
                              "videoId": "strictShort99",
                              "headline": { "simpleText": "Studio Beat Flip #shorts" },
                              "viewCountText": { "simpleText": "45K views" },
                              "thumbnail": { "thumbnails": [{ "url": "https://i.ytimg.com/vi/strictShort99/oar2.jpg", "width": 405, "height": 720 }] }
                            }
                          }
                        ]
                      }
                    },
                    {
                      "continuationItemRenderer": {
                        "continuationEndpoint": {
                          "continuationCommand": { "token": "SHORTS_PAGE_3" }
                        }
                      }
                    }
                  ]
                }
              }]
            }
        """.trimIndent()

        val (shorts, nextToken) = VideoBrowseParser.parseShortsSearchWithContinuation(json.parseToJsonElement(raw).jsonObject)
        assertEquals(1, shorts.size)
        assertEquals("strictShort99", shorts[0].id)
        assertTrue(shorts[0].isShort)
        assertFalse(shorts.any { it.id == "regularLong1" })
        assertEquals("SHORTS_PAGE_3", nextToken)
    }
}
