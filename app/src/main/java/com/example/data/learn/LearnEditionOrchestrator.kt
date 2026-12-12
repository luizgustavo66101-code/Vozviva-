package com.example.data.learn

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface LearnEditionSyncOutcome {
    data class Generated(val insertedCount: Int, val slotKey: String, val topicTitle: String) : LearnEditionSyncOutcome
    data class AlreadyPresent(val slotKey: String) : LearnEditionSyncOutcome
    data object OvernightCacheOnly : LearnEditionSyncOutcome
    data object OfflineCacheOnly : LearnEditionSyncOutcome
    data object DailyQuotaReached : LearnEditionSyncOutcome
    data class SeededOfflineStarter(val insertedCount: Int) : LearnEditionSyncOutcome
    data class Failed(val reason: String) : LearnEditionSyncOutcome
}

/**
 * Coordinates Canal Aprender edition generation, slot idempotency, Mutex concurrency guard,
 * daily quotas (12 feeds / 3 AI illustrations), parallel hybrid media enrichment, and
 * granular broken-media recovery.
 */
class LearnEditionOrchestrator(
    private val repository: LearnFeedRepository,
    private val preferences: LearnPreferences,
    private val editionGenerator: LearnEditionGenerator,
    private val illustrationGenerator: LearnIllustrationGenerator,
    private val photoClient: LearnPhotoSearchClient,
    private val videoClient: LearnVideoSearchClient,
    private val isNetworkAvailable: () -> Boolean,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        private const val TAG = "LearnEditionOrch"
    }

    private val generationMutex = Mutex()

    suspend fun ensureEditionForCurrentSlot(
        forceNewEdition: Boolean = false
    ): LearnEditionSyncOutcome = generationMutex.withLock {
        val nowMs = nowProvider()
        val nativeLang = preferences.nativeLanguage
        val targetLang = preferences.targetLanguage
        val level = preferences.cefrLevel
        val pairKey = buildLearnLanguagePairKey(nativeLang, targetLang)

        repository.pruneExpiredCache(nowMs)

        // Ensure offline starter cards exist when feed is completely empty so screen is never blank
        val hadAnyItems = repository.hasAnyItems(nativeLang, targetLang)
        if (!hadAnyItems && !isNetworkAvailable()) {
            val starter = LearnOfflineFallbackCatalog.buildStarterEdition(
                nativeLanguage = nativeLang,
                targetLanguage = targetLang,
                level = level,
                nowMs = nowMs
            )
            repository.insertEditionItems(starter)
            return@withLock LearnEditionSyncOutcome.SeededOfflineStarter(starter.size)
        }

        val currentSlot = LearnEditionSlot.currentSlot(nowMs)
        val dayKey = LearnEditionSlot.formatDayKey(nowMs)
        val slotKey = LearnEditionSlot.buildSlotKey(dayKey, currentSlot)

        // Overnight (00:00-05:59): never auto-trigger early generation unless user explicitly refreshes
        if (!forceNewEdition && !currentSlot.allowsGeneration) {
            if (!hadAnyItems) {
                val starter = LearnOfflineFallbackCatalog.buildStarterEdition(nativeLang, targetLang, level, nowMs)
                repository.insertEditionItems(starter)
                return@withLock LearnEditionSyncOutcome.SeededOfflineStarter(starter.size)
            }
            return@withLock LearnEditionSyncOutcome.OvernightCacheOnly
        }

        // Strict idempotency: 0 AI calls if current slot is already stored
        if (!forceNewEdition) {
            val slotExistsInDb = repository.hasEditionSlot(nativeLang, targetLang, slotKey)
            val slotExistsInPrefs = preferences.isSlotGenerated(pairKey, slotKey)
            if (slotExistsInDb || slotExistsInPrefs) {
                return@withLock LearnEditionSyncOutcome.AlreadyPresent(slotKey)
            }
        }

        if (!isNetworkAvailable()) {
            return@withLock LearnEditionSyncOutcome.OfflineCacheOnly
        }

        if (!preferences.canGenerateFeedToday(dayKey)) {
            return@withLock LearnEditionSyncOutcome.DailyQuotaReached
        }

        val recentTopics = preferences.getRecentTopicIds(pairKey)
        val recentBlueprints = preferences.getRecentBlueprintIds(pairKey, level)
        val plan = LearnCurriculumPlanner.planNextEdition(
            slot = currentSlot,
            level = level,
            recentTopicIds = recentTopics,
            recentBlueprintIds = recentBlueprints,
            seedOffset = preferences.getDailyFeedGenerationsUsed(dayKey)
        )
        val recentPhrases = repository.getRecentPhrasesForAntiRepetition(nativeLang, targetLang)
        val usedPhotoUrls = repository.getRecentPhotoUrls(nativeLang, targetLang)

        val request = LearnEditionGenerationRequest(
            nativeLanguage = nativeLang,
            targetLanguage = targetLang,
            level = level,
            slot = plan.slot,
            topic = plan.topic,
            blueprint = plan.blueprint,
            recentForbiddenPhrases = recentPhrases
        )

        return@withLock try {
            val generated = editionGenerator.generateEdition(request)
            preferences.incrementDailyFeedGenerations(dayKey)

            val enriched = enrichMediaInParallel(
                cards = generated.cards,
                topic = plan.topic,
                dayKey = dayKey,
                slotKey = slotKey,
                excludedPhotoUrls = usedPhotoUrls
            )

            val routed = LearnVisualRouter.routeEditionPayloads(
                rawCards = enriched,
                blueprint = plan.blueprint
            )

            val effectiveSlotKey = if (forceNewEdition) {
                "${slotKey}_manual_${nowMs}"
            } else {
                slotKey
            }

            val itemsToInsert = routed.mapIndexed { idx, (kind, payload) ->
                LearnFeedItem(
                    id = 0L,
                    nativeLanguage = nativeLang,
                    targetLanguage = targetLang,
                    languagePairKey = pairKey,
                    cefrLevel = level,
                    editionDayKey = dayKey,
                    editionSlot = plan.slot,
                    editionSlotKey = effectiveSlotKey,
                    topicId = plan.topic.id,
                    blueprintId = plan.blueprint.id,
                    cardKind = kind,
                    orderInEdition = idx,
                    payload = payload,
                    isSaved = false,
                    createdAt = nowMs + idx
                )
            }

            repository.insertEditionItems(itemsToInsert)
            preferences.recordTopicUsed(pairKey, plan.topic.id)
            preferences.recordBlueprintUsed(pairKey, level, plan.blueprint.id)
            if (!forceNewEdition) {
                preferences.markSlotGenerated(pairKey, slotKey)
            }

            LearnEditionSyncOutcome.Generated(
                insertedCount = itemsToInsert.size,
                slotKey = effectiveSlotKey,
                topicTitle = plan.topic.titlePt
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed generating learn edition for $pairKey ($slotKey)", t)
            if (!hadAnyItems) {
                val starter = LearnOfflineFallbackCatalog.buildStarterEdition(nativeLang, targetLang, level, nowMs)
                repository.insertEditionItems(starter)
            }
            LearnEditionSyncOutcome.Failed(t.localizedMessage ?: "Falha ao gerar edição.")
        }
    }

    /**
     * Granular recovery of broken media for a single card.
     * Never marks media broken when offline, and NEVER consumes daily AI text generation quota.
     */
    suspend fun recoverMediaForItem(itemId: Long): Boolean = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) return@withContext false
        val item = repository.getByIdOnce(itemId) ?: return@withContext false
        val payload = item.payload
        val topic = LearnCurriculumCatalog.findById(item.topicId)
        val excludedUrls = repository.getRecentPhotoUrls(item.nativeLanguage, item.targetLanguage)

        val updatedPayload: LearnCardPayload? = when (payload.mediaType) {
            LearnMediaType.WIKIMEDIA_PHOTO -> {
                val query = payload.mediaSearchQuery.ifBlank { topic?.defaultPhotoQuery ?: payload.headline }
                val newPhoto = photoClient.searchLicensedPhoto(
                    primaryQuery = query,
                    fallbackQueries = listOfNotNull(topic?.defaultPhotoQuery, "daily life city conversation"),
                    excludedUrls = excludedUrls + setOfNotNull(payload.photo?.imageUrl)
                )
                if (newPhoto != null) {
                    payload.copy(photo = newPhoto, mediaBroken = false)
                } else {
                    // Graceful fallback to native visual board so card never looks broken
                    LearnVisualRouter.routeCard(
                        cardKind = item.cardKind,
                        payload = payload.copy(photo = null, mediaType = LearnMediaType.VISUAL_BOARD, mediaBroken = false),
                        preferredFormat = null,
                        previousFormat = null,
                        cardIndex = item.orderInEdition
                    )
                }
            }
            LearnMediaType.YOUTUBE_VIDEO -> {
                val query = payload.mediaSearchQuery.ifBlank { topic?.defaultVideoTopic ?: payload.targetPhrase }
                val newVideo = videoClient.searchPronunciationVideo(
                    query = query,
                    fallbackTitle = payload.headline
                )
                payload.copy(video = newVideo, mediaBroken = false)
            }
            LearnMediaType.AI_ILLUSTRATION -> {
                val dayKey = LearnEditionSlot.formatDayKey(nowProvider())
                if (preferences.canGenerateAiIllustrationToday(dayKey) && payload.aiIllustrationPrompt.isNotBlank()) {
                    val path = try {
                        illustrationGenerator.generateAndCacheIllustration(
                            scenePrompt = payload.aiIllustrationPrompt,
                            cacheKey = "recover_${item.id}"
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    }
                    if (!path.isNullOrBlank()) {
                        preferences.incrementDailyAiIllustrations(dayKey)
                        payload.copy(aiIllustrationPath = path, mediaBroken = false)
                    } else null
                } else null
            }
            else -> null
        }

        if (updatedPayload != null) {
            repository.updatePayload(item.id, updatedPayload)
            true
        } else {
            false
        }
    }

    private suspend fun enrichMediaInParallel(
        cards: List<Pair<LearnCardKind, LearnCardPayload>>,
        topic: LearnCurriculumTopic,
        dayKey: String,
        slotKey: String,
        excludedPhotoUrls: Set<String>
    ): List<Pair<LearnCardKind, LearnCardPayload>> = coroutineScope {
        // Reserve at most 1 AI illustration slot per edition respecting daily cap (3/day)
        var illustrationReserved = false

        cards.mapIndexed { idx, (kind, payload) ->
            val shouldGenerateAiImage = payload.mediaType == LearnMediaType.AI_ILLUSTRATION &&
                !illustrationReserved &&
                payload.aiIllustrationPrompt.isNotBlank() &&
                preferences.canGenerateAiIllustrationToday(dayKey)

            if (shouldGenerateAiImage) {
                illustrationReserved = true
            }

            async(Dispatchers.IO) {
                val enrichedPayload = when {
                    shouldGenerateAiImage -> {
                        val path = try {
                            illustrationGenerator.generateAndCacheIllustration(
                                scenePrompt = payload.aiIllustrationPrompt,
                                cacheKey = "${slotKey}_$idx"
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (t: Throwable) {
                            Log.w(TAG, "AI illustration failed; routing to native visual board", t)
                            null
                        }
                        if (!path.isNullOrBlank()) {
                            preferences.incrementDailyAiIllustrations(dayKey)
                            payload.copy(
                                mediaType = LearnMediaType.AI_ILLUSTRATION,
                                aiIllustrationPath = path,
                                mediaBroken = false
                            )
                        } else {
                            payload.copy(mediaType = LearnMediaType.VISUAL_BOARD)
                        }
                    }

                    payload.mediaType == LearnMediaType.AI_ILLUSTRATION -> {
                        // Quota exhausted -> clean native board without error
                        payload.copy(mediaType = LearnMediaType.VISUAL_BOARD)
                    }

                    payload.mediaType == LearnMediaType.WIKIMEDIA_PHOTO -> {
                        val query = payload.mediaSearchQuery.ifBlank { topic.defaultPhotoQuery }
                        val photo = photoClient.searchLicensedPhoto(
                            primaryQuery = query,
                            fallbackQueries = listOf(topic.defaultPhotoQuery, "everyday lifestyle cafe street"),
                            excludedUrls = excludedPhotoUrls
                        )
                        if (photo != null) {
                            payload.copy(
                                mediaType = LearnMediaType.WIKIMEDIA_PHOTO,
                                photo = photo,
                                mediaBroken = false
                            )
                        } else {
                            payload.copy(mediaType = LearnMediaType.VISUAL_BOARD)
                        }
                    }

                    payload.mediaType == LearnMediaType.YOUTUBE_VIDEO -> {
                        val query = payload.mediaSearchQuery.ifBlank { topic.defaultVideoTopic }
                        val video = videoClient.searchPronunciationVideo(
                            query = query,
                            fallbackTitle = payload.headline.ifBlank { payload.targetPhrase }
                        )
                        payload.copy(
                            mediaType = LearnMediaType.YOUTUBE_VIDEO,
                            video = video,
                            mediaBroken = false
                        )
                    }

                    else -> payload
                }
                kind to enrichedPayload
            }
        }.awaitAll()
    }
}
