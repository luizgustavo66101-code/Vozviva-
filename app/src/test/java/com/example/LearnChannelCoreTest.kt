package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.learn.LearnBlueprint
import com.example.data.learn.LearnCardKind
import com.example.data.learn.LearnCardPayload
import com.example.data.learn.LearnContrastPair
import com.example.data.learn.LearnCurriculumCatalog
import com.example.data.learn.LearnCurriculumPlanner
import com.example.data.learn.LearnDialogueLine
import com.example.data.learn.LearnEditionGenerationRequest
import com.example.data.learn.LearnEditionGenerator
import com.example.data.learn.LearnEditionOrchestrator
import com.example.data.learn.LearnEditionSlot
import com.example.data.learn.LearnEditionSyncOutcome
import com.example.data.learn.LearnEditorialPalette
import com.example.data.learn.LearnFeedItem
import com.example.data.learn.LearnFeedRepository
import com.example.data.learn.LearnGeneratedEdition
import com.example.data.learn.LearnIllustrationGenerator
import com.example.data.learn.LearnLevel
import com.example.data.learn.LearnMediaType
import com.example.data.learn.LearnOfflineFallbackCatalog
import com.example.data.learn.LearnPhotoAttribution
import com.example.data.learn.LearnPhotoSearchClient
import com.example.data.learn.LearnPreferences
import com.example.data.learn.LearnQuizData
import com.example.data.learn.LearnVideoMeta
import com.example.data.learn.LearnVideoSearchClient
import com.example.data.learn.LearnVisualBoardData
import com.example.data.learn.LearnVisualFormat
import com.example.data.learn.LearnVisualRouter
import com.example.data.learn.LearnVocabRow
import com.example.data.learn.SpatialPose
import com.example.data.learn.WikimediaCommonsClient
import com.example.data.learn.YouTubePronunciationClient
import com.example.data.learn.buildLearnLanguagePairKey
import com.example.data.local.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LearnChannelCoreTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var repository: LearnFeedRepository
    private lateinit var prefs: LearnPreferences

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = LearnFeedRepository(db.learnFeedDao())
        prefs = LearnPreferences(app)
        prefs.clearAll()
    }

    @After
    fun tearDown() {
        db.close()
        prefs.clearAll()
    }

    @Test
    fun `edition slots map local hours accurately and disable overnight auto-generation`() {
        assertEquals(LearnEditionSlot.OVERNIGHT, LearnEditionSlot.fromHour(0))
        assertEquals(LearnEditionSlot.OVERNIGHT, LearnEditionSlot.fromHour(5))
        assertFalse(LearnEditionSlot.OVERNIGHT.allowsGeneration)

        assertEquals(LearnEditionSlot.MORNING, LearnEditionSlot.fromHour(6))
        assertEquals(LearnEditionSlot.MORNING, LearnEditionSlot.fromHour(12))
        assertTrue(LearnEditionSlot.MORNING.allowsGeneration)

        assertEquals(LearnEditionSlot.AFTERNOON, LearnEditionSlot.fromHour(13))
        assertEquals(LearnEditionSlot.AFTERNOON, LearnEditionSlot.fromHour(18))

        assertEquals(LearnEditionSlot.EVENING, LearnEditionSlot.fromHour(19))
        assertEquals(LearnEditionSlot.EVENING, LearnEditionSlot.fromHour(23))
    }

    @Test
    fun `curriculum has 25 topics and planner avoids recent topics and blueprints`() {
        assertEquals(25, LearnCurriculumCatalog.topics.size)
        assertEquals(5, LearnBlueprint.entries.size)
        LearnBlueprint.entries.forEach { bp ->
            assertEquals("Blueprint ${bp.id} must have 5 cards", 5, bp.cardSpecs.size)
        }

        val recentTopics = mutableListOf<String>()
        val recentBlueprints = mutableListOf<String>()

        repeat(6) { step ->
            val plan = LearnCurriculumPlanner.planNextEdition(
                slot = LearnEditionSlot.AFTERNOON,
                level = LearnLevel.BEGINNER,
                recentTopicIds = recentTopics,
                recentBlueprintIds = recentBlueprints,
                seedOffset = step
            )
            assertFalse("Topic must not repeat within recent window", plan.topic.id in recentTopics)
            if (recentBlueprints.size < LearnBlueprint.entries.size) {
                assertFalse("Blueprint must rotate cleanly", plan.blueprint.id in recentBlueprints)
            }
            recentTopics.add(plan.topic.id)
            recentBlueprints.add(plan.blueprint.id)
            if (recentBlueprints.size > LearnPreferences.MAX_RECENT_BLUEPRINTS) {
                recentBlueprints.removeAt(0)
            }
        }
    }

    @Test
    fun `visual router validates data and prevents consecutive duplicate board formats`() {
        val raw = listOf(
            LearnCardKind.EXPRESSION to LearnCardPayload(
                headline = "Card 1",
                targetPhrase = "I'll pass on this one",
                nativeTranslation = "Passo essa",
                visualBoard = LearnVisualBoardData(
                    format = LearnVisualFormat.INFOGRAPHIC,
                    rows = listOf(LearnVocabRow("I'll pass", "Passo"), LearnVocabRow("I'm good", "Estou bem"))
                )
            ),
            LearnCardKind.EXPRESSION to LearnCardPayload(
                headline = "Card 2",
                targetPhrase = "Maybe next time",
                nativeTranslation = "Talvez na próxima",
                visualBoard = LearnVisualBoardData(
                    format = LearnVisualFormat.INFOGRAPHIC,
                    rows = listOf(LearnVocabRow("Next time", "Próxima vez"), LearnVocabRow("Rain check", "Adiar"))
                )
            ),
            LearnCardKind.VOCABULARY to LearnCardPayload(
                headline = "Card 3",
                targetPhrase = "Next to the café",
                visualBoard = LearnVisualBoardData(
                    format = LearnVisualFormat.PREPOSITION_DIAGRAM,
                    rows = listOf(
                        LearnVocabRow("in", "dentro", spatialPose = SpatialPose.IN),
                        LearnVocabRow("on", "sobre", spatialPose = SpatialPose.ON)
                    )
                )
            )
        )

        val routed = LearnVisualRouter.routeEditionPayloads(raw, LearnBlueprint.FLUENCY_CONTRAST_DEEP_DIVE)
        val firstFormat = routed[0].second.visualBoard?.format
        val secondFormat = routed[1].second.visualBoard?.format
        val thirdFormat = routed[2].second.visualBoard?.format

        assertNotNull(firstFormat)
        assertNotNull(secondFormat)
        assertNotEquals("Consecutive visual boards must not repeat format", firstFormat, secondFormat)
        assertEquals(LearnVisualFormat.PREPOSITION_DIAGRAM, thirdFormat)
    }

    @Test
    fun `payload json round-trip preserves visual boards, spatial poses, quizzes, photo, and video`() {
        val original = LearnCardPayload(
            headline = "Direções na cidade",
            targetPhrase = "Right across the street",
            phoneticForNative = "Rait acróss dê strít",
            ipa = "/raɪt əˈkrɔːs ðə striːt/",
            nativeTranslation = "Bem do outro lado da rua",
            mediaType = LearnMediaType.VISUAL_BOARD,
            visualBoard = LearnVisualBoardData(
                format = LearnVisualFormat.PREPOSITION_DIAGRAM,
                palette = LearnEditorialPalette.WARM_CREAM,
                badgeLabel = "MAPA ESPACIAL",
                boardTitle = "Preposições",
                dialogueLines = listOf(LearnDialogueLine("Você", true, "Where is it?", "Uér iz it?", "/wer ɪz ɪt/", "Onde fica?")),
                contrastPairs = listOf(LearnContrastPair("In the front", "Literal", "In front of", "In frânt óv")),
                rows = listOf(LearnVocabRow("between", "entre", "bituín", "/bɪˈtwiːn/", SpatialPose.BETWEEN, "lugar"))
            ),
            quiz = LearnQuizData(
                question = "Qual é mais natural?",
                options = listOf("Op A", "Op B", "Op C"),
                correctIndex = 1,
                explanation = "Explicação",
                selectedIndex = 1
            ),
            photo = LearnPhotoAttribution(
                imageUrl = "https://upload.wikimedia.org/sample.jpg",
                author = "Ana Photographer",
                licenseShortName = "CC BY-SA 4.0",
                sourceUrl = "https://commons.wikimedia.org/wiki/File:Sample.jpg"
            ),
            video = LearnVideoMeta(
                videoId = "abc123XYZ",
                title = "Pronunciation Lesson",
                channelTitle = "Coach",
                watchUrl = "https://www.youtube.com/watch?v=abc123XYZ",
                isSearchFallback = false
            )
        )

        val decoded = LearnCardPayload.fromJsonString(original.toJsonString())
        assertEquals(original, decoded)
    }

    @Test
    fun `7-day retention prunes expired unsaved items while keeping saved items permanently`() = runTest {
        val nowMs = 1_800_000_000_000L
        val eightDaysMs = 8L * 24L * 60L * 60L * 1000L
        val twoDaysMs = 2L * 24L * 60L * 60L * 1000L
        val pairKey = buildLearnLanguagePairKey("pt-BR", "en-US")

        val base = LearnFeedItem(
            id = 0L,
            nativeLanguage = "pt-BR",
            targetLanguage = "en-US",
            languagePairKey = pairKey,
            cefrLevel = LearnLevel.BEGINNER,
            editionDayKey = "2026-12-01",
            editionSlot = LearnEditionSlot.MORNING,
            editionSlotKey = "2026-12-01_morning",
            topicId = "morning_coffee_order",
            blueprintId = LearnBlueprint.DIALOGUE_AND_CONTRAST.id,
            cardKind = LearnCardKind.EXPRESSION,
            orderInEdition = 0,
            payload = LearnCardPayload(headline = "Item"),
            isSaved = false,
            createdAt = nowMs
        )

        val ids = repository.insertEditionItems(
            listOf(
                base.copy(payload = LearnCardPayload(headline = "Expired Unsaved"), isSaved = false, createdAt = nowMs - eightDaysMs),
                base.copy(payload = LearnCardPayload(headline = "Expired Saved"), isSaved = true, createdAt = nowMs - eightDaysMs),
                base.copy(payload = LearnCardPayload(headline = "Recent Unsaved"), isSaved = false, createdAt = nowMs - twoDaysMs)
            )
        )

        val deleted = repository.pruneExpiredCache(nowMs)
        assertEquals(1, deleted)

        val remainingHeadlines = repository.observeFeed("pt-BR", "en-US").first().map { it.payload.headline }
        assertFalse("Expired unsaved must be pruned", "Expired Unsaved" in remainingHeadlines)
        assertTrue("Expired saved must stay permanently", "Expired Saved" in remainingHeadlines)
        assertTrue("Recent unsaved must stay", "Recent Unsaved" in remainingHeadlines)
        assertEquals(3, ids.size)
    }

    @Test
    fun `wikimedia license and candidate filters block logos, svgs, non-free, and repeated urls`() {
        assertTrue(WikimediaCommonsClient.isAcceptableLicense("CC BY-SA 4.0", "false"))
        assertTrue(WikimediaCommonsClient.isAcceptableLicense("CC0", "false"))
        assertTrue(WikimediaCommonsClient.isAcceptableLicense("Public domain", "false"))
        assertFalse(WikimediaCommonsClient.isAcceptableLicense("CC BY-NC 4.0", "false"))
        assertFalse(WikimediaCommonsClient.isAcceptableLicense("CC BY 4.0", "true"))

        assertTrue(WikimediaCommonsClient.isCleanPhotoCandidate("File:Cafe barista espresso.jpg", "image/jpeg", 1200, 800))
        assertFalse(WikimediaCommonsClient.isCleanPhotoCandidate("File:Company logo.png", "image/png", 1200, 800))
        assertFalse(WikimediaCommonsClient.isCleanPhotoCandidate("File:City map.svg", "image/svg+xml", 1200, 800))
        assertFalse(WikimediaCommonsClient.isCleanPhotoCandidate("File:Tiny.jpg", "image/jpeg", 200, 150))

        val sampleResponse = """
        {
          "query": {
            "pages": {
              "1": {
                "title": "File:Brand logo.png",
                "imageinfo": [{
                  "url": "https://upload.wikimedia.org/logo.png",
                  "mime": "image/png",
                  "width": 1000,
                  "height": 800,
                  "extmetadata": {
                    "LicenseShortName": {"value": "CC BY 4.0"}
                  }
                }]
              },
              "2": {
                "title": "File:Morning coffee cup.jpg",
                "imageinfo": [{
                  "url": "https://upload.wikimedia.org/coffee_full.jpg",
                  "thumburl": "https://upload.wikimedia.org/coffee_1080.jpg",
                  "descriptionurl": "https://commons.wikimedia.org/wiki/File:Morning_coffee_cup.jpg",
                  "mime": "image/jpeg",
                  "width": 1600,
                  "height": 1066,
                  "extmetadata": {
                    "LicenseShortName": {"value": "CC BY-SA 4.0"},
                    "Artist": {"value": "<a href='#'>Maria Silva</a>"},
                    "ImageDescription": {"value": "Fresh coffee on cafe table"}
                  }
                }]
              }
            }
          }
        }
        """.trimIndent()

        val found = WikimediaCommonsClient.parseFirstValidPhoto(sampleResponse, emptySet())
        assertNotNull(found)
        assertEquals("https://upload.wikimedia.org/coffee_1080.jpg", found?.imageUrl)
        assertEquals("Maria Silva", found?.author)
        assertEquals("CC BY-SA 4.0", found?.licenseShortName)

        val deduped = WikimediaCommonsClient.parseFirstValidPhoto(
            sampleResponse,
            excludedUrls = setOf("https://upload.wikimedia.org/coffee_1080.jpg")
        )
        assertNull("Already used URL must be skipped", deduped)
    }

    @Test
    fun `youtube client parses official API response and falls back honestly when key missing`() = runTest {
        val noKeyClient = YouTubePronunciationClient(apiKeyProvider = { "" })
        val fallback = noKeyClient.searchPronunciationVideo("how to pronounce offer", "Offer Pronunciation")
        assertTrue(fallback.isSearchFallback)
        assertNull(fallback.videoId)
        assertTrue(fallback.watchUrl.startsWith("https://www.youtube.com/results?search_query="))

        val apiJson = """
        {
          "items": [{
            "id": {"videoId": "dQw4w9WgXcQ"},
            "snippet": {
              "title": "How to pronounce offer correctly",
              "channelTitle": "English Coach",
              "thumbnails": {"high": {"url": "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"}}
            }
          }]
        }
        """.trimIndent()
        val parsed = YouTubePronunciationClient.parseFirstVideoResult(apiJson)
        assertNotNull(parsed)
        assertFalse(parsed!!.isSearchFallback)
        assertEquals("dQw4w9WgXcQ", parsed.videoId)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", parsed.watchUrl)
    }

    @Test
    fun `orchestrator enforces slot idempotency, overnight guard, quotas, and quota-free media recovery`() = runTest {
        var generationCalls = 0
        var photoRecoveryCalls = 0

        val fakeGenerator = object : LearnEditionGenerator {
            override suspend fun generateEdition(request: LearnEditionGenerationRequest): LearnGeneratedEdition {
                generationCalls++
                return LearnGeneratedEdition(
                    cards = listOf(
                        LearnCardKind.DIALOGUE to LearnCardPayload(
                            headline = "Diálogo 1",
                            targetPhrase = "I'll pass on this one",
                            visualBoard = LearnVisualBoardData(
                                format = LearnVisualFormat.DIALOGUE_SCENE,
                                dialogueLines = listOf(
                                    LearnDialogueLine("Colega", false, "Coffee?"),
                                    LearnDialogueLine("Você", true, "I'll pass on this one.")
                                )
                            )
                        ),
                        LearnCardKind.TIP to LearnCardPayload(
                            headline = "Foto cultural",
                            targetPhrase = "Cheers!",
                            mediaType = LearnMediaType.WIKIMEDIA_PHOTO,
                            mediaSearchQuery = "coffee shop street"
                        )
                    )
                )
            }
        }
        val fakeIllustration = object : LearnIllustrationGenerator {
            override suspend fun generateAndCacheIllustration(scenePrompt: String, cacheKey: String): String? = null
        }
        val fakePhotos = object : LearnPhotoSearchClient {
            override suspend fun searchLicensedPhoto(
                primaryQuery: String,
                fallbackQueries: List<String>,
                excludedUrls: Set<String>
            ): LearnPhotoAttribution {
                photoRecoveryCalls++
                return LearnPhotoAttribution(
                    imageUrl = "https://upload.wikimedia.org/photo_$photoRecoveryCalls.jpg",
                    author = "Author $photoRecoveryCalls",
                    licenseShortName = "CC BY 4.0",
                    sourceUrl = "https://commons.wikimedia.org/wiki/File:Photo_$photoRecoveryCalls.jpg"
                )
            }
        }
        val fakeVideos = object : LearnVideoSearchClient {
            override suspend fun searchPronunciationVideo(query: String, fallbackTitle: String): LearnVideoMeta =
                LearnOfflineFallbackCatalog.buildYouTubeSearchFallbackVideo(query, fallbackTitle)
        }

        val afternoonTimeMs = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 11, 15, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val orchestrator = LearnEditionOrchestrator(
            repository = repository,
            preferences = prefs,
            editionGenerator = fakeGenerator,
            illustrationGenerator = fakeIllustration,
            photoClient = fakePhotos,
            videoClient = fakeVideos,
            isNetworkAvailable = { true },
            nowProvider = { afternoonTimeMs }
        )

        // First call generates edition for Afternoon slot
        val firstOutcome = orchestrator.ensureEditionForCurrentSlot(forceNewEdition = false)
        assertTrue(firstOutcome is LearnEditionSyncOutcome.Generated)
        assertEquals(1, generationCalls)
        assertEquals(1, prefs.getDailyFeedGenerationsUsed(LearnEditionSlot.formatDayKey(afternoonTimeMs)))

        // Second call in same slot is strictly idempotent (0 AI calls!)
        val secondOutcome = orchestrator.ensureEditionForCurrentSlot(forceNewEdition = false)
        assertTrue(secondOutcome is LearnEditionSyncOutcome.AlreadyPresent)
        assertEquals(1, generationCalls)

        // Granular media recovery updates photo WITHOUT consuming daily feed generation quota
        val photoItem = repository.observeFeed("pt-BR", "en-US").first().first {
            it.payload.mediaType == LearnMediaType.WIKIMEDIA_PHOTO
        }
        val beforeUrl = photoItem.payload.photo?.imageUrl
        val recovered = orchestrator.recoverMediaForItem(photoItem.id)
        assertTrue(recovered)
        val afterUrl = repository.getByIdOnce(photoItem.id)?.payload?.photo?.imageUrl
        assertNotEquals(beforeUrl, afterUrl)
        assertEquals(1, prefs.getDailyFeedGenerationsUsed(LearnEditionSlot.formatDayKey(afternoonTimeMs)))

        // Overnight (03:00) never auto-triggers generation
        val overnightTimeMs = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 12, 3, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val overnightOrch = LearnEditionOrchestrator(
            repository = repository,
            preferences = prefs,
            editionGenerator = fakeGenerator,
            illustrationGenerator = fakeIllustration,
            photoClient = fakePhotos,
            videoClient = fakeVideos,
            isNetworkAvailable = { true },
            nowProvider = { overnightTimeMs }
        )
        val overnightOutcome = overnightOrch.ensureEditionForCurrentSlot(forceNewEdition = false)
        assertEquals(LearnEditionSyncOutcome.OvernightCacheOnly, overnightOutcome)
        assertEquals(1, generationCalls)
    }
}
