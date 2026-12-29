package io.github.aethermusic.innertube

import io.github.aethermusic.innertube.model.AudioQuality
import io.github.aethermusic.innertube.model.MediaItemType
import io.github.aethermusic.innertube.model.VideoQuality
import io.github.aethermusic.innertube.parser.ChannelParser
import io.github.aethermusic.innertube.parser.CommentsParser
import io.github.aethermusic.innertube.parser.PlayerParser
import io.github.aethermusic.innertube.parser.VideoBrowseParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAndChannelParsersTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parsesVideoAndAudioFormatsAndSelectsQualityCap() {
        val raw = """
            {
              "playabilityStatus": {"status": "OK"},
              "videoDetails": {
                "videoId": "vid123",
                "title": "Sample Video",
                "author": "Creator Studio",
                "lengthSeconds": "240"
              },
              "streamingData": {
                "expiresInSeconds": "14400",
                "adaptiveFormats": [
                  {
                    "itag": 140,
                    "url": "https://cdn.example.com/audio_aac.m4a",
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "bitrate": 128000
                  },
                  {
                    "itag": 251,
                    "url": "https://cdn.example.com/audio_opus.webm",
                    "mimeType": "audio/webm; codecs=\"opus\"",
                    "bitrate": 160000
                  },
                  {
                    "itag": 136,
                    "url": "https://cdn.example.com/video_720.mp4",
                    "mimeType": "video/mp4; codecs=\"avc1.4d401f\"",
                    "width": 1280,
                    "height": 720,
                    "fps": 30,
                    "bitrate": 1200000,
                    "qualityLabel": "720p"
                  },
                  {
                    "itag": 137,
                    "url": "https://cdn.example.com/video_1080.mp4",
                    "mimeType": "video/mp4; codecs=\"avc1.640028\"",
                    "width": 1920,
                    "height": 1080,
                    "fps": 30,
                    "bitrate": 2400000,
                    "qualityLabel": "1080p"
                  },
                  {
                    "itag": 313,
                    "url": "https://cdn.example.com/video_2160.webm",
                    "mimeType": "video/webm; codecs=\"vp9\"",
                    "width": 3840,
                    "height": 2160,
                    "fps": 30,
                    "bitrate": 9000000,
                    "qualityLabel": "2160p"
                  }
                ]
              }
            }
        """.trimIndent()

        val result = PlayerParser.parsePlayer(json.parseToJsonElement(raw).jsonObject, AudioQuality.HIGH)
        assertEquals(3, result.videoFormats.size)
        assertEquals(137, PlayerParser.selectVideoFormat(result.videoFormats, VideoQuality.AUTO, preferAvcMp4 = true)?.itag)
        assertEquals(136, PlayerParser.selectVideoFormat(result.videoFormats, VideoQuality.P720, preferAvcMp4 = true)?.itag)
        assertEquals(140, PlayerParser.selectDownloadAudioFormat(result.availableFormats)?.itag)
    }

    @Test
    fun parsesVideoHomeAndSearchResults() {
        val homeJson = """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "selected": true,
                        "content": {
                          "richGridRenderer": {
                            "contents": [
                              {
                                "richItemRenderer": {
                                  "content": {
                                    "videoRenderer": {
                                      "videoId": "abc111",
                                      "title": {"runs": [{"text": "Ambient Architecture"}]},
                                      "ownerText": {"runs": [{"text": "Design Lab", "navigationEndpoint": {"browseEndpoint": {"browseId": "UC12345"}}}]},
                                      "lengthText": {"simpleText": "12:34"},
                                      "shortViewCountText": {"simpleText": "42K views"},
                                      "thumbnail": {"thumbnails": [{"url": "https://img.example.com/v1.jpg", "width": 640, "height": 360}]}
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

        val shelves = VideoBrowseParser.parseVideoHomeShelves(json.parseToJsonElement(homeJson).jsonObject)
        assertEquals(1, shelves.size)
        val item = shelves.first().items.first()
        assertEquals("abc111", item.id)
        assertEquals(MediaItemType.VIDEO, item.type)
        assertEquals("UC12345", item.channelId)
        assertEquals("42K views", item.viewCountText)
        assertTrue(item.isPlayable)
        assertTrue(item.isVideo)

        val searchJson = """
            {
              "contents": {
                "twoColumnSearchResultsRenderer": {
                  "primaryContents": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "itemSectionRenderer": {
                            "contents": [
                              {
                                "videoRenderer": {
                                  "videoId": "srch99",
                                  "title": {"runs": [{"text": "Minimal Desk Tour"}]},
                                  "ownerText": {"runs": [{"text": "Maker"}]},
                                  "lengthText": {"simpleText": "8:05"}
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
            }
        """.trimIndent()

        val search = VideoBrowseParser.parseVideoSearch(json.parseToJsonElement(searchJson).jsonObject)
        assertEquals(1, search.size)
        assertEquals("srch99", search.first().id)
        assertEquals("Minimal Desk Tour", search.first().title)
    }

    @Test
    fun parsesChannelPageModernHeaderAndVideos() {
        val raw = """
            {
              "metadata": {
                "channelMetadataRenderer": {
                  "title": "Horizon Visuals",
                  "description": "Cinema and sound design."
                }
              },
              "header": {
                "pageHeaderRenderer": {
                  "content": {
                    "pageHeaderViewModel": {
                      "title": {"dynamicTextViewModel": {"text": {"content": "Horizon Visuals"}}},
                      "banner": {"imageBannerViewModel": {"image": {"sources": [{"url": "https://img.example.com/banner.jpg", "width": 1280, "height": 300}]}}},
                      "image": {"decoratedAvatarViewModel": {"avatar": {"avatarViewModel": {"image": {"sources": [{"url": "https://img.example.com/avatar.jpg", "width": 200, "height": 200}]}}}}},
                      "metadata": {
                        "contentMetadataViewModel": {
                          "metadataRows": [
                            {"metadataParts": [{"text": {"content": "@horizonvisuals"}}, {"text": {"content": "1.2M subscribers"}}]}
                          ]
                        }
                      }
                    }
                  }
                }
              },
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "richGridRenderer": {
                            "contents": [
                              {
                                "richItemRenderer": {
                                  "content": {
                                    "videoRenderer": {
                                      "videoId": "chvid1",
                                      "title": {"runs": [{"text": "Night Rain 4K"}]},
                                      "lengthText": {"simpleText": "3:15"}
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

        val channel = ChannelParser.parseChannel("UC_HORIZON", json.parseToJsonElement(raw).jsonObject)
        assertEquals("Horizon Visuals", channel.name)
        assertEquals("@horizonvisuals", channel.handle)
        assertEquals("1.2M subscribers", channel.subscriberCountText)
        assertEquals("https://img.example.com/banner.jpg", channel.bannerUrl)
        assertEquals("https://img.example.com/avatar.jpg", channel.avatarUrl)
        assertEquals(1, channel.videos.size)
        assertEquals("UC_HORIZON", channel.videos.first().channelId)
    }

    @Test
    fun parsesWatchNextAndEntityComments() {
        val watchRaw = """
            {
              "contents": {
                "twoColumnWatchNextResults": {
                  "results": {
                    "results": {
                      "contents": [
                        {
                          "videoPrimaryInfoRenderer": {
                            "title": {"runs": [{"text": "Ocean Waves"}]},
                            "viewCount": {"videoViewCountRenderer": {"shortViewCount": {"simpleText": "95K views"}}}
                          }
                        },
                        {
                          "videoSecondaryInfoRenderer": {
                            "owner": {
                              "videoOwnerRenderer": {
                                "title": {"runs": [{"text": "Nature Sound", "navigationEndpoint": {"browseEndpoint": {"browseId": "UCNATURE"}}}]},
                                "subscriberCountText": {"simpleText": "540K subscribers"}
                              }
                            }
                          }
                        },
                        {
                          "itemSectionRenderer": {
                            "sectionIdentifier": "comment-item-section",
                            "contents": [
                              {
                                "continuationItemRenderer": {
                                  "continuationEndpoint": {
                                    "continuationCommand": {"token": "COMMENTS_TOK_1"}
                                  }
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  },
                  "secondaryResults": {
                    "secondaryResults": {
                      "results": [
                        {
                          "compactVideoRenderer": {
                            "videoId": "rel1",
                            "title": {"simpleText": "Forest Rain"},
                            "shortBylineText": {"runs": [{"text": "Nature Sound"}]},
                            "lengthText": {"simpleText": "10:00"}
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val watch = CommentsParser.parseWatchNext("vidA", json.parseToJsonElement(watchRaw).jsonObject)
        assertEquals("Ocean Waves", watch.title)
        assertEquals("UCNATURE", watch.channelId)
        assertEquals("COMMENTS_TOK_1", watch.commentsContinuation)
        assertEquals(1, watch.relatedVideos.size)
        assertEquals("rel1", watch.relatedVideos.first().id)

        val commentsRaw = """
            {
              "frameworkUpdates": {
                "entityBatchUpdate": {
                  "mutations": [
                    {
                      "payload": {
                        "commentEntityPayload": {
                          "properties": {
                            "commentId": "c1",
                            "content": {"content": "Incredible soundscape!"},
                            "publishedTime": "2 days ago"
                          },
                          "author": {
                            "displayName": "@alex",
                            "avatarThumbnailUrl": "https://img.example.com/u1.jpg"
                          },
                          "toolbar": {
                            "likeCountNotliked": "142",
                            "replyCount": "3"
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val page = CommentsParser.parseCommentsPage(json.parseToJsonElement(commentsRaw).jsonObject)
        assertEquals(1, page.comments.size)
        val c = page.comments.first()
        assertNotNull(c)
        assertEquals("@alex", c.author)
        assertEquals("Incredible soundscape!", c.text)
        assertEquals("142", c.likeCountText)
    }

    @Test
    fun parsesMultiLanguageAutoDubbedAudioTracksAndSelectsPreferredLanguage() {
        val raw = """
            {
              "playabilityStatus": {"status": "OK"},
              "videoDetails": {
                "videoId": "dubVid1",
                "title": "Science Explained",
                "author": "Lab Channel",
                "lengthSeconds": "300"
              },
              "streamingData": {
                "adaptiveFormats": [
                  {
                    "itag": 140,
                    "url": "https://cdn.example.com/audio_hi.m4a",
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "bitrate": 160000,
                    "audioTrack": {
                      "id": "hi.3",
                      "displayName": "Hindi",
                      "audioIsDefault": false,
                      "isAutoDubbed": true
                    }
                  },
                  {
                    "itag": 140,
                    "url": "https://cdn.example.com/audio_es.m4a",
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "bitrate": 128000,
                    "audioTrack": {
                      "id": "es-US.3",
                      "displayName": "Spanish (Auto-dubbed)",
                      "audioIsDefault": false
                    }
                  },
                  {
                    "itag": 140,
                    "url": "https://cdn.example.com/audio_en.m4a",
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "bitrate": 128000,
                    "audioTrack": {
                      "id": "en.4",
                      "displayName": "English original",
                      "audioIsDefault": true,
                      "isAutoDubbed": false
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val result = PlayerParser.parsePlayer(json.parseToJsonElement(raw).jsonObject, AudioQuality.HIGH)
        assertEquals(3, result.availableAudioTracks.size)

        // Original/default track always comes first even if a dub has higher bitrate.
        assertEquals("en.4", result.availableAudioTracks[0].id)
        assertTrue(result.availableAudioTracks[0].isDefault)
        assertEquals("en.4", result.selectedFormat.audioTrackId)

        // Both explicit `isAutoDubbed: true` and displayName auto-dub detection work.
        val hiTrack = result.availableAudioTracks.first { it.id == "hi.3" }
        val esTrack = result.availableAudioTracks.first { it.id == "es-US.3" }
        assertTrue(hiTrack.isAutoDubbed)
        assertEquals("HI", hiTrack.shortBadge)
        assertTrue(esTrack.isAutoDubbed)
        assertEquals("ES", esTrack.shortBadge)

        // Selecting a specific dubbed language returns the matching audio URL.
        val pickedHi = PlayerParser.selectFormat(result.availableFormats, AudioQuality.HIGH, "hi.3")
        assertEquals("https://cdn.example.com/audio_hi.m4a", pickedHi.url)

        val pickedDlEs = PlayerParser.selectDownloadAudioFormat(result.availableFormats, "es-US.3")
        assertEquals("https://cdn.example.com/audio_es.m4a", pickedDlEs?.url)
    }
}
