package com.example.data.learn

data class LearnBlueprintCardSpec(
    val cardKind: LearnCardKind,
    val preferredMediaType: LearnMediaType,
    val preferredVisualFormat: LearnVisualFormat?,
    val roleInstruction: String
)

enum class LearnBlueprint(
    val id: String,
    val labelPt: String,
    val cardSpecs: List<LearnBlueprintCardSpec>
) {
    DIALOGUE_AND_CONTRAST(
        id = "DIALOGUE_AND_CONTRAST",
        labelPt = "Diálogo + Natural vs. Literal",
        cardSpecs = listOf(
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.DIALOGUE,
                preferredMediaType = LearnMediaType.VISUAL_BOARD,
                preferredVisualFormat = LearnVisualFormat.DIALOGUE_SCENE,
                roleInstruction = "Mini-diálogo realista de 4 falas alternadas (Colega/Você) sobre o tema"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.CONTRAST,
                preferredMediaType = LearnMediaType.VISUAL_BOARD,
                preferredVisualFormat = LearnVisualFormat.NATURAL_CONTRAST,
                roleInstruction = "Quadro Natural × Tradução Literal com 4 pares (Evite literal vs. Como nativos falam)"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.EXPRESSION,
                preferredMediaType = LearnMediaType.VISUAL_BOARD,
                preferredVisualFormat = LearnVisualFormat.EXPRESSION_WAYS,
                roleInstruction = "5 jeitos naturais de expressar a intenção principal com nuances de tom"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.VIDEO,
                preferredMediaType = LearnMediaType.YOUTUBE_VIDEO,
                preferredVisualFormat = null,
                roleInstruction = "Treino de pronúncia focado no som-chave do tópico + query de busca no YouTube"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.CHALLENGE,
                preferredMediaType = LearnMediaType.NONE,
                preferredVisualFormat = null,
                roleInstruction = "Desafio rápido de múltipla escolha (3 opções) testando tato social e uso natural"
            )
        )
    ),
    ILLUSTRATED_SCENE_FOCUS(
        id = "ILLUSTRATED_SCENE_FOCUS",
        labelPt = "Cena Ilustrada + Vocabulário",
        cardSpecs = listOf(
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.EXPRESSION,
                preferredMediaType = LearnMediaType.AI_ILLUSTRATION,
                preferredVisualFormat = LearnVisualFormat.AI_ILLUSTRATION,
                roleInstruction = "Cena cotidiana ilustrada (prompt visual limpo sem texto) ancorando a expressão central"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.VOCABULARY,
                preferredMediaType = LearnMediaType.VISUAL_BOARD,
                preferredVisualFormat = LearnVisualFormat.ILLUSTRATED_VOCAB,
                roleInstruction = "Vocabulário visual de 5 itens práticos usados na cena"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.DIALOGUE,
                preferredMediaType = LearnMediaType.VISUAL_BOARD,
                preferredVisualFormat = LearnVisualFormat.DIALOGUE_SCENE,
                roleInstruction = "Diálogo curto de 4 falas aplicando o vocabulário da cena"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.TIP,
                preferredMediaType = LearnMediaType.WIKIMEDIA_PHOTO,
                preferredVisualFormat = null,
                roleInstruction = "Nota cultural real do dia a dia ilustrada por foto do Wikimedia Commons"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.CHALLENGE,
                preferredMediaType = LearnMediaType.NONE,
                preferredVisualFormat = null,
                roleInstruction = "Desafio situacional de 3 opções baseado na cena"
            )
        )
    ),
    SPATIAL_AND_MINDMAP(
        id = "SPATIAL_AND_MINDMAP",
        labelPt = "Espacial + Mapa Mental",
        cardSpecs = listOf(
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.VOCABULARY,
                preferredMediaType = LearnMediaType.VISUAL_BOARD,
                preferredVisualFormat = LearnVisualFormat.PREPOSITION_DIAGRAM,
                roleInstruction = "Quadro espacial com 4 preposições/posições usando spatialPose (IN, ON, UNDER, OVER, NEXT_TO, BETWEEN, BEHIND, IN_FRONT_OF, INTO, OUT_OF, THROUGH, AROUND)"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.VOCABULARY,
                preferredMediaType = LearnMediaType.VISUAL_BOARD,
                preferredVisualFormat = LearnVisualFormat.MIND_MAP,
                roleInstruction = "Mapa mental ao redor de um verbo/conceito central com 5 ramificações naturais"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.EXPRESSION,
                preferredMediaType = LearnMediaType.VISUAL_BOARD,
                preferredVisualFormat = LearnVisualFormat.GRAMMAR_BOARD,
                roleInstruction = "Quadro de estrutura prática (padrão de frase que desbloqueia dezenas de falas)"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.VIDEO,
                preferredMediaType = LearnMediaType.YOUTUBE_VIDEO,
                preferredVisualFormat = null,
                roleInstruction = "Ritmo e redução sonora em fala conectada com query de vídeo de pronúncia"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.CHALLENGE,
                preferredMediaType = LearnMediaType.NONE,
                preferredVisualFormat = null,
                roleInstruction = "Desafio de preenchimento/escolha natural com 3 opções"
            )
        )
    ),
    FLUENCY_CONTRAST_DEEP_DIVE(
        id = "FLUENCY_CONTRAST_DEEP_DIVE",
        labelPt = "Imersão de Fluência e Nuance",
        cardSpecs = listOf(
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.CONTRAST,
                preferredMediaType = LearnMediaType.VISUAL_BOARD,
                preferredVisualFormat = LearnVisualFormat.COMPARISON_TABLE,
                roleInstruction = "Tabela comparativa (Formal vs. Casual ou Erro comum vs. Nativo) com 4 linhas"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.EXPRESSION,
                preferredMediaType = LearnMediaType.VISUAL_BOARD,
                preferredVisualFormat = LearnVisualFormat.INFOGRAPHIC,
                roleInstruction = "Infográfico com 4 passos/blocos práticos para conduzir a situação com naturalidade"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.CONTRAST,
                preferredMediaType = LearnMediaType.VISUAL_BOARD,
                preferredVisualFormat = LearnVisualFormat.NATURAL_CONTRAST,
                roleInstruction = "Natural × Literal focado em evitar tradução ao pé da letra"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.TIP,
                preferredMediaType = LearnMediaType.WIKIMEDIA_PHOTO,
                preferredVisualFormat = null,
                roleInstruction = "Micro-dica de entonação, cortesia e contexto cultural com foto real"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.CHALLENGE,
                preferredMediaType = LearnMediaType.NONE,
                preferredVisualFormat = null,
                roleInstruction = "Desafio de nuance de registro (3 opções) com explicação clara"
            )
        )
    ),
    REAL_LIFE_IMMERSION(
        id = "REAL_LIFE_IMMERSION",
        labelPt = "Vida Real & Esquema Temático",
        cardSpecs = listOf(
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.VOCABULARY,
                preferredMediaType = LearnMediaType.VISUAL_BOARD,
                preferredVisualFormat = LearnVisualFormat.THEMATIC_SCHEME,
                roleInstruction = "Esquema temático agrupando 5 expressões essenciais da situação real"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.DIALOGUE,
                preferredMediaType = LearnMediaType.VISUAL_BOARD,
                preferredVisualFormat = LearnVisualFormat.DIALOGUE_SCENE,
                roleInstruction = "Diálogo autêntico de 4 falas com resposta inesperada ou solução prática"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.EXPRESSION,
                preferredMediaType = LearnMediaType.WIKIMEDIA_PHOTO,
                preferredVisualFormat = null,
                roleInstruction = "Expressão-chave do cotidiano acompanhada de foto contextual licenciada"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.VIDEO,
                preferredMediaType = LearnMediaType.YOUTUBE_VIDEO,
                preferredVisualFormat = null,
                roleInstruction = "Treino de pronúncia focado em uma palavra difícil do tema"
            ),
            LearnBlueprintCardSpec(
                cardKind = LearnCardKind.CHALLENGE,
                preferredMediaType = LearnMediaType.NONE,
                preferredVisualFormat = null,
                roleInstruction = "Desafio final de reação rápida (3 opções)"
            )
        )
    );

    companion object {
        fun fromId(raw: String?): LearnBlueprint =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: DIALOGUE_AND_CONTRAST
    }
}

data class LearnCurriculumTopic(
    val id: String,
    val titlePt: String,
    val scenarioPrompt: String,
    val allowedSlots: Set<LearnEditionSlot>,
    val allowedLevels: Set<LearnLevel>,
    val defaultPhotoQuery: String,
    val defaultVideoTopic: String
)

object LearnCurriculumCatalog {

    val topics: List<LearnCurriculumTopic> = listOf(
        // MORNING (8 topics)
        LearnCurriculumTopic(
            id = "morning_coffee_order",
            titlePt = "Pedir café e personalizar bebida sem travar",
            scenarioPrompt = "Ordering coffee, milk alternatives, size, and takeaway naturally during a morning rush",
            allowedSlots = setOf(LearnEditionSlot.MORNING),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "barista coffee cup cafe counter",
            defaultVideoTopic = "ordering coffee pronunciation"
        ),
        LearnCurriculumTopic(
            id = "morning_standup_sync",
            titlePt = "Atualizar a equipe no início do expediente",
            scenarioPrompt = "Sharing quick morning work updates, blockers, and priorities concisely",
            allowedSlots = setOf(LearnEditionSlot.MORNING),
            allowedLevels = setOf(LearnLevel.INTERMEDIATE, LearnLevel.ADVANCED),
            defaultPhotoQuery = "office team morning meeting desk",
            defaultVideoTopic = "workplace meeting expressions pronunciation"
        ),
        LearnCurriculumTopic(
            id = "morning_commute_transit",
            titlePt = "Transporte público, atrasos e conexões",
            scenarioPrompt = "Asking about platforms, delays, ticket validation, and seating on trains or buses",
            allowedSlots = setOf(LearnEditionSlot.MORNING, LearnEditionSlot.AFTERNOON),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "metro station train platform commuter",
            defaultVideoTopic = "public transport vocabulary pronunciation"
        ),
        LearnCurriculumTopic(
            id = "morning_polite_greetings",
            titlePt = "Cumprimentos naturais além do básico de livro",
            scenarioPrompt = "Warm, authentic morning greetings and small talk with colleagues and neighbors",
            allowedSlots = setOf(LearnEditionSlot.MORNING),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "morning sunlight city street walking",
            defaultVideoTopic = "natural greetings pronunciation"
        ),
        LearnCurriculumTopic(
            id = "morning_study_focus",
            titlePt = "Organizar rotina de estudos e pedir esclarecimentos",
            scenarioPrompt = "Asking a teacher or classmate to repeat, clarify a point, or share study notes",
            allowedSlots = setOf(LearnEditionSlot.MORNING),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "notebook desk study library morning",
            defaultVideoTopic = "classroom phrases pronunciation"
        ),
        LearnCurriculumTopic(
            id = "morning_reschedule_call",
            titlePt = "Remarcar uma reunião ou compromisso com elegância",
            scenarioPrompt = "Rescheduling a call or appointment politely when something urgent comes up",
            allowedSlots = setOf(LearnEditionSlot.MORNING, LearnEditionSlot.AFTERNOON),
            allowedLevels = setOf(LearnLevel.INTERMEDIATE, LearnLevel.ADVANCED),
            defaultPhotoQuery = "calendar laptop workspace morning",
            defaultVideoTopic = "reschedule meeting pronunciation"
        ),
        LearnCurriculumTopic(
            id = "morning_bakery_breakfast",
            titlePt = "Na padaria e no café da manhã de hotel",
            scenarioPrompt = "Choosing fresh bakery items, asking about ingredients, and confirming allergies",
            allowedSlots = setOf(LearnEditionSlot.MORNING),
            allowedLevels = setOf(LearnLevel.BEGINNER),
            defaultPhotoQuery = "fresh bakery bread croissants counter",
            defaultVideoTopic = "bakery breakfast vocabulary pronunciation"
        ),
        LearnCurriculumTopic(
            id = "morning_negotiate_deadlines",
            titlePt = "Alinhar prazos realistas sem parecer resistente",
            scenarioPrompt = "Pushing back diplomatically on unrealistic timelines and proposing clear trade-offs",
            allowedSlots = setOf(LearnEditionSlot.MORNING),
            allowedLevels = setOf(LearnLevel.ADVANCED),
            defaultPhotoQuery = "modern office laptop planning",
            defaultVideoTopic = "diplomatic workplace phrases pronunciation"
        ),

        // AFTERNOON (9 topics)
        LearnCurriculumTopic(
            id = "afternoon_decline_invite",
            titlePt = "Recusar um convite de última hora com tato",
            scenarioPrompt = "Politely turning down a spontaneous coffee or lunch invite while keeping warmth",
            allowedSlots = setOf(LearnEditionSlot.AFTERNOON, LearnEditionSlot.EVENING),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE, LearnLevel.ADVANCED),
            defaultPhotoQuery = "friends cafe table conversation",
            defaultVideoTopic = "how to pronounce offer politely"
        ),
        LearnCurriculumTopic(
            id = "afternoon_restaurant_modifications",
            titlePt = "Pedir ajustes no prato e dividir a conta no restaurante",
            scenarioPrompt = "Requesting side swaps, checking spice levels, and splitting the bill smoothly",
            allowedSlots = setOf(LearnEditionSlot.AFTERNOON, LearnEditionSlot.EVENING),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "restaurant table lunch dishes",
            defaultVideoTopic = "restaurant phrases pronunciation"
        ),
        LearnCurriculumTopic(
            id = "afternoon_airport_checkin",
            titlePt = "Aeroporto, bagagem e troca de assento",
            scenarioPrompt = "Handling check-in bags, boarding gates, seat requests, and tight connections",
            allowedSlots = setOf(LearnEditionSlot.AFTERNOON, LearnEditionSlot.MORNING),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "airport terminal departure board",
            defaultVideoTopic = "airport travel pronunciation"
        ),
        LearnCurriculumTopic(
            id = "afternoon_shopping_returns",
            titlePt = "Trocar tamanho, pedir desconto ou devolver compra",
            scenarioPrompt = "Asking for another size, checking return policies, and requesting a receipt or refund",
            allowedSlots = setOf(LearnEditionSlot.AFTERNOON),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "clothing store retail shelf",
            defaultVideoTopic = "shopping returns vocabulary pronunciation"
        ),
        LearnCurriculumTopic(
            id = "afternoon_pharmacy_health",
            titlePt = "Descrever sintomas leves na farmácia",
            scenarioPrompt = "Explaining headaches, allergies, or sore throat and asking how to take over-the-counter medicine",
            allowedSlots = setOf(LearnEditionSlot.AFTERNOON),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "pharmacy interior medicine counter",
            defaultVideoTopic = "pharmacy symptoms pronunciation"
        ),
        LearnCurriculumTopic(
            id = "afternoon_directions_landmarks",
            titlePt = "Pedir e entender direções com pontos de referência",
            scenarioPrompt = "Asking how to reach a place on foot using spatial prepositions and landmarks",
            allowedSlots = setOf(LearnEditionSlot.AFTERNOON),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "city intersection street sign crosswalk",
            defaultVideoTopic = "giving directions prepositions pronunciation"
        ),
        LearnCurriculumTopic(
            id = "afternoon_hotel_issue",
            titlePt = "Resolver imprevistos no hotel com calma",
            scenarioPrompt = "Reporting a noisy room, Wi-Fi issue, or requesting late checkout courteously",
            allowedSlots = setOf(LearnEditionSlot.AFTERNOON, LearnEditionSlot.EVENING),
            allowedLevels = setOf(LearnLevel.INTERMEDIATE, LearnLevel.ADVANCED),
            defaultPhotoQuery = "hotel lobby reception desk",
            defaultVideoTopic = "hotel check in requests pronunciation"
        ),
        LearnCurriculumTopic(
            id = "afternoon_quick_errands",
            titlePt = "Recados rápidos, entregas e portaria",
            scenarioPrompt = "Handling package pickup, quick favors, and clarifying delivery instructions",
            allowedSlots = setOf(LearnEditionSlot.AFTERNOON),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "cardboard parcel delivery doorstep",
            defaultVideoTopic = "everyday errands phrases pronunciation"
        ),
        LearnCurriculumTopic(
            id = "afternoon_customer_support",
            titlePt = "Resolver cobrança ou cancelamento no atendimento",
            scenarioPrompt = "Explaining a billing error, disputing an unexpected charge, and asking for confirmation",
            allowedSlots = setOf(LearnEditionSlot.AFTERNOON),
            allowedLevels = setOf(LearnLevel.INTERMEDIATE, LearnLevel.ADVANCED),
            defaultPhotoQuery = "person talking smartphone notebook",
            defaultVideoTopic = "customer service phrases pronunciation"
        ),

        // EVENING (8 topics)
        LearnCurriculumTopic(
            id = "evening_movies_series",
            titlePt = "Comentar filmes e séries sem parecer robótico",
            scenarioPrompt = "Reacting to plot twists, binge-watching, and recommending shows naturally",
            allowedSlots = setOf(LearnEditionSlot.EVENING),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE, LearnLevel.ADVANCED),
            defaultPhotoQuery = "cinema theater evening screen",
            defaultVideoTopic = "talking about movies pronunciation"
        ),
        LearnCurriculumTopic(
            id = "evening_dinner_friends",
            titlePt = "Bate-papo descontraído no jantar com amigos",
            scenarioPrompt = "Catching up after a long week, reacting with empathy, and keeping conversation flowing",
            allowedSlots = setOf(LearnEditionSlot.EVENING),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "friends dinner table warm lighting",
            defaultVideoTopic = "casual conversation reactions pronunciation"
        ),
        LearnCurriculumTopic(
            id = "evening_unwind_exhaustion",
            titlePt = "Falar de cansaço e descanso como nativo",
            scenarioPrompt = "Natural informal expressions for feeling drained, recharging, and taking it easy",
            allowedSlots = setOf(LearnEditionSlot.EVENING),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "cozy living room evening tea",
            defaultVideoTopic = "informal tired expressions pronunciation"
        ),
        LearnCurriculumTopic(
            id = "evening_music_concerts",
            titlePt = "Conversar sobre músicas, shows e playlists",
            scenarioPrompt = "Describing catchy songs, live concerts, and musical taste casually",
            allowedSlots = setOf(LearnEditionSlot.EVENING),
            allowedLevels = setOf(LearnLevel.INTERMEDIATE, LearnLevel.ADVANCED),
            defaultPhotoQuery = "live music concert stage lights",
            defaultVideoTopic = "music vocabulary pronunciation"
        ),
        LearnCurriculumTopic(
            id = "evening_weekend_plans",
            titlePt = "Combinar planos de fim de semana sem pressão",
            scenarioPrompt = "Suggesting flexible weekend ideas, checking availability, and confirming loosely",
            allowedSlots = setOf(LearnEditionSlot.EVENING, LearnEditionSlot.AFTERNOON),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "city park sunset walking",
            defaultVideoTopic = "weekend plans expressions pronunciation"
        ),
        LearnCurriculumTopic(
            id = "evening_storytelling_fillers",
            titlePt = "Contar uma história usando conectores naturais",
            scenarioPrompt = "Using conversational discourse markers to tell a funny or unexpected story smoothly",
            allowedSlots = setOf(LearnEditionSlot.EVENING),
            allowedLevels = setOf(LearnLevel.INTERMEDIATE, LearnLevel.ADVANCED),
            defaultPhotoQuery = "warm cafe night conversation",
            defaultVideoTopic = "conversational fillers pronunciation"
        ),
        LearnCurriculumTopic(
            id = "evening_subtle_opinions",
            titlePt = "Dar opinião sincera e discordar com leveza",
            scenarioPrompt = "Expressing nuanced agreement, partial disagreement, and reflections in casual debates",
            allowedSlots = setOf(LearnEditionSlot.EVENING),
            allowedLevels = setOf(LearnLevel.ADVANCED, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "bookshelf coffee evening discussion",
            defaultVideoTopic = "expressing opinions naturally pronunciation"
        ),
        LearnCurriculumTopic(
            id = "evening_cooking_at_home",
            titlePt = "Cozinhar em casa e improvisar o jantar",
            scenarioPrompt = "Talking about leftovers, quick recipes, seasoning, and kitchen prepositions",
            allowedSlots = setOf(LearnEditionSlot.EVENING),
            allowedLevels = setOf(LearnLevel.BEGINNER, LearnLevel.INTERMEDIATE),
            defaultPhotoQuery = "home kitchen cooking pan vegetables",
            defaultVideoTopic = "cooking kitchen vocabulary pronunciation"
        )
    )

    fun findById(id: String): LearnCurriculumTopic? = topics.firstOrNull { it.id == id }
}

data class LearnEditionPlan(
    val topic: LearnCurriculumTopic,
    val blueprint: LearnBlueprint,
    val slot: LearnEditionSlot,
    val level: LearnLevel
)

object LearnCurriculumPlanner {

    fun planNextEdition(
        slot: LearnEditionSlot,
        level: LearnLevel,
        recentTopicIds: List<String>,
        recentBlueprintIds: List<String>,
        seedOffset: Int = 0
    ): LearnEditionPlan {
        val effectiveSlot = if (slot == LearnEditionSlot.OVERNIGHT) LearnEditionSlot.EVENING else slot
        val recentTopicsSet = recentTopicIds.toSet()

        val exactPool = LearnCurriculumCatalog.topics.filter {
            effectiveSlot in it.allowedSlots && level in it.allowedLevels && it.id !in recentTopicsSet
        }
        val slotPool = LearnCurriculumCatalog.topics.filter {
            effectiveSlot in it.allowedSlots && it.id !in recentTopicsSet
        }
        val levelPool = LearnCurriculumCatalog.topics.filter {
            level in it.allowedLevels && it.id !in recentTopicsSet
        }
        val fallbackPool = LearnCurriculumCatalog.topics.filter { it.id !in recentTopicsSet }
            .ifEmpty { LearnCurriculumCatalog.topics }

        val chosenTopicPool = when {
            exactPool.isNotEmpty() -> exactPool
            slotPool.isNotEmpty() -> slotPool
            levelPool.isNotEmpty() -> levelPool
            else -> fallbackPool
        }
        val topicIndex = ((recentTopicIds.size + seedOffset) % chosenTopicPool.size).coerceAtLeast(0)
        val chosenTopic = chosenTopicPool[topicIndex]

        val recentBlueprintsSet = recentBlueprintIds.toSet()
        val availableBlueprints = LearnBlueprint.entries.filter { it.id !in recentBlueprintsSet }
            .ifEmpty {
                val lastUsed = recentBlueprintIds.lastOrNull()
                LearnBlueprint.entries.filterNot { it.id == lastUsed }.ifEmpty { LearnBlueprint.entries }
            }
        val bpIndex = ((recentBlueprintIds.size + seedOffset) % availableBlueprints.size).coerceAtLeast(0)
        val chosenBlueprint = availableBlueprints[bpIndex]

        return LearnEditionPlan(
            topic = chosenTopic,
            blueprint = chosenBlueprint,
            slot = effectiveSlot,
            level = level
        )
    }
}

object LearnVisualRouter {

    private val paletteRotation = listOf(
        LearnEditorialPalette.EDITORIAL_DARK,
        LearnEditorialPalette.CRISP_LIGHT,
        LearnEditorialPalette.WARM_CREAM,
        LearnEditorialPalette.OCEAN_MIND,
        LearnEditorialPalette.LILAC_SCHEME,
        LearnEditorialPalette.FLAGS_COMPARE
    )

    fun routeEditionPayloads(
        rawCards: List<Pair<LearnCardKind, LearnCardPayload>>,
        blueprint: LearnBlueprint
    ): List<Pair<LearnCardKind, LearnCardPayload>> {
        var previousFormat: LearnVisualFormat? = null
        return rawCards.mapIndexed { idx, (kind, payload) ->
            val spec = blueprint.cardSpecs.getOrNull(idx)
            val routed = routeCard(
                cardKind = kind,
                payload = payload,
                preferredFormat = spec?.preferredVisualFormat,
                previousFormat = previousFormat,
                cardIndex = idx
            )
            if (routed.mediaType == LearnMediaType.VISUAL_BOARD) {
                previousFormat = routed.visualBoard?.format
            } else if (routed.mediaType == LearnMediaType.AI_ILLUSTRATION) {
                previousFormat = LearnVisualFormat.AI_ILLUSTRATION
            }
            kind to routed
        }
    }

    fun routeCard(
        cardKind: LearnCardKind,
        payload: LearnCardPayload,
        preferredFormat: LearnVisualFormat?,
        previousFormat: LearnVisualFormat?,
        cardIndex: Int
    ): LearnCardPayload {
        if (cardKind == LearnCardKind.CHALLENGE) {
            return payload.copy(mediaType = LearnMediaType.NONE, visualBoard = null)
        }
        if (payload.mediaType == LearnMediaType.YOUTUBE_VIDEO && payload.video != null) {
            return payload
        }
        if (payload.mediaType == LearnMediaType.WIKIMEDIA_PHOTO && payload.photo != null) {
            return payload
        }
        if (payload.mediaType == LearnMediaType.AI_ILLUSTRATION && !payload.aiIllustrationPath.isNullOrBlank()) {
            return payload
        }

        val existingBoard = payload.visualBoard
        val hasDialogue = existingBoard?.dialogueLines?.size?.let { it >= 2 } == true
        val hasContrast = existingBoard?.contrastPairs?.size?.let { it >= 2 } == true
        val hasSpatialRows = existingBoard?.rows?.count { it.spatialPose != null }?.let { it >= 2 } == true
        val hasRows = existingBoard?.rows?.size?.let { it >= 2 } == true

        val candidates = buildList {
            existingBoard?.format?.let { add(it) }
            preferredFormat?.let { if (it !in this) add(it) }
            when (cardKind) {
                LearnCardKind.DIALOGUE -> {
                    add(LearnVisualFormat.DIALOGUE_SCENE)
                    add(LearnVisualFormat.EXPRESSION_WAYS)
                }
                LearnCardKind.CONTRAST -> {
                    add(LearnVisualFormat.NATURAL_CONTRAST)
                    add(LearnVisualFormat.COMPARISON_TABLE)
                }
                LearnCardKind.VOCABULARY -> {
                    add(LearnVisualFormat.PREPOSITION_DIAGRAM)
                    add(LearnVisualFormat.MIND_MAP)
                    add(LearnVisualFormat.ILLUSTRATED_VOCAB)
                    add(LearnVisualFormat.THEMATIC_SCHEME)
                }
                LearnCardKind.EXPRESSION -> {
                    add(LearnVisualFormat.EXPRESSION_WAYS)
                    add(LearnVisualFormat.INFOGRAPHIC)
                    add(LearnVisualFormat.GRAMMAR_BOARD)
                    add(LearnVisualFormat.THEMATIC_SCHEME)
                }
                LearnCardKind.TIP, LearnCardKind.VIDEO -> {
                    add(LearnVisualFormat.INFOGRAPHIC)
                    add(LearnVisualFormat.GRAMMAR_BOARD)
                    add(LearnVisualFormat.EXPRESSION_WAYS)
                }
                LearnCardKind.CHALLENGE -> Unit
            }
            add(LearnVisualFormat.INFOGRAPHIC)
            add(LearnVisualFormat.THEMATIC_SCHEME)
            add(LearnVisualFormat.EXPRESSION_WAYS)
            add(LearnVisualFormat.GRAMMAR_BOARD)
        }.distinct()

        fun isFormatDataValid(format: LearnVisualFormat): Boolean = when (format) {
            LearnVisualFormat.DIALOGUE_SCENE -> hasDialogue
            LearnVisualFormat.NATURAL_CONTRAST, LearnVisualFormat.COMPARISON_TABLE -> hasContrast || hasRows
            LearnVisualFormat.PREPOSITION_DIAGRAM -> hasSpatialRows
            LearnVisualFormat.AI_ILLUSTRATION -> !payload.aiIllustrationPath.isNullOrBlank()
            else -> hasRows || hasContrast || hasDialogue || payload.targetPhrase.isNotBlank()
        }

        val chosenFormat = candidates.firstOrNull { it != previousFormat && isFormatDataValid(it) }
            ?: candidates.firstOrNull { isFormatDataValid(it) }
            ?: if (previousFormat != LearnVisualFormat.INFOGRAPHIC) {
                LearnVisualFormat.INFOGRAPHIC
            } else {
                LearnVisualFormat.THEMATIC_SCHEME
            }

        if (chosenFormat == LearnVisualFormat.AI_ILLUSTRATION && !payload.aiIllustrationPath.isNullOrBlank()) {
            return payload.copy(mediaType = LearnMediaType.AI_ILLUSTRATION)
        }

        val palette = choosePaletteForFormat(chosenFormat, cardIndex)
        val normalizedBoard = ensureMinimumBoardData(
            existing = existingBoard,
            format = chosenFormat,
            palette = palette,
            payload = payload
        )

        return payload.copy(
            mediaType = LearnMediaType.VISUAL_BOARD,
            visualBoard = normalizedBoard
        )
    }

    private fun choosePaletteForFormat(
        format: LearnVisualFormat,
        cardIndex: Int
    ): LearnEditorialPalette = when (format) {
        LearnVisualFormat.NATURAL_CONTRAST -> LearnEditorialPalette.CRISP_LIGHT
        LearnVisualFormat.DIALOGUE_SCENE -> LearnEditorialPalette.EDITORIAL_DARK
        LearnVisualFormat.PREPOSITION_DIAGRAM -> LearnEditorialPalette.WARM_CREAM
        LearnVisualFormat.MIND_MAP -> LearnEditorialPalette.OCEAN_MIND
        LearnVisualFormat.THEMATIC_SCHEME -> LearnEditorialPalette.LILAC_SCHEME
        LearnVisualFormat.COMPARISON_TABLE -> LearnEditorialPalette.FLAGS_COMPARE
        else -> paletteRotation[cardIndex % paletteRotation.size]
    }

    private fun ensureMinimumBoardData(
        existing: LearnVisualBoardData?,
        format: LearnVisualFormat,
        palette: LearnEditorialPalette,
        payload: LearnCardPayload
    ): LearnVisualBoardData {
        val baseRows = existing?.rows.orEmpty().ifEmpty {
            buildList {
                if (payload.targetPhrase.isNotBlank()) {
                    add(
                        LearnVocabRow(
                            term = payload.targetPhrase,
                            meaning = payload.nativeTranslation,
                            phoneticForNative = payload.phoneticForNative,
                            ipa = payload.ipa
                        )
                    )
                }
                if (payload.exampleTarget.isNotBlank()) {
                    add(
                        LearnVocabRow(
                            term = payload.exampleTarget,
                            meaning = payload.exampleTranslation,
                            phoneticForNative = payload.examplePhonetic
                        )
                    )
                }
            }
        }

        val defaultBadge = when (format) {
            LearnVisualFormat.DIALOGUE_SCENE -> "DIÁLOGO EM CENA"
            LearnVisualFormat.NATURAL_CONTRAST -> "NATURAL × LITERAL"
            LearnVisualFormat.COMPARISON_TABLE -> "COMPARATIVO"
            LearnVisualFormat.PREPOSITION_DIAGRAM -> "MAPA ESPACIAL"
            LearnVisualFormat.MIND_MAP -> "MAPA MENTAL"
            LearnVisualFormat.EXPRESSION_WAYS -> "JEITOS NATURAIS"
            LearnVisualFormat.THEMATIC_SCHEME -> "ESQUEMA TEMÁTICO"
            LearnVisualFormat.GRAMMAR_BOARD -> "ESTRUTURA PRÁTICA"
            LearnVisualFormat.ILLUSTRATED_VOCAB -> "VOCABULÁRIO VISUAL"
            LearnVisualFormat.INFOGRAPHIC -> "GUIA RÁPIDO"
            LearnVisualFormat.AI_ILLUSTRATION -> "CENA ILUSTRADA"
        }

        return LearnVisualBoardData(
            format = format,
            palette = palette,
            badgeLabel = existing?.badgeLabel?.ifBlank { defaultBadge } ?: defaultBadge,
            boardTitle = existing?.boardTitle?.ifBlank { payload.headline } ?: payload.headline,
            boardSubtitle = existing?.boardSubtitle.orEmpty(),
            centralConcept = existing?.centralConcept?.ifBlank { payload.targetPhrase } ?: payload.targetPhrase,
            dialogueLines = existing?.dialogueLines.orEmpty(),
            contrastPairs = existing?.contrastPairs.orEmpty(),
            rows = baseRows
        )
    }
}
