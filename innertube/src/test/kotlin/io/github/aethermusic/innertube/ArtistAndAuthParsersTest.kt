package io.github.aethermusic.innertube

import io.github.aethermusic.innertube.client.AuthHelper
import io.github.aethermusic.innertube.parser.ArtistParser
import io.github.aethermusic.innertube.parser.ChannelParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistAndAuthParsersTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun generatesValidSapiSidHashAndChecksRequiredCookies() {
        val cookie = "SAPISID=s1; SID=abc; __Secure-1PAPISID=p1; __Secure-3PAPISID=secret123; HSID=xyz"
        assertTrue(AuthHelper.hasRequiredAuthCookies(cookie))
        assertTrue(AuthHelper.hasCompleteSessionCookies(cookie))
        assertFalse(AuthHelper.hasCompleteSessionCookies("SAPISID=s1; HSID=xyz"))
        assertFalse(AuthHelper.hasRequiredAuthCookies("SID=abc; HSID=xyz"))

        val header = AuthHelper.computeSapiSidHash(
            cookieHeader = cookie,
            origin = "https://music.example",
            timestampSec = 1_700_000_000L,
        )
        assertNotNull(header)
        assertTrue(header!!.contains("SAPISIDHASH 1700000000_"))
        assertTrue(header.contains("SAPISID1PHASH 1700000000_"))
        assertTrue(header.contains("SAPISID3PHASH 1700000000_"))
    }

    @Test
    fun parsesArtistPageWithAllSongsEndpointAndReleases() {
        val payload = """
            {
              "header": {
                "musicImmersiveHeaderRenderer": {
                  "title": { "runs": [ { "text": "Aurora Synth" } ] },
                  "description": { "runs": [ { "text": "Electronic artist." } ] },
                  "subscriptionButton": {
                    "subscribeButtonRenderer": {
                      "subscribed": true,
                      "longSubscriberCountText": { "runs": [ { "text": "1.2M subscribers" } ] }
                    }
                  },
                  "thumbnail": {
                    "musicThumbnailRenderer": {
                      "thumbnail": { "thumbnails": [ { "url": "https://img/artist.jpg", "width": 544, "height": 544 } ] }
                    }
                  }
                }
              },
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicShelfRenderer": {
                                  "title": { "runs": [ { "text": "Top songs" } ] },
                                  "bottomEndpoint": {
                                    "browseEndpoint": {
                                      "browseId": "VLOLAK5uy_all_songs",
                                      "params": "ggMCCAI%3D"
                                    }
                                  },
                                  "contents": [
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "song_01" },
                                        "flexColumns": [
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Midnight Drift" } ] } } },
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Aurora Synth", "navigationEndpoint": { "browseEndpoint": { "browseId": "UC_ARTIST_1" } } }, { "text": " • " }, { "text": "Nightline" }, { "text": " • " }, { "text": "3:42" } ] } } }
                                        ],
                                        "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [ { "url": "https://img/s1.jpg", "width": 120, "height": 120 } ] } } }
                                      }
                                    }
                                  ]
                                }
                              },
                              {
                                "musicCarouselShelfRenderer": {
                                  "header": { "musicCarouselShelfBasicHeaderRenderer": { "title": { "runs": [ { "text": "Albums" } ] } } },
                                  "contents": [
                                    {
                                      "musicTwoRowItemRenderer": {
                                        "title": { "runs": [ { "text": "Nightline LP" } ] },
                                        "subtitle": { "runs": [ { "text": "Album • 2025" } ] },
                                        "navigationEndpoint": { "browseEndpoint": { "browseId": "MPREb_123" } },
                                        "thumbnailRenderer": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [ { "url": "https://img/alb.jpg", "width": 300, "height": 300 } ] } } }
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val page = ArtistParser.parseArtist("UC_ARTIST_1", json.parseToJsonElement(payload).jsonObject)
        assertEquals("Aurora Synth", page.name)
        assertTrue(page.isSubscribed)
        assertEquals("1.2M subscribers", page.subscriberCountText)
        assertEquals("VLOLAK5uy_all_songs", page.allSongsBrowseId)
        assertEquals("ggMCCAI%3D", page.allSongsParams)
        assertEquals(1, page.topSongs.size)
        assertEquals("song_01", page.topSongs.first().id)
        assertEquals(1, page.albums.size)
        assertEquals("Nightline LP", page.albums.first().title)
    }

    @Test
    fun parsesArtistAllSongsContinuation() {
        val payload = """
            {
              "continuationContents": {
                "musicPlaylistShelfContinuation": {
                  "contents": [
                    {
                      "musicResponsiveListItemRenderer": {
                        "playlistItemData": { "videoId": "song_02" },
                        "flexColumns": [
                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Glass Waves" } ] } } },
                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Aurora Synth" }, { "text": " • " }, { "text": "4:05" } ] } } }
                        ]
                      }
                    },
                    {
                      "continuationItemRenderer": {
                        "continuationEndpoint": {
                          "continuationCommand": { "token": "next_page_token" }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val res = ArtistParser.parseArtistSongsPage(json.parseToJsonElement(payload).jsonObject, "UC_ARTIST_1", "Aurora Synth")
        assertEquals(1, res.tracks.size)
        assertEquals("song_02", res.tracks.first().id)
        assertEquals("next_page_token", res.continuation)
    }

    @Test
    fun parsesChannelTabsVideoCountSubscribedAndSubscribedChannelsList() {
        val channelJson = """
            {
              "header": {
                "c4TabbedHeaderRenderer": {
                  "title": "Synth Lab",
                  "subscriberCountText": { "simpleText": "450K subscribers" },
                  "videosCountText": { "runs": [ { "text": "182 videos" } ] },
                  "subscribeButton": { "subscribeButtonRenderer": { "subscribed": true } }
                }
              },
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    { "tabRenderer": { "title": "Home", "selected": false, "endpoint": { "browseEndpoint": { "browseId": "UC_CH", "params": "p_home" } } } },
                    {
                      "tabRenderer": {
                        "title": "Videos",
                        "selected": true,
                        "endpoint": { "browseEndpoint": { "browseId": "UC_CH", "params": "p_videos" } },
                        "content": {
                          "richGridRenderer": {
                            "contents": [
                              {
                                "richItemRenderer": {
                                  "content": {
                                    "videoRenderer": {
                                      "videoId": "vid_1",
                                      "title": { "simpleText": "Analog Patch" },
                                      "lengthText": { "simpleText": "8:15" }
                                    }
                                  }
                                }
                              },
                              {
                                "continuationItemRenderer": {
                                  "continuationEndpoint": { "continuationCommand": { "token": "ch_next_tok" } }
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val page = ChannelParser.parseChannel("UC_CH", json.parseToJsonElement(channelJson).jsonObject)
        assertEquals("Synth Lab", page.name)
        assertEquals("182 videos", page.videoCountText)
        assertTrue(page.isSubscribed)
        assertEquals(2, page.tabs.size)
        assertEquals("ch_next_tok", page.continuation)
        assertEquals(1, page.videos.size)

        val subsJson = """
            {
              "contents": {
                "sectionListRenderer": {
                  "contents": [
                    {
                      "channelRenderer": {
                        "channelId": "UC_SUB_1",
                        "title": { "simpleText": "Creator One" },
                        "subscriberCountText": { "simpleText": "90K subscribers" }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val subs = ChannelParser.parseSubscribedChannels(json.parseToJsonElement(subsJson).jsonObject)
        assertEquals(1, subs.size)
        assertEquals("UC_SUB_1", subs.first().id)
        assertEquals("Creator One", subs.first().title)
    }

    @Test
    fun parsesGuideSubscriptionsSectionOnly() {
        val guideJson = """
            {
              "items": [
                {
                  "guideSectionRenderer": {
                    "items": [
                      {
                        "guideEntryRenderer": {
                          "formattedTitle": { "simpleText": "Home" },
                          "navigationEndpoint": { "browseEndpoint": { "browseId": "FEwhat_to_watch" } }
                        }
                      }
                    ]
                  }
                },
                {
                  "guideSubscriptionsSectionRenderer": {
                    "items": [
                      {
                        "guideEntryRenderer": {
                          "formattedTitle": { "simpleText": "Synth Creator" },
                          "thumbnail": { "thumbnails": [ { "url": "//yt3.ggpht.com/avatar.jpg", "width": 88, "height": 88 } ] },
                          "navigationEndpoint": { "browseEndpoint": { "browseId": "UC_SUB_GUIDE_1" } }
                        }
                      },
                      {
                        "guideEntryRenderer": {
                          "formattedTitle": { "simpleText": "Show more" },
                          "navigationEndpoint": { "browseEndpoint": { "browseId": "FEchannels" } }
                        }
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val subs = ChannelParser.parseSubscribedChannels(json.parseToJsonElement(guideJson).jsonObject)
        assertEquals(1, subs.size)
        assertEquals("UC_SUB_GUIDE_1", subs.first().id)
        assertEquals("Synth Creator", subs.first().title)
        assertEquals("https://yt3.ggpht.com/avatar.jpg", subs.first().channelAvatarUrl)
    }
}
