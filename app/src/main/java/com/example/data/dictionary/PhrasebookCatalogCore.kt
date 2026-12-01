package com.example.data.dictionary

internal object PhrasebookCatalogCore {
    fun entry(
        id: String,
        rank: Int,
        cat: PhraseCategory,
        pt: String,
        en: String,
        es: String,
        fr: String,
        it: String,
        de: String
    ) = PhrasebookEntry(
        id = id,
        rank = rank,
        category = cat,
        translations = mapOf(
            "pt" to pt,
            "en" to en,
            "es" to es,
            "fr" to fr,
            "it" to it,
            "de" to de
        )
    )

    val entries: List<PhrasebookEntry> = listOf(
        // TOP 1 - 20: Expressões mais usadas universalmente
        entry("p001", 1, PhraseCategory.GREETINGS, "Olá!", "Hello!", "¡Hola!", "Bonjour !", "Ciao!", "Hallo!"),
        entry("p002", 2, PhraseCategory.GREETINGS, "Bom dia!", "Good morning!", "¡Buenos días!", "Bonjour !", "Buongiorno!", "Guten Morgen!"),
        entry("p003", 3, PhraseCategory.GREETINGS, "Boa noite!", "Good evening!", "¡Buenas noches!", "Bonsoir !", "Buonasera!", "Guten Abend!"),
        entry("p004", 4, PhraseCategory.GREETINGS, "Tudo bem?", "How are you?", "¿Cómo estás?", "Comment allez-vous ?", "Come stai?", "Wie geht es Ihnen?"),
        entry("p005", 5, PhraseCategory.GREETINGS, "Por favor.", "Please.", "Por favor.", "S'il vous plaît.", "Per favore.", "Bitte."),
        entry("p006", 6, PhraseCategory.GREETINGS, "Muito obrigado.", "Thank you very much.", "Muchas gracias.", "Merci beaucoup.", "Grazie mille.", "Vielen Dank."),
        entry("p007", 7, PhraseCategory.GREETINGS, "De nada.", "You're welcome.", "De nada.", "De rien.", "Prego.", "Gern geschehen."),
        entry("p008", 8, PhraseCategory.GREETINGS, "Com licença.", "Excuse me.", "Con permiso.", "Excusez-moi.", "Mi scusi.", "Entschuldigung."),
        entry("p009", 9, PhraseCategory.GREETINGS, "Desculpe.", "I'm sorry.", "Lo siento.", "Je suis désolé.", "Mi dispiace.", "Es tut mir leid."),
        entry("p010", 10, PhraseCategory.COMMUNICATION, "Sim, com certeza.", "Yes, of course.", "Sí, por supuesto.", "Oui, bien sûr.", "Sì, certo.", "Ja, natürlich."),
        entry("p011", 11, PhraseCategory.COMMUNICATION, "Não, obrigado.", "No, thank you.", "No, gracias.", "Non, merci.", "No, grazie.", "Nein, danke."),
        entry("p012", 12, PhraseCategory.COMMUNICATION, "Eu não entendi.", "I didn't understand.", "No entendí.", "Je n'ai pas compris.", "Non ho capito.", "Ich habe nicht verstanden."),
        entry("p013", 13, PhraseCategory.COMMUNICATION, "Pode repetir, por favor?", "Could you repeat that, please?", "¿Puede repetir, por favor?", "Pouvez-vous répéter, s'il vous plaît ?", "Può ripetere, per favore?", "Können Sie das bitte wiederholen?"),
        entry("p014", 14, PhraseCategory.COMMUNICATION, "Fale mais devagar, por favor.", "Please speak more slowly.", "Hable más despacio, por favor.", "Parlez plus lentement, s'il vous plaît.", "Parli più lentamente, per favore.", "Bitte sprechen Sie langsamer."),
        entry("p015", 15, PhraseCategory.COMMUNICATION, "Você fala inglês?", "Do you speak English?", "¿Habla inglés?", "Parlez-vous anglais ?", "Parla inglese?", "Sprechen Sie Englisch?"),
        entry("p016", 16, PhraseCategory.TRANSPORT, "Onde fica o banheiro?", "Where is the bathroom?", "¿Dónde está el baño?", "Où sont les toilettes ?", "Dov'è il bagno?", "Wo ist die Toilette?"),
        entry("p017", 17, PhraseCategory.SHOPPING, "Quanto custa isto?", "How much does this cost?", "¿Cuánto cuesta esto?", "Combien coûte ceci ?", "Quanto costa questo?", "Wie viel kostet das?"),
        entry("p018", 18, PhraseCategory.RESTAURANT, "A conta, por favor.", "The check, please.", "La cuenta, por favor.", "L'addition, s'il vous plaît.", "Il conto, per favore.", "Die Rechnung, bitte."),
        entry("p019", 19, PhraseCategory.HEALTH, "Eu preciso de ajuda.", "I need help.", "Necesito ayuda.", "J'ai besoin d'aide.", "Ho bisogno di aiuto.", "Ich brauche Hilfe."),
        entry("p020", 20, PhraseCategory.GREETINGS, "Tchau, até logo!", "Bye, see you soon!", "¡Adiós, hasta pronto!", "Au revoir, à bientôt !", "Ciao, a presto!", "Tschüss, bis bald!"),

        // Saudações & Apresentação (21 - 36)
        entry("p021", 21, PhraseCategory.GREETINGS, "Boa tarde!", "Good afternoon!", "¡Buenas tardes!", "Bon après-midi !", "Buon pomeriggio!", "Guten Tag!"),
        entry("p022", 22, PhraseCategory.GREETINGS, "Prazer em conhecer você.", "Nice to meet you.", "Mucho gusto.", "Enchanté de vous rencontrer.", "Piacere di conoscerti.", "Schön, Sie kennenzulernen."),
        entry("p023", 23, PhraseCategory.GREETINGS, "Qual é o seu nome?", "What is your name?", "¿Cómo te llamas?", "Comment vous appelez-vous ?", "Come ti chiami?", "Wie heißen Sie?"),
        entry("p024", 24, PhraseCategory.GREETINGS, "Meu nome é...", "My name is...", "Me llamo...", "Je m'appelle...", "Mi chiamo...", "Ich heiße..."),
        entry("p025", 25, PhraseCategory.GREETINGS, "De onde você é?", "Where are you from?", "¿De dónde eres?", "D'où venez-vous ?", "Di dove sei?", "Woher kommen Sie?"),
        entry("p026", 26, PhraseCategory.GREETINGS, "Eu sou do Brasil.", "I am from Brazil.", "Soy de Brasil.", "Je viens du Brésil.", "Sono del Brasile.", "Ich komme aus Brasilien."),
        entry("p027", 27, PhraseCategory.GREETINGS, "Estou aqui de férias.", "I am here on vacation.", "Estoy aquí de vacaciones.", "Je suis ici en vacances.", "Sono qui in vacanza.", "Ich bin im Urlaub hier."),
        entry("p028", 28, PhraseCategory.GREETINGS, "Estou muito bem, obrigado.", "I'm doing great, thank you.", "Estoy muy bien, gracias.", "Je vais très bien, merci.", "Sto molto bene, grazie.", "Mir geht es sehr gut, danke."),
        entry("p029", 29, PhraseCategory.GREETINGS, "Tenha um ótimo dia!", "Have a great day!", "¡Que tengas un excelente día!", "Passez une excellente journée !", "Buona giornata!", "Ich wünsche Ihnen einen schönen Tag!"),
        entry("p030", 30, PhraseCategory.GREETINGS, "Até amanhã!", "See you tomorrow!", "¡Hasta mañana!", "À demain !", "A domani!", "Bis morgen!"),
        entry("p031", 31, PhraseCategory.GREETINGS, "Tudo bem, sem problemas.", "It's okay, no problem.", "Está bien, no hay problema.", "C'est bon, pas de problème.", "Va bene, nessun problema.", "Alles gut, kein Problem."),
        entry("p032", 32, PhraseCategory.GREETINGS, "Bem-vindo!", "Welcome!", "¡Bienvenido!", "Bienvenue !", "Benvenuto!", "Willkommen!"),
        entry("p033", 33, PhraseCategory.GREETINGS, "Parabéns!", "Congratulations!", "¡Felicidades!", "Félicitations !", "Congratulazioni!", "Herzlichen Glückwunsch!"),
        entry("p034", 34, PhraseCategory.GREETINGS, "Boa sorte!", "Good luck!", "¡Buena suerte!", "Bonne chance !", "Buona fortuna!", "Viel Glück!"),
        entry("p035", 35, PhraseCategory.GREETINGS, "Boa viagem!", "Have a safe trip!", "¡Buen viaje!", "Bon voyage !", "Buon viaggio!", "Gute Reise!"),
        entry("p036", 36, PhraseCategory.GREETINGS, "Saúde!", "Cheers!", "¡Salud!", "Santé !", "Salute!", "Prost!"),

        // Conversa & Ajuda (37 - 54)
        entry("p037", 37, PhraseCategory.COMMUNICATION, "Você fala português?", "Do you speak Portuguese?", "¿Habla portugués?", "Parlez-vous portugais ?", "Parla portoghese?", "Sprechen Sie Portugiesisch?"),
        entry("p038", 38, PhraseCategory.COMMUNICATION, "Eu falo só um pouco.", "I only speak a little.", "Hablo solo un poco.", "Je parle seulement un peu.", "Parlo solo un po'.", "Ich spreche nur ein bisschen."),
        entry("p039", 39, PhraseCategory.COMMUNICATION, "Como se diz isto?", "How do you say this?", "¿Cómo se dice esto?", "Comment dit-on cela ?", "Come si dice questo?", "Wie sagt man das?"),
        entry("p040", 40, PhraseCategory.COMMUNICATION, "O que isso significa?", "What does that mean?", "¿Qué significa eso?", "Qu'est-ce que cela signifie ?", "Cosa significa questo?", "Was bedeutet das?"),
        entry("p041", 41, PhraseCategory.COMMUNICATION, "Pode escrever aqui para mim?", "Can you write it down for me?", "¿Puede escribirlo aquí?", "Pouvez-vous l'écrire ici ?", "Può scriverlo qui per me?", "Können Sie das für mich aufschreiben?"),
        entry("p042", 42, PhraseCategory.COMMUNICATION, "Você pode me ajudar?", "Can you help me?", "¿Puede ayudarme?", "Pouvez-vous m'aider ?", "Può aiutarmi?", "Können Sie mir helfen?"),
        entry("p043", 43, PhraseCategory.COMMUNICATION, "Só um momento, por favor.", "Just a moment, please.", "Un momento, por favor.", "Un instant, s'il vous plaît.", "Un momento, per favore.", "Einen Moment, bitte."),
        entry("p044", 44, PhraseCategory.COMMUNICATION, "Eu concordo com você.", "I agree with you.", "Estoy de acuerdo contigo.", "Je suis d'accord avec vous.", "Sono d'accordo con te.", "Ich stimme Ihnen zu."),
        entry("p045", 45, PhraseCategory.COMMUNICATION, "Eu não tenho certeza.", "I'm not sure.", "No estoy seguro.", "Je ne suis pas sûr.", "Non ne sono sicuro.", "Ich bin mir nicht sicher."),
        entry("p046", 46, PhraseCategory.COMMUNICATION, "Eu não sei.", "I don't know.", "No lo sé.", "Je ne sais pas.", "Non lo so.", "Ich weiß es nicht."),
        entry("p047", 47, PhraseCategory.COMMUNICATION, "Que horas são agora?", "What time is it now?", "¿Qué hora es ahora?", "Quelle heure est-il ?", "Che ore sono adesso?", "Wie spät ist es jetzt?"),
        entry("p048", 48, PhraseCategory.COMMUNICATION, "Tem Wi-Fi gratuito aqui?", "Is there free Wi-Fi here?", "¿Hay Wi-Fi gratis aquí?", "Y a-t-il du Wi-Fi gratuit ici ?", "C'è il Wi-Fi gratuito qui?", "Gibt es hier kostenloses WLAN?"),
        entry("p049", 49, PhraseCategory.COMMUNICATION, "Qual é a senha do Wi-Fi?", "What is the Wi-Fi password?", "¿Cuál es la contraseña del Wi-Fi?", "Quel est le mot de passe du Wi-Fi ?", "Qual è la password del Wi-Fi?", "Wie lautet das WLAN-Passwort?"),
        entry("p050", 50, PhraseCategory.COMMUNICATION, "Meu celular está sem bateria.", "My phone is out of battery.", "Mi teléfono está sin batería.", "Mon téléphone n'a plus de batterie.", "Il mio telefono è scarico.", "Mein Handy hat keinen Akku mehr."),
        entry("p051", 51, PhraseCategory.COMMUNICATION, "Onde posso carregar meu celular?", "Where can I charge my phone?", "¿Dónde puedo cargar mi teléfono?", "Où puis-je charger mon téléphone ?", "Dove posso caricare il telefono?", "Wo kann ich mein Handy aufladen?"),
        entry("p052", 52, PhraseCategory.COMMUNICATION, "Posso tirar uma foto aqui?", "Can I take a photo here?", "¿Puedo tomar una foto aquí?", "Puis-je prendre une photo ici ?", "Posso fare una foto qui?", "Darf ich hier ein Foto machen?"),
        entry("p053", 53, PhraseCategory.COMMUNICATION, "Você pode tirar uma foto nossa?", "Could you take a photo of us?", "¿Puede tomarnos una foto?", "Pouvez-vous nous prendre en photo ?", "Può farci una foto?", "Könnten Sie ein Foto von uns machen?"),
        entry("p054", 54, PhraseCategory.COMMUNICATION, "Muito gentil da sua parte!", "That's very kind of you!", "¡Muy amable de su parte!", "C'est très gentil de votre part !", "Molto gentile da parte sua!", "Das ist sehr nett von Ihnen!"),

        // Restaurante & Café (55 - 75)
        entry("p055", 55, PhraseCategory.RESTAURANT, "Uma mesa para duas pessoas, por favor.", "A table for two, please.", "Una mesa para dos, por favor.", "Une table pour deux, s'il vous plaît.", "Un tavolo per due, per favore.", "Einen Tisch für zwei Personen, bitte."),
        entry("p056", 56, PhraseCategory.RESTAURANT, "Posso ver o cardápio, por favor?", "Can I see the menu, please?", "¿Puedo ver el menú, por favor?", "Puis-je voir la carte, s'il vous plaît ?", "Posso vedere il menu, per favore?", "Kann ich bitte die Speisekarte sehen?"),
        entry("p057", 57, PhraseCategory.RESTAURANT, "O que você recomenda?", "What do you recommend?", "¿Qué recomienda?", "Que recommandez-vous ?", "Cosa consiglia?", "Was empfehlen Sie?"),
        entry("p058", 58, PhraseCategory.RESTAURANT, "Eu gostaria de pedir isto.", "I would like to order this.", "Quisiera pedir esto.", "Je voudrais commander ceci.", "Vorrei ordinare questo.", "Ich möchte das gerne bestellen."),
        entry("p059", 59, PhraseCategory.RESTAURANT, "Um copo de água, por favor.", "A glass of water, please.", "Un vaso de agua, por favor.", "Un verre d'eau, s'il vous plaît.", "Un bicchiere d'acqua, per favore.", "Ein Glas Wasser, bitte."),
        entry("p060", 60, PhraseCategory.RESTAURANT, "Água sem gás, por favor.", "Still water, please.", "Agua sin gas, por favor.", "De l'eau plate, s'il vous plaît.", "Acqua naturale, per favore.", "Stilles Wasser, bitte."),
        entry("p061", 61, PhraseCategory.RESTAURANT, "Um café com leite, por favor.", "A coffee with milk, please.", "Un café con leche, por favor.", "Un café au lait, s'il vous plaît.", "Un caffellatte, per favore.", "Einen Kaffee mit Milch, bitte."),
        entry("p062", 62, PhraseCategory.RESTAURANT, "Sem açúcar, por favor.", "No sugar, please.", "Sin azúcar, por favor.", "Sans sucre, s'il vous plaît.", "Senza zucchero, per favore.", "Ohne Zucker, bitte."),
        entry("p063", 63, PhraseCategory.RESTAURANT, "Eu sou vegetariano.", "I am vegetarian.", "Soy vegetariano.", "Je suis végétarien.", "Sono vegetariano.", "Ich bin Vegetarier."),
        entry("p064", 64, PhraseCategory.RESTAURANT, "Eu tenho alergia a frutos do mar.", "I am allergic to seafood.", "Soy alérgico a los mariscos.", "Je suis allergique aux fruits de mer.", "Sono allergico ai frutti di mare.", "Ich bin allergisch gegen Meeresfrüchte."),
        entry("p065", 65, PhraseCategory.RESTAURANT, "Este prato tem nozes ou amendoim?", "Does this dish contain nuts?", "¿Este plato tiene frutos secos?", "Ce plat contient-il des noix ?", "Questo piatto contiene noci?", "Enthält dieses Gericht Nüsse?"),
        entry("p066", 66, PhraseCategory.RESTAURANT, "Sem pimenta, por favor.", "Not spicy, please.", "Sin picante, por favor.", "Pas épicé, s'il vous plaît.", "Non piccante, per favore.", "Bitte nicht scharf."),
        entry("p067", 67, PhraseCategory.RESTAURANT, "A comida está deliciosa!", "The food is delicious!", "¡La comida está deliciosa!", "Le repas est délicieux !", "Il cibo è delizioso!", "Das Essen ist köstlich!"),
        entry("p068", 68, PhraseCategory.RESTAURANT, "Podemos pedir mais pão?", "Could we have some more bread?", "¿Nos trae más pan, por favor?", "Pouvons-nous avoir un peu plus de pain ?", "Possiamo avere dell'altro pane?", "Könnten wir noch etwas Brot haben?"),
        entry("p069", 69, PhraseCategory.RESTAURANT, "É para viagem, por favor.", "To go, please.", "Para llevar, por favor.", "À emporter, s'il vous plaît.", "Da asporto, per favore.", "Zum Mitnehmen, bitte."),
        entry("p070", 70, PhraseCategory.RESTAURANT, "O serviço está incluído na conta?", "Is service included in the bill?", "¿El servicio está incluido?", "Le service est-il compris ?", "Il servizio è incluso nel conto?", "Ist das Trinkgeld inbegriffen?"),
        entry("p071", 71, PhraseCategory.RESTAURANT, "Podemos dividir a conta?", "Can we split the bill?", "¿Podemos dividir la cuenta?", "Pouvons-nous partager l'addition ?", "Possiamo dividere il conto?", "Können wir die Rechnung teilen?"),
        entry("p072", 72, PhraseCategory.RESTAURANT, "Tem opções sem glúten?", "Do you have gluten-free options?", "¿Tienen opciones sin gluten?", "Avez-vous des options sans gluten ?", "Avete opzioni senza glutine?", "Haben Sie glutenfreie Optionen?"),
        entry("p073", 73, PhraseCategory.RESTAURANT, "Uma cerveja gelada, por favor.", "A cold beer, please.", "Una cerveza fría, por favor.", "Une bière fraîche, s'il vous plaît.", "Una birra fresca, per favore.", "Ein kaltes Bier, bitte."),
        entry("p074", 74, PhraseCategory.RESTAURANT, "O café da manhã está incluso?", "Is breakfast included?", "¿Está incluido el desayuno?", "Le petit-déjeuner est-il inclus ?", "La colazione è inclusa?", "Ist das Frühstück inbegriffen?"),
        entry("p075", 75, PhraseCategory.RESTAURANT, "Estou satisfeito, obrigado.", "I'm full, thank you.", "Estoy satisfecho, gracias.", "Je suis rassasié, merci.", "Sono sazio, grazie.", "Ich bin satt, danke.")
    )
}
