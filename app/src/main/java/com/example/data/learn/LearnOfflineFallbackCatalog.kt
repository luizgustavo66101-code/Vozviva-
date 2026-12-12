package com.example.data.learn

import java.net.URLEncoder

object LearnOfflineFallbackCatalog {

    fun buildStarterEdition(
        nativeLanguage: String,
        targetLanguage: String,
        level: LearnLevel,
        nowMs: Long = System.currentTimeMillis()
    ): List<LearnFeedItem> {
        val pairKey = buildLearnLanguagePairKey(nativeLanguage, targetLanguage)
        val dayKey = LearnEditionSlot.formatDayKey(nowMs)
        val slot = LearnEditionSlot.currentSlot(nowMs).let {
            if (it == LearnEditionSlot.OVERNIGHT) LearnEditionSlot.EVENING else it
        }
        val slotKey = "offline_starter_${pairKey}_${level.code}"
        val targetBase = targetLanguage.trim().lowercase().substringBefore('-')

        val rawCards: List<Pair<LearnCardKind, LearnCardPayload>> = when (targetBase) {
            "de" -> buildGermanStarter()
            "es" -> buildSpanishStarter()
            "fr" -> buildFrenchStarter()
            "it" -> buildItalianStarter()
            else -> buildEnglishStarter()
        }

        val routed = LearnVisualRouter.routeEditionPayloads(
            rawCards = rawCards,
            blueprint = LearnBlueprint.DIALOGUE_AND_CONTRAST
        )

        return routed.mapIndexed { index, (kind, payload) ->
            LearnFeedItem(
                id = 0L,
                nativeLanguage = nativeLanguage,
                targetLanguage = targetLanguage,
                languagePairKey = pairKey,
                cefrLevel = level,
                editionDayKey = dayKey,
                editionSlot = slot,
                editionSlotKey = slotKey,
                topicId = "offline_starter_$targetBase",
                blueprintId = LearnBlueprint.DIALOGUE_AND_CONTRAST.id,
                cardKind = kind,
                orderInEdition = index,
                payload = payload,
                isSaved = false,
                createdAt = nowMs - ((routed.size - index) * 60_000L)
            )
        }
    }

    private fun buildEnglishStarter(): List<Pair<LearnCardKind, LearnCardPayload>> = listOf(
        LearnCardKind.DIALOGUE to LearnCardPayload(
            headline = "Como recusar um convite com educação",
            targetPhrase = "I'd love to, but I'm swamped right now.",
            phoneticForNative = "Aid lâv tchu, bât aim suômpt rait náu.",
            ipa = "/aɪd lʌv tuː, bʌt aɪm swɑːmpt raɪt naʊ/",
            nativeTranslation = "Eu adoraria, mas estou atolado de trabalho agora.",
            exampleTarget = "I'd love to join for lunch, but I'm swamped.",
            examplePhonetic = "Aid lâv tchu djóin fór lântch, bât aim suômpt.",
            exampleTranslation = "Eu adoraria ir almoçar, mas estou atolado.",
            pronunciationTip = "Atenção ao som de 'swamped': o 'a' soa arredondado e aberto, e o '-ed' final tem som de /t/ suave.",
            culturalNote = "Nativos quase sempre começam validando o convite ('I'd love to') antes de dar o motivo.",
            mediaType = LearnMediaType.VISUAL_BOARD,
            visualBoard = LearnVisualBoardData(
                format = LearnVisualFormat.DIALOGUE_SCENE,
                palette = LearnEditorialPalette.EDITORIAL_DARK,
                badgeLabel = "DIÁLOGO EM CENA",
                boardTitle = "Recusando um convite de última hora",
                dialogueLines = listOf(
                    LearnDialogueLine(
                        speaker = "Colega",
                        isUser = false,
                        targetText = "Hey, do you want to grab some coffee?",
                        phoneticForNative = "Rei, du iú uant tchu grab sam cófi?",
                        ipa = "/heɪ, duː juː wɑːnt tuː ɡræb sʌm ˈkɔːfi/",
                        nativeTranslation = "Ei, quer tomar um café?"
                    ),
                    LearnDialogueLine(
                        speaker = "Você",
                        isUser = true,
                        targetText = "I'd love to, but I'm swamped right now.",
                        phoneticForNative = "Aid lâv tchu, bât aim suômpt rait náu.",
                        ipa = "/aɪd lʌv tuː, bʌt aɪm swɑːmpt raɪt naʊ/",
                        nativeTranslation = "Eu adoraria, mas estou atolado agora."
                    ),
                    LearnDialogueLine(
                        speaker = "Colega",
                        isUser = false,
                        targetText = "No worries! Maybe another time.",
                        phoneticForNative = "Nô uâriz! Meibi anóder táim.",
                        ipa = "/noʊ ˈwɜːriz! ˈmeɪbi əˈnʌðər taɪm/",
                        nativeTranslation = "Sem problemas! Talvez outra hora."
                    ),
                    LearnDialogueLine(
                        speaker = "Você",
                        isUser = true,
                        targetText = "Definitely! Let's aim for next week.",
                        phoneticForNative = "Définitli! Lets eim fór nekst uík.",
                        ipa = "/ˈdefɪnətli! lets eɪm fɔːr nekst wiːk/",
                        nativeTranslation = "Com certeza! Vamos marcar para semana que vem."
                    )
                )
            )
        ),
        LearnCardKind.CONTRAST to LearnCardPayload(
            headline = "Evite soar grosseiro ao dizer 'não'",
            targetPhrase = "I'll pass on this one.",
            phoneticForNative = "Ail pés on dis uân.",
            ipa = "/aɪl pæs ɑːn ðɪs wʌn/",
            nativeTranslation = "Vou deixar passar dessa vez / Passo essa.",
            exampleTarget = "Thanks for the offer, but I'll pass on this one.",
            examplePhonetic = "Thênks fór di ófer, bât ail pés on dis uân.",
            exampleTranslation = "Obrigado pela oferta, mas dispenso essa.",
            pronunciationTip = "O 'th' em 'thanks' é pronunciado com a língua entre os dentes, gerando um som soprado leve.",
            mediaType = LearnMediaType.VISUAL_BOARD,
            visualBoard = LearnVisualBoardData(
                format = LearnVisualFormat.NATURAL_CONTRAST,
                palette = LearnEditorialPalette.CRISP_LIGHT,
                badgeLabel = "NATURAL × LITERAL",
                boardTitle = "Tradução literal vs. Como nativos falam",
                contrastPairs = listOf(
                    LearnContrastPair(
                        avoidLiteral = "I don't want this.",
                        avoidNote = "Soa duro demais",
                        naturalText = "I'll pass on this one.",
                        phoneticForNative = "Ail pés on dis uân",
                        ipa = "/aɪl pæs ɑːn ðɪs wʌn/",
                        nativeMeaning = "Vou passar essa"
                    ),
                    LearnContrastPair(
                        avoidLiteral = "No, I can't.",
                        avoidNote = "Falta cortesia",
                        naturalText = "Maybe some other time.",
                        phoneticForNative = "Meibi sam óder táim",
                        ipa = "/ˈmeɪbi sʌm ˈʌðər taɪm/",
                        nativeMeaning = "Quem sabe outra hora"
                    ),
                    LearnContrastPair(
                        avoidLiteral = "I will not eat that.",
                        avoidNote = "Inadequado à mesa",
                        naturalText = "I'm keeping it simple today.",
                        phoneticForNative = "Aim kípin it símpol tudei",
                        ipa = "/aɪm ˈkiːpɪŋ ɪt ˈsɪmpəl təˈdeɪ/",
                        nativeMeaning = "Hoje vou ficar no básico"
                    ),
                    LearnContrastPair(
                        avoidLiteral = "No thanks, I hate it.",
                        avoidNote = "Ofensivo",
                        naturalText = "That's very kind, but I'm good.",
                        phoneticForNative = "Déts véri kaind, bât aim gûd",
                        ipa = "/ðæts ˈveri kaɪnd, bʌt aɪm ɡʊd/",
                        nativeMeaning = "Muito gentil, mas estou ótimo assim"
                    )
                )
            )
        ),
        LearnCardKind.VOCABULARY to LearnCardPayload(
            headline = "Preposições de lugar que salvam no dia a dia",
            targetPhrase = "The café is right next to the station.",
            phoneticForNative = "Dê kafêi iz rait nekst tchu dê stêishon.",
            ipa = "/ðə kæˈfeɪ ɪz raɪt nekst tuː ðə ˈsteɪʃən/",
            nativeTranslation = "O café fica bem ao lado da estação.",
            pronunciationTip = "Junte 'next to' em um único sopro suave: 'nekst-tchu'.",
            mediaType = LearnMediaType.VISUAL_BOARD,
            visualBoard = LearnVisualBoardData(
                format = LearnVisualFormat.PREPOSITION_DIAGRAM,
                palette = LearnEditorialPalette.WARM_CREAM,
                badgeLabel = "MAPA ESPACIAL",
                boardTitle = "Onde está? Preposições visuais",
                rows = listOf(
                    LearnVocabRow("in", "dentro de", "in", "/ɪn/", SpatialPose.IN),
                    LearnVocabRow("on", "sobre / encostado em", "ón", "/ɑːn/", SpatialPose.ON),
                    LearnVocabRow("next to", "ao lado de", "nekst tchu", "/nekst tuː/", SpatialPose.NEXT_TO),
                    LearnVocabRow("between", "entre dois pontos", "bituín", "/bɪˈtwiːn/", SpatialPose.BETWEEN)
                )
            )
        ),
        LearnCardKind.VIDEO to LearnCardPayload(
            headline = "Treino de ritmo: como recusar sem culpa",
            targetPhrase = "I appreciate the thought, but I can't.",
            phoneticForNative = "Ai apríchiet dê thót, bât ai ként.",
            ipa = "/aɪ əˈpriːʃieɪt ðə θɔːt, bʌt aɪ kænt/",
            nativeTranslation = "Agradeço a intenção, mas não posso.",
            exampleTarget = "I appreciate the thought, but I'll have to pass.",
            examplePhonetic = "Ai apríchiet dê thót, bât ail rév tchu pés.",
            exampleTranslation = "Agradeço a lembrança, mas vou ter que recusar.",
            mediaType = LearnMediaType.YOUTUBE_VIDEO,
            mediaSearchQuery = "how to pronounce offer and appreciate English pronunciation",
            video = buildYouTubeSearchFallbackVideo(
                query = "how to pronounce offer English pronunciation",
                title = "How to pronounce offer & polite refusals",
                channelLabel = "Busca oficial de pronúncia • YouTube"
            )
        ),
        LearnCardKind.CHALLENGE to LearnCardPayload(
            headline = "Teste seu tato social",
            targetPhrase = "Thanks, but I'll pass.",
            phoneticForNative = "Thênks, bât ail pés.",
            ipa = "/θæŋks, bʌt aɪl pæs/",
            nativeTranslation = "Obrigado, mas passo.",
            culturalNote = "O 'th' inicial em 'thanks' deve ser soprado sem encostar a língua no céu da boca.",
            mediaType = LearnMediaType.NONE,
            quiz = LearnQuizData(
                question = "Um colega oferece mais um café, mas você já tomou o suficiente. Qual resposta soa mais natural?",
                options = listOf(
                    "I don't want your coffee.",
                    "That's very kind, but I'm good!",
                    "No, I will not drink that."
                ),
                correctIndex = 1,
                explanation = "\"That's very kind, but I'm good!\" recusa com leveza e gratidão, exatamente como um nativo."
            )
        )
    )

    private fun buildSpanishStarter(): List<Pair<LearnCardKind, LearnCardPayload>> = listOf(
        LearnCardKind.DIALOGUE to LearnCardPayload(
            headline = "Pedir um café e combinar um encontro leve",
            targetPhrase = "Me encantaría, pero hoy ando a mil.",
            phoneticForNative = "Mê encantaría, pêro ói ando a mil.",
            ipa = "/me eŋkantaˈɾi.a, ˈpeɾo ˈoj ˈando a mil/",
            nativeTranslation = "Eu adoraria, mas hoje estou na correria.",
            pronunciationTip = "O 'r' simples em 'pero' vibra uma única vez na ponta da língua.",
            mediaType = LearnMediaType.VISUAL_BOARD,
            visualBoard = LearnVisualBoardData(
                format = LearnVisualFormat.DIALOGUE_SCENE,
                palette = LearnEditorialPalette.EDITORIAL_DARK,
                badgeLabel = "DIÁLOGO EM CENA",
                boardTitle = "Convite espontâneo em espanhol",
                dialogueLines = listOf(
                    LearnDialogueLine("Amigo", false, "¿Nos tomamos un café luego?", "Nos tomâmos un kafê luêgo?", "/nos toˈmamos uŋ kaˈfe ˈlweɣo/", "Tomamos um café depois?"),
                    LearnDialogueLine("Você", true, "Me encantaría, pero hoy ando a mil.", "Mê encantaría, pêro ói ando a mil.", "/me eŋkantaˈɾi.a, ˈpeɾo ˈoj ˈando a mil/", "Eu adoraria, mas hoje estou na correria."),
                    LearnDialogueLine("Amigo", false, "¡Sin problema! Lo dejamos para otro día.", "Sin problêma! Lo dêrrâmos para ótro día.", "/sim pɾoˈβlema! lo deˈxamos ˈpaɾa ˈotɾo ˈdi.a/", "Sem problemas! Deixamos para outro dia."),
                    LearnDialogueLine("Você", true, "¡Trato hecho! Te escribo mañana.", "Tráto êtcho! Tê escríbo manhána.", "/ˈtɾato ˈetʃo! te esˈkɾiβo maˈɲana/", "Combinado! Te escrevo amanhã.")
                )
            )
        ),
        LearnCardKind.CONTRAST to LearnCardPayload(
            headline = "Evite o 'portunhol' ao recusar com educação",
            targetPhrase = "Esta vez paso, ¡pero gracias!",
            phoneticForNative = "Ésta vês pásso, pêro grácias!",
            ipa = "/ˈesta βes ˈpaso, ˈpeɾo ˈɡɾasjas/",
            nativeTranslation = "Dessa vez passo, mas obrigado!",
            mediaType = LearnMediaType.VISUAL_BOARD,
            visualBoard = LearnVisualBoardData(
                format = LearnVisualFormat.NATURAL_CONTRAST,
                palette = LearnEditorialPalette.CRISP_LIGHT,
                badgeLabel = "NATURAL × LITERAL",
                boardTitle = "Portunhol vs. Espanhol natural",
                contrastPairs = listOf(
                    LearnContrastPair("No quiero eso.", "Seco demais", "Esta vez paso, ¡gracias!", "Ésta vês pásso, grácias!", "/ˈesta βes ˈpaso ˈɡɾasjas/", "Dessa vez passo, obrigado!"),
                    LearnContrastPair("Estoy sin tiempo.", "Tradução literal", "Ando un poco liado hoy.", "Ando un pôco liádo ói.", "/ˈando um ˈpoko ˈljaðo oj/", "Estou meio enrolado hoje."),
                    LearnContrastPair("Vamos marcar.", "Portunhol", "Quedamos la semana que viene.", "Kêdâmos la semâna kê viêne.", "/keˈðamos la seˈmana ke ˈβjene/", "Marcamos semana que vem.")
                )
            )
        ),
        LearnCardKind.CHALLENGE to LearnCardPayload(
            headline = "Desafio rápido de espanhol real",
            targetPhrase = "¡Trato hecho!",
            phoneticForNative = "Tráto êtcho!",
            ipa = "/ˈtɾato ˈetʃo/",
            nativeTranslation = "Fechado! / Combinado!",
            mediaType = LearnMediaType.NONE,
            quiz = LearnQuizData(
                question = "Como fechar um combinado de forma super natural em espanhol?",
                options = listOf("¡Trato hecho!", "Está cerrado el negocio.", "Yo combino contigo."),
                correctIndex = 0,
                explanation = "\"¡Trato hecho!\" é a expressão natural usada por nativos para dizer \"Combinado! / Fechado!\"."
            )
        )
    )

    private fun buildGermanStarter(): List<Pair<LearnCardKind, LearnCardPayload>> = listOf(
        LearnCardKind.DIALOGUE to LearnCardPayload(
            headline = "Recusar um convite com simpatia em alemão",
            targetPhrase = "Ich würde gern, aber ich stecke gerade voll in Arbeit.",
            phoneticForNative = "Írr vürde guérn, áber írr shtéke guêráde fól in Árbait.",
            ipa = "/ɪç ˈvʏʁdə ɡɛʁn, ˈaːbɐ ɪç ˈʃtɛkə ɡəˈʁaːdə fɔl ɪn ˈaʁbaɪt/",
            nativeTranslation = "Eu gostaria muito, mas estou atolado de trabalho agora.",
            pronunciationTip = "O 'ch' em 'ich' é suave, feito com o ar passando pelo meio do céu da boca.",
            mediaType = LearnMediaType.VISUAL_BOARD,
            visualBoard = LearnVisualBoardData(
                format = LearnVisualFormat.DIALOGUE_SCENE,
                palette = LearnEditorialPalette.EDITORIAL_DARK,
                badgeLabel = "DIÁLOGO EM CENA",
                boardTitle = "Convite rápido em alemão",
                dialogueLines = listOf(
                    LearnDialogueLine("Kollege", false, "Hast du kurz Zeit für einen Kaffee?", "Rást du kúrts tsáit für áinen Káfê?", "/hast duː kʊʁts tsaɪt fyːɐ̯ ˈaɪnən ˈkafe/", "Tem um tempinho para um café?"),
                    LearnDialogueLine("Você", true, "Gern, aber ich bin gerade total im Stress.", "Guérn, áber írr bin guêráde totál im Shtréss.", "/ɡɛʁn, ˈaːbɐ ɪç bɪn ɡəˈʁaːdə toˈtaːl ɪm ʃtʁɛs/", "Adoraria, mas estou na maior correria agora."),
                    LearnDialogueLine("Kollege", false, "Kein Problem! Ein anderes Mal.", "Káin Problêm! Áin ánderes Mál.", "/kaɪn pʁoˈbleːm! aɪn ˈandəʁəs maːl/", "Sem problemas! Outra hora."),
                    LearnDialogueLine("Você", true, "Auf jeden Fall! Nächste Woche klappt es.", "Áuf iêden Fál! Nérste Vórre klápt es.", "/aʊf ˈjeːdn̩ fal! ˈnɛːçstə ˈvɔxə klapt ɛs/", "Com certeza! Semana que vem dá certo.")
                )
            )
        ),
        LearnCardKind.CONTRAST to LearnCardPayload(
            headline = "Alemão direto sem parecer ríspido",
            targetPhrase = "Danke, aber für heute reicht es mir.",
            phoneticForNative = "Dânke, áber für hóite ráirrt es mír.",
            ipa = "/ˈdaŋkə, ˈaːbɐ fyːɐ̯ ˈhɔʏtə ʁaɪçt ɛs miːɐ̯/",
            nativeTranslation = "Obrigado, mas por hoje já deu para mim.",
            mediaType = LearnMediaType.VISUAL_BOARD,
            visualBoard = LearnVisualBoardData(
                format = LearnVisualFormat.NATURAL_CONTRAST,
                palette = LearnEditorialPalette.CRISP_LIGHT,
                badgeLabel = "NATURAL × LITERAL",
                boardTitle = "Literal vs. Alemão natural",
                contrastPairs = listOf(
                    LearnContrastPair("Ich will nicht.", "Ríspido", "Nein danke, ich bin versorgt.", "Náin dânke, írr bin ferzórgt.", "/naɪn ˈdaŋkə, ɪç bɪn fɛɐ̯ˈzɔʁkt/", "Não obrigado, já estou bem servido."),
                    LearnContrastPair("Ich habe keine Zeit.", "Seco", "Es passt mir heute leider nicht.", "Es pásst mír hóite láider nírrt.", "/ɛs past miːɐ̯ ˈhɔʏtə ˈlaɪdɐ nɪçt/", "Infelizmente hoje não dá para mim.")
                )
            )
        ),
        LearnCardKind.CHALLENGE to LearnCardPayload(
            headline = "Desafio de tato em alemão",
            targetPhrase = "Auf jeden Fall!",
            phoneticForNative = "Áuf iêden Fál!",
            ipa = "/aʊf ˈjeːdn̩ fal/",
            nativeTranslation = "Com certeza!",
            mediaType = LearnMediaType.NONE,
            quiz = LearnQuizData(
                question = "Qual resposta confirma com entusiasmo que vocês vão remarcar na semana que vem?",
                options = listOf("Auf jeden Fall!", "Ich will nicht.", "Kein Geld."),
                correctIndex = 0,
                explanation = "\"Auf jeden Fall!\" significa \"Com toda certeza!\" e é extremamente natural no alemão falado."
            )
        )
    )

    private fun buildFrenchStarter(): List<Pair<LearnCardKind, LearnCardPayload>> = listOf(
        LearnCardKind.DIALOGUE to LearnCardPayload(
            headline = "Recusar um convite com elegância em francês",
            targetPhrase = "Avec plaisir, mais je suis débordé en ce moment.",
            phoneticForNative = "Avék plêzír, mê jê suí debordê ân sê momân.",
            ipa = "/avɛk pleziʁ, mɛ ʒə sɥi debɔʁde ɑ̃ sə mɔmɑ̃/",
            nativeTranslation = "Com prazer, mas estou sobrecarregado no momento.",
            pronunciationTip = "O 'en' em 'en ce moment' é nasal aberto (ân), sem pronunciar o 't' final.",
            mediaType = LearnMediaType.VISUAL_BOARD,
            visualBoard = LearnVisualBoardData(
                format = LearnVisualFormat.DIALOGUE_SCENE,
                palette = LearnEditorialPalette.EDITORIAL_DARK,
                badgeLabel = "DIÁLOGO EM CENA",
                boardTitle = "Um convite para café em francês",
                dialogueLines = listOf(
                    LearnDialogueLine("Collègue", false, "Tu veux prendre un café tout à l'heure ?", "Tü vô prândr ân kafê tut a lêr?", "/ty vø pʁɑ̃dʁ œ̃ kafe tut a lœʁ/", "Quer tomar um café daqui a pouco?"),
                    LearnDialogueLine("Você", true, "J'aurais adoré, mais je suis sous l'eau.", "Jôrê adorê, mê jê suí su lô.", "/ʒɔʁɛ adɔʁe, mɛ ʒə sɥi su lo/", "Eu teria adorado, mas estou atolado."),
                    LearnDialogueLine("Collègue", false, "Pas de souci ! On remet ça bientôt.", "Pá dê sussí! Ôn remê sá biântô.", "/pa də susi! ɔ̃ ʁəmɛ sa bjɛ̃to/", "Sem problemas! Remarcamos em breve."),
                    LearnDialogueLine("Você", true, "Carrément ! La semaine prochaine.", "Karremân! La semên prochên.", "/kaʁemɑ̃! la səmɛn pʁɔʃɛn/", "Com certeza! Semana que vem.")
                )
            )
        ),
        LearnCardKind.CONTRAST to LearnCardPayload(
            headline = "Francês falado de verdade (não de apostila)",
            targetPhrase = "Je suis sous l'eau.",
            phoneticForNative = "Jê suí su lô.",
            ipa = "/ʒə sɥi su lo/",
            nativeTranslation = "Estou atolado de trabalho (lit. debaixo d'água).",
            mediaType = LearnMediaType.VISUAL_BOARD,
            visualBoard = LearnVisualBoardData(
                format = LearnVisualFormat.NATURAL_CONTRAST,
                palette = LearnEditorialPalette.CRISP_LIGHT,
                badgeLabel = "NATURAL × LITERAL",
                boardTitle = "Livro didático vs. Francês natural",
                contrastPairs = listOf(
                    LearnContrastPair("Je ne veux pas.", "Rude", "C'est gentil, mais ça ira.", "Sê jântí, mê sá irá.", "/sɛ ʒɑ̃ti, mɛ sa iʁa/", "Muito gentil, mas estou bem assim."),
                    LearnContrastPair("Je suis très occupé.", "Formal", "Je suis sous l'eau aujourd'hui.", "Jê suí su lô ôjurdüí.", "/ʒə sɥi su lo oʒuʁdɥi/", "Estou atolado hoje.")
                )
            )
        ),
        LearnCardKind.CHALLENGE to LearnCardPayload(
            headline = "Desafio de francês cotidiano",
            targetPhrase = "Pas de souci !",
            phoneticForNative = "Pá dê sussí!",
            ipa = "/pa də susi/",
            nativeTranslation = "Sem problemas!",
            mediaType = LearnMediaType.NONE,
            quiz = LearnQuizData(
                question = "Qual expressão idiomática significa 'estou atolado de trabalho' em francês?",
                options = listOf("Je suis sous l'eau.", "Je mange de l'eau.", "J'ai un chat."),
                correctIndex = 0,
                explanation = "\"Être sous l'eau\" (estar debaixo d'água) é a forma mais natural de dizer que está atolado."
            )
        )
    )

    private fun buildItalianStarter(): List<Pair<LearnCardKind, LearnCardPayload>> = listOf(
        LearnCardKind.DIALOGUE to LearnCardPayload(
            headline = "Remarcar um café com calor humano em italiano",
            targetPhrase = "Volentieri, ma oggi sono pieno di cose da fare.",
            phoneticForNative = "Volentiêri, má ódji sôno piêno di cóze dá fáre.",
            ipa = "/volenˈtjɛːri, ma ˈɔddʒi ˈsoːno ˈpjɛːno di ˈkɔːze da ˈfaːre/",
            nativeTranslation = "Com prazer, mas hoje estou cheio de coisas para fazer.",
            pronunciationTip = "O 'gg' em 'oggi' tem som forte de 'dj' (ódji).",
            mediaType = LearnMediaType.VISUAL_BOARD,
            visualBoard = LearnVisualBoardData(
                format = LearnVisualFormat.DIALOGUE_SCENE,
                palette = LearnEditorialPalette.EDITORIAL_DARK,
                badgeLabel = "DIÁLOGO EM CENA",
                boardTitle = "Pausa para o café em italiano",
                dialogueLines = listOf(
                    LearnDialogueLine("Collega", false, "Ci prendiamo un caffè al volo?", "Tchi prendiâmo un kaffê al vôlo?", "/tʃi prenˈdjaːmo uŋ kafˈfɛ al ˈvoːlo/", "Vamos tomar um café rapidinho?"),
                    LearnDialogueLine("Você", true, "Mi piacerebbe, ma oggi sono incasinato.", "Mi piatchêrêbbe, má ódji sôno inkazináto.", "/mi pjatʃeˈrɛbbe, ma ˈɔddʒi ˈsoːno iŋkaziˈnaːto/", "Eu adoraria, mas hoje estou enroladíssimo."),
                    LearnDialogueLine("Collega", false, "Tranquillo! Facciamo un'altra volta.", "Trankuílo! Fatchâmo un'áltra vólta.", "/traŋˈkwillo! fatˈtʃaːmo uˈnaltra ˈvɔlta/", "Tranquilo! Fazemos outra vez."),
                    LearnDialogueLine("Você", true, "Assolutamente! Ti scrivo domani.", "Assolutamênte! Ti scrívo domâni.", "/assolutamenˈte! ti ˈskriːvo doˈmaːni/", "Com certeza! Te escrevo amanhã.")
                )
            )
        ),
        LearnCardKind.CONTRAST to LearnCardPayload(
            headline = "Italiano natural em vez de tradução dura",
            targetPhrase = "Facciamo un'altra volta!",
            phoneticForNative = "Fatchâmo un'áltra vólta!",
            ipa = "/fatˈtʃaːmo uˈnaltra ˈvɔlta/",
            nativeTranslation = "Deixamos para outra vez!",
            mediaType = LearnMediaType.VISUAL_BOARD,
            visualBoard = LearnVisualBoardData(
                format = LearnVisualFormat.NATURAL_CONTRAST,
                palette = LearnEditorialPalette.CRISP_LIGHT,
                badgeLabel = "NATURAL × LITERAL",
                boardTitle = "Literal vs. Italiano real",
                contrastPairs = listOf(
                    LearnContrastPair("Non voglio.", "Duro demais", "Grazie, ma per oggi passo.", "Grátsie, má pêr ódji pásso.", "/ˈɡrattsje, ma per ˈɔddʒi ˈpasso/", "Obrigado, mas hoje passo."),
                    LearnContrastPair("Un caffè veloce.", "Básico", "Un caffè al volo.", "Un kaffê al vôlo.", "/uŋ kafˈfɛ al ˈvoːlo/", "Um café rapidinho.")
                )
            )
        ),
        LearnCardKind.CHALLENGE to LearnCardPayload(
            headline = "Desafio de italiano do dia a dia",
            targetPhrase = "Un caffè al volo",
            phoneticForNative = "Un kaffê al vôlo",
            ipa = "/uŋ kafˈfɛ al ˈvoːlo/",
            nativeTranslation = "Um café rapidinho",
            mediaType = LearnMediaType.NONE,
            quiz = LearnQuizData(
                question = "O que um italiano quer dizer ao propor 'un caffè al volo'?",
                options = listOf("Um café rapidinho, na correria", "Um café dentro do avião", "Um café gelado"),
                correctIndex = 0,
                explanation = "\"Al volo\" (no voo) significa algo feito rapidinho entre um compromisso e outro."
            )
        )
    )

    fun buildYouTubeSearchFallbackVideo(
        query: String,
        title: String,
        channelLabel: String = "YouTube • Busca oficial de pronúncia"
    ): LearnVideoMeta {
        val encoded = try {
            URLEncoder.encode(query.trim(), "UTF-8")
        } catch (_: Throwable) {
            query.trim().replace(" ", "+")
        }
        return LearnVideoMeta(
            videoId = null,
            title = title,
            channelTitle = channelLabel,
            thumbnailUrl = "",
            watchUrl = "https://www.youtube.com/results?search_query=$encoded",
            durationLabel = "",
            isSearchFallback = true
        )
    }
}
