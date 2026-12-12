package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ChannelPhraseEntry
import com.example.data.local.ChannelPostPayload
import com.example.data.local.ChannelPostType
import com.example.data.local.ChannelRepository
import com.example.data.local.ChannelVideoInfo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChannelPersistenceTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var repository: ChannelRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ChannelRepository(db.channelDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `payload json round-trip preserves dialogue, natural vs literal, video info, and tips`() {
        val original = ChannelPostPayload(
            levelLabel = "A2–B1",
            badgeLabel = "NATURAL × LITERAL",
            cardTitle = "Tradução literal vs. Como nativos falam",
            sectionTitle = "EVITE SOAR GROSSEIRO",
            entries = listOf(
                ChannelPhraseEntry(
                    targetPhrase = "I'll pass on this one.",
                    portugueseMeaning = "Vou deixar passar dessa vez.",
                    phoneticGuide = "Ail pés on dis uân",
                    speakerLabel = "Você",
                    isUserSpeaker = true,
                    literalAvoid = "I don't want this.",
                    literalAvoidNote = "Soa duro demais"
                )
            ),
            focusPhrase = ChannelPhraseEntry("I'll pass on this one.", "Passo essa.", "Ail pés on dis uân"),
            examplePhrase = ChannelPhraseEntry("Thanks, but I'll pass.", "Obrigado, mas passo."),
            pronunciationTip = "Dê leve ênfase no som de 'th'.",
            videoInfo = ChannelVideoInfo(
                title = "How to pronounce offer",
                channelName = "YouTube • Pronúncia guiada",
                durationLabel = "10:38",
                focusWord = "offer",
                ipaLabel = "/ˈɔː.fər/",
                searchQuery = "how to pronounce offer english"
            )
        )

        val serialized = original.toJsonString()
        val parsed = ChannelPostPayload.fromJsonString(serialized)

        assertEquals(original, parsed)
        assertTrue(parsed.videoInfo!!.buildSafeYouTubeUrl().startsWith("https://www.youtube.com/results?search_query="))
    }

    @Test
    fun `starter catalog seeds the 5 rich card formats once per language`() = runTest {
        assertTrue(repository.ensureStarterPostsIfEmpty("en-US"))
        assertFalse("Second seed must be no-op", repository.ensureStarterPostsIfEmpty("en-US"))

        val enPosts = repository.observePosts("en-US").first()
        assertEquals(5, enPosts.size)
        assertTrue(enPosts.any { it.postType == ChannelPostType.DIALOGUE_SCENE })
        assertTrue(enPosts.any { it.postType == ChannelPostType.NATURAL_VS_LITERAL })
        assertTrue(enPosts.any { it.postType == ChannelPostType.EXPRESSION_LIST })
        assertTrue(enPosts.any { it.postType == ChannelPostType.VIDEO_PRONUNCIATION })
        assertTrue(enPosts.any { it.postType == ChannelPostType.QUICK_TIP })

        assertTrue(repository.ensureStarterPostsIfEmpty("es-ES"))
        val esPosts = repository.getPostsOnce("es-ES")
        assertTrue(esPosts.isNotEmpty())
        assertTrue(esPosts.all { it.channelLanguage == "es-ES" })
    }

    @Test
    fun `reactions, starring, daily deduplication, and legacy type mapping persist cleanly`() = runTest {
        val todayKey = "2026-12-11"
        assertFalse(repository.hasGeneratedForDay("en-US", todayKey))
        assertEquals(ChannelPostType.EXPRESSION_LIST, ChannelPostType.fromStorage("SLANG_LIST"))
        assertEquals(ChannelPostType.DIALOGUE_SCENE, ChannelPostType.fromStorage("TRAINING_DRILL"))

        val postId = repository.insertPost(
            channelLanguage = "en-US",
            postType = ChannelPostType.NATURAL_VS_LITERAL,
            title = "Tradução literal vs. Como nativos falam",
            payload = ChannelPostPayload(
                entries = listOf(ChannelPhraseEntry("I'll pass on this one.", "Passo essa."))
            ),
            dayKey = todayKey
        )

        assertTrue(repository.hasGeneratedForDay("en-US", todayKey))

        val initial = repository.getPostsOnce("en-US").first { it.id == postId }
        assertFalse(initial.isStarred)
        assertNull(initial.userReactionEmoji)

        repository.setReaction(postId, "🔥")
        repository.setStarred(postId, true)

        val updated = repository.getPostsOnce("en-US").first { it.id == postId }
        assertTrue(updated.isStarred)
        assertEquals("🔥", updated.userReactionEmoji)
        assertTrue(updated.buildPracticePrompt().contains("I'll pass on this one."))

        repository.setReaction(postId, null)
        assertNull(repository.getPostsOnce("en-US").first { it.id == postId }.userReactionEmoji)
    }
}
