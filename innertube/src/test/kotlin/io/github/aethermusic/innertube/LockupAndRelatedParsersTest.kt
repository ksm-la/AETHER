package io.github.aethermusic.innertube

import io.github.aethermusic.innertube.parser.ChannelParser
import io.github.aethermusic.innertube.parser.CommentsParser
import io.github.aethermusic.innertube.parser.ThumbnailHelper
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockupAndRelatedParsersTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parsesLockupViewModelRelatedVideosFromWatchNext() {
        val payload = """
            {
              "contents": {
                "twoColumnWatchNextResults": {
                  "secondaryResults": {
                    "secondaryResults": {
                      "results": [
                        {
                          "lockupViewModel": {
                            "contentId": "dQw4w9WgXcQ",
                            "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                            "contentImage": { "thumbnailViewModel": { "image": { "sources": [ { "url": "https://img/self.jpg", "width": 336, "height": 188 } ] } } },
                            "metadata": { "lockupMetadataViewModel": { "title": { "content": "Self Duplicate" } } }
                          }
                        },
                        {
                          "lockupViewModel": {
                            "contentId": "C6Vwl8bD33s",
                            "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                            "contentImage": {
                              "thumbnailViewModel": {
                                "image": {
                                  "sources": [
                                    { "url": "//i.ytimg.com/vi/C6Vwl8bD33s/mqdefault.jpg", "width": 168, "height": 94 },
                                    { "url": "https://i.ytimg.com/vi/C6Vwl8bD33s/hqdefault.jpg", "width": 336, "height": 188 }
                                  ]
                                },
                                "overlays": [
                                  {
                                    "thumbnailBottomOverlayViewModel": {
                                      "badges": [
                                        { "thumbnailBadgeViewModel": { "text": "1:01:35" } }
                                      ]
                                    }
                                  }
                                ]
                              }
                            },
                            "metadata": {
                              "lockupMetadataViewModel": {
                                "title": { "content": "Together Forever (1 Hour)" },
                                "metadata": {
                                  "contentMetadataViewModel": {
                                    "metadataRows": [
                                      { "metadataParts": [ { "text": { "content": "Jacob Neill" } } ] },
                                      {
                                        "metadataParts": [
                                          { "text": { "content": "450K" }, "accessibilityLabel": "450 thousand views" },
                                          { "text": { "content": "11y ago" }, "accessibilityLabel": "11 years ago" }
                                        ]
                                      }
                                    ]
                                  }
                                },
                                "image": {
                                  "decoratedAvatarViewModel": {
                                    "avatar": {
                                      "avatarViewModel": {
                                        "image": {
                                          "sources": [ { "url": "https://img/avatar.jpg", "width": 68, "height": 68 } ]
                                        }
                                      }
                                    },
                                    "rendererContext": {
                                      "commandContext": {
                                        "onTap": {
                                          "innertubeCommand": {
                                            "browseEndpoint": { "browseId": "UC-ZK_AD388lNwLicR6j4umw" }
                                          }
                                        }
                                      }
                                    }
                                  }
                                }
                              }
                            }
                          }
                        },
                        {
                          "lockupViewModel": {
                            "contentId": "PL_IGNORE",
                            "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
                            "contentImage": { "collectionThumbnailViewModel": {} },
                            "metadata": { "lockupMetadataViewModel": { "title": { "content": "Mix Playlist" } } }
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val result = CommentsParser.parseWatchNext("dQw4w9WgXcQ", json.parseToJsonElement(payload).jsonObject)
        assertEquals(1, result.relatedVideos.size)
        val rec = result.relatedVideos.first()
        assertEquals("C6Vwl8bD33s", rec.id)
        assertEquals("Together Forever (1 Hour)", rec.title)
        assertEquals("Jacob Neill", rec.artist)
        assertEquals("UC-ZK_AD388lNwLicR6j4umw", rec.channelId)
        assertEquals("https://i.ytimg.com/vi/C6Vwl8bD33s/hqdefault.jpg", rec.artworkUrl)
        assertEquals("1:01:35", rec.durationText)
        assertEquals("450K views", rec.viewCountText)
        assertEquals("11y ago", rec.publishedTimeText)
        assertEquals("https://img/avatar.jpg", rec.channelAvatarUrl)
    }

    @Test
    fun parsesChannelLockupVideosAndShortsWithThumbnails() {
        val payload = """
            {
              "header": {
                "c4TabbedHeaderRenderer": {
                  "title": "Sample Channel",
                  "avatar": { "thumbnails": [ { "url": "https://img/ch.jpg", "width": 176, "height": 176 } ] }
                }
              },
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "title": "Videos",
                        "selected": true,
                        "content": {
                          "richGridRenderer": {
                            "contents": [
                              {
                                "richItemRenderer": {
                                  "content": {
                                    "lockupViewModel": {
                                      "contentId": "4uPCwfHYAlk",
                                      "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                                      "contentImage": {
                                        "thumbnailViewModel": {
                                          "image": {
                                            "sources": [
                                              { "url": "https://i.ytimg.com/vi/4uPCwfHYAlk/hq720.jpg", "width": 720, "height": 404 }
                                            ]
                                          },
                                          "overlays": [
                                            { "thumbnailBottomOverlayViewModel": { "badges": [ { "thumbnailBadgeViewModel": { "text": "4:37" } } ] } }
                                          ]
                                        }
                                      },
                                      "metadata": {
                                        "lockupMetadataViewModel": {
                                          "title": { "content": "Hold Me In Your Arms" },
                                          "metadata": {
                                            "contentMetadataViewModel": {
                                              "metadataRows": [
                                                { "metadataParts": [ { "text": { "content": "30K views" } }, { "text": { "content": "1 month ago" } } ] }
                                              ]
                                            }
                                          }
                                        }
                                      }
                                    }
                                  }
                                }
                              },
                              {
                                "richItemRenderer": {
                                  "content": {
                                    "shortsLockupViewModel": {
                                      "onTap": { "innertubeCommand": { "reelWatchEndpoint": { "videoId": "685V77JiHCg" } } },
                                      "overlayMetadata": {
                                        "primaryText": { "content": "Swing Short" },
                                        "secondRow": { "metadataParts": [ { "text": { "content": "20K views" } } ] }
                                      },
                                      "thumbnailViewModel": {
                                        "thumbnailViewModel": {
                                          "image": {
                                            "sources": [
                                              { "url": "https://i.ytimg.com/vi/685V77JiHCg/oar1.jpg", "width": 405, "height": 720 }
                                            ]
                                          }
                                        }
                                      }
                                    }
                                  }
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

        val page = ChannelParser.parseChannel("UC_SAMPLE", json.parseToJsonElement(payload).jsonObject)
        assertEquals(2, page.videos.size)
        assertEquals(0, page.playlists.size)

        val video = page.videos[0]
        assertEquals("4uPCwfHYAlk", video.id)
        assertEquals("https://i.ytimg.com/vi/4uPCwfHYAlk/hq720.jpg", video.artworkUrl)
        assertEquals("4:37", video.durationText)
        assertEquals("30K views", video.viewCountText)
        assertEquals("1 month ago", video.publishedTimeText)
        assertEquals("Sample Channel", video.artist)

        val short = page.videos[1]
        assertEquals("685V77JiHCg", short.id)
        assertEquals("https://i.ytimg.com/vi/685V77JiHCg/oar1.jpg", short.artworkUrl)
        assertEquals("20K views", short.viewCountText)
    }

    @Test
    fun normalizesProtocolRelativeAndPicksLastWhenNoDimensions() {
        val arr = buildJsonArray {
            add(buildJsonObject { put("url", "//img/small.jpg") })
            add(buildJsonObject { put("url", "//img/large.jpg") })
        }
        val url = ThumbnailHelper.pickBestUrl(arr)
        assertNotNull(url)
        assertTrue(url!!.startsWith("https://img/large.jpg"))
    }
}
