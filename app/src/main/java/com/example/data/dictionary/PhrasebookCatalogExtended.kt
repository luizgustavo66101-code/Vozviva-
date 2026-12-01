package com.example.data.dictionary

import com.example.data.dictionary.PhrasebookCatalogCore.entry

internal object PhrasebookCatalogExtended {
    val entries: List<PhrasebookEntry> = listOf(
        // Transporte & Direções (76 - 95)
        entry("p076", 76, PhraseCategory.TRANSPORT, "Onde fica a estação de metrô?", "Where is the subway station?", "¿Dónde está la estación de metro?", "Où est la station de métro ?", "Dov'è la stazione della metro?", "Wo ist die U-Bahn-Station?"),
        entry("p077", 77, PhraseCategory.TRANSPORT, "Onde fica o ponto de ônibus?", "Where is the bus stop?", "¿Dónde está la parada de autobús?", "Où est l'arrêt de bus ?", "Dov'è la fermata dell'autobus?", "Wo ist die Bushaltestelle?"),
        entry("p078", 78, PhraseCategory.TRANSPORT, "Quanto custa a corrida até o centro?", "How much is a ride downtown?", "¿Cuánto cuesta ir al centro?", "Combien coûte la course jusqu'au centre ?", "Quanto costa la corsa fino al centro?", "Wie viel kostet die Fahrt ins Zentrum?"),
        entry("p079", 79, PhraseCategory.TRANSPORT, "Leve-me para este endereço, por favor.", "Take me to this address, please.", "Lléveme a esta dirección, por favor.", "Emmenez-moi à cette adresse, s'il vous plaît.", "Mi porti a questo indirizzo, per favore.", "Bringen Sie mich bitte zu dieser Adresse."),
        entry("p080", 80, PhraseCategory.TRANSPORT, "Estou indo para o aeroporto.", "I am going to the airport.", "Voy al aeropuerto.", "Je vais à l'aéroport.", "Sto andando all'aeroporto.", "Ich fahre zum Flughafen."),
        entry("p081", 81, PhraseCategory.TRANSPORT, "Qual é o portão de embarque?", "Which is the boarding gate?", "¿Cuál es la puerta de embarque?", "Quelle est la porte d'embarquement ?", "Qual è il gate d'imbarco?", "Welches ist das Flugsteig-Gate?"),
        entry("p082", 82, PhraseCategory.TRANSPORT, "Meu voo foi atrasado.", "My flight was delayed.", "Mi vuelo se retrasó.", "Mon vol a été retardé.", "Il mio volo è in ritardo.", "Mein Flug hat Verspätung."),
        entry("p083", 83, PhraseCategory.TRANSPORT, "Onde retiro minha bagagem?", "Where do I pick up my luggage?", "¿Dónde recojo mi equipaje?", "Où dois-je récupérer mes bagages ?", "Dove ritiro il mio bagaglio?", "Wo hole ich mein Gepäck ab?"),
        entry("p084", 84, PhraseCategory.TRANSPORT, "Um bilhete de ida e volta, por favor.", "A round-trip ticket, please.", "Un boleto de ida y vuelta, por favor.", "Un billet aller-retour, s'il vous plaît.", "Un biglietto di andata e ritorno, per favore.", "Eine Hin- und Rückfahrkarte, bitte."),
        entry("p085", 85, PhraseCategory.TRANSPORT, "A que horas sai o próximo trem?", "What time does the next train leave?", "¿A qué hora sale el próximo tren?", "À quelle heure part le prochain train ?", "A che ora parte il prossimo treno?", "Wann fährt der nächste Zug ab?"),
        entry("p086", 86, PhraseCategory.TRANSPORT, "Este ônibus vai para o centro?", "Does this bus go downtown?", "¿Este autobús va al centro?", "Ce bus va-t-il au centre-ville ?", "Questo autobus va in centro?", "Fährt dieser Bus ins Stadtzentrum?"),
        entry("p087", 87, PhraseCategory.TRANSPORT, "Pode parar aqui, por favor?", "Can you stop here, please?", "¿Puede parar aquí, por favor?", "Pouvez-vous vous arrêter ici ?", "Può fermarsi qui, per favore?", "Können Sie bitte hier anhalten?"),
        entry("p088", 88, PhraseCategory.TRANSPORT, "Fica longe a pé?", "Is it far to walk?", "¿Está lejos caminando?", "Est-ce loin à pied ?", "È lontano a piedi?", "Ist es weit zu Fuß?"),
        entry("p089", 89, PhraseCategory.TRANSPORT, "Vire à direita na próxima rua.", "Turn right at the next street.", "Gire a la derecha en la próxima calle.", "Tournez à droite à la prochaine rue.", "Giri a destra alla prossima strada.", "Biegen Sie in der nächsten Straße rechts ab."),
        entry("p090", 90, PhraseCategory.TRANSPORT, "Siga em frente.", "Go straight ahead.", "Siga todo recto.", "Allez tout droit.", "Vada sempre dritto.", "Gehen Sie geradeaus."),
        entry("p091", 91, PhraseCategory.TRANSPORT, "Fica à esquerda.", "It's on the left.", "Está a la izquierda.", "C'est sur la gauche.", "È sulla sinistra.", "Es ist auf der linken Seite."),
        entry("p092", 92, PhraseCategory.TRANSPORT, "Eu estou perdido.", "I am lost.", "Estoy perdido.", "Je suis perdu.", "Mi sono perso.", "Ich habe mich verlaufen."),
        entry("p093", 93, PhraseCategory.TRANSPORT, "Pode me mostrar no mapa?", "Can you show me on the map?", "¿Puede mostrarme en el mapa?", "Pouvez-vous me montrer sur la carte ?", "Può mostrarmelo sulla mappa?", "Können Sie es mir auf der Karte zeigen?"),
        entry("p094", 94, PhraseCategory.TRANSPORT, "Onde posso alugar um carro?", "Where can I rent a car?", "¿Dónde puedo alquilar un coche?", "Où puis-je louer une voiture ?", "Dove posso noleggiare un'auto?", "Wo kann ich ein Auto mieten?"),
        entry("p095", 95, PhraseCategory.TRANSPORT, "Qual é a próxima parada?", "What is the next stop?", "¿Cuál es la próxima parada?", "Quel est le prochain arrêt ?", "Qual è la prossima fermata?", "Was ist die nächste Haltestelle?"),

        // Hotel & Hospedagem (96 - 110)
        entry("p096", 96, PhraseCategory.HOTEL, "Eu tenho uma reserva.", "I have a reservation.", "Tengo una reserva.", "J'ai une réservation.", "Ho una prenotazione.", "Ich habe eine Reservierung."),
        entry("p097", 97, PhraseCategory.HOTEL, "Quero fazer o check-in, por favor.", "I would like to check in, please.", "Quiero hacer el check-in, por favor.", "Je voudrais faire l'enregistrement.", "Vorrei fare il check-in, per favore.", "Ich möchte bitte einchecken."),
        entry("p098", 98, PhraseCategory.HOTEL, "A que horas é o check-out?", "What time is check-out?", "¿A qué hora es el check-out?", "À quelle heure est le départ ?", "A che ora è il check-out?", "Wann ist Check-out?"),
        entry("p099", 99, PhraseCategory.HOTEL, "Vocês têm quartos disponíveis?", "Do you have rooms available?", "¿Tienen habitaciones disponibles?", "Avez-vous des chambres disponibles ?", "Avete camere disponibili?", "Haben Sie noch Zimmer frei?"),
        entry("p100", 100, PhraseCategory.HOTEL, "Qual é o número do meu quarto?", "What is my room number?", "¿Cuál es el número de mi habitación?", "Quel est le numéro de ma chambre ?", "Qual è il numero della mia camera?", "Welche Zimmernummer habe ich?"),
        entry("p101", 101, PhraseCategory.HOTEL, "A chave do quarto não está funcionando.", "The room key isn't working.", "La llave no funciona.", "La clé de la chambre ne fonctionne pas.", "La chiave della camera non funziona.", "Der Zimmerschlüssel funktioniert nicht."),
        entry("p102", 102, PhraseCategory.HOTEL, "Posso deixar minhas malas aqui?", "Can I leave my bags here?", "¿Puedo dejar mis maletas aquí?", "Puis-je laisser mes bagages ici ?", "Posso lasciare le valigie qui?", "Kann ich mein Gepäck hier lassen?"),
        entry("p103", 103, PhraseCategory.HOTEL, "Preciso de mais toalhas, por favor.", "I need more towels, please.", "Necesito más toallas, por favor.", "J'ai besoin de plus de serviettes.", "Ho bisogno di altri asciugamani.", "Ich brauche bitte mehr Handtücher."),
        entry("p104", 104, PhraseCategory.HOTEL, "O ar-condicionado não está funcionando.", "The air conditioning isn't working.", "El aire acondicionado no funciona.", "La climatisation ne fonctionne pas.", "L'aria condizionata non funziona.", "Die Klimaanlage funktioniert nicht."),
        entry("p105", 105, PhraseCategory.HOTEL, "A água quente não está saindo.", "There is no hot water.", "No hay agua caliente.", "Il n'y a pas d'eau chaude.", "Non c'è acqua calda.", "Es gibt kein warmes Wasser."),
        entry("p106", 106, PhraseCategory.HOTEL, "Posso ficar mais uma noite?", "Can I stay one more night?", "¿Puedo quedarme una noche más?", "Puis-je rester une nuit de plus ?", "Posso restare un'altra notte?", "Kann ich noch eine Nacht bleiben?"),
        entry("p107", 107, PhraseCategory.HOTEL, "Pode chamar um táxi para mim?", "Could you call a taxi for me?", "¿Puede pedir un taxi para mí?", "Pouvez-vous m'appeler un taxi ?", "Può chiamarmi un taxi?", "Könnten Sie mir ein Taxi rufen?"),
        entry("p108", 108, PhraseCategory.HOTEL, "Tem elevador?", "Is there an elevator?", "¿Hay ascensor?", "Y a-t-il un ascenseur ?", "C'è l'ascensore?", "Gibt es einen Aufzug?"),
        entry("p109", 109, PhraseCategory.HOTEL, "Onde fica a recepção?", "Where is the front desk?", "¿Dónde está la recepción?", "Où est la réception ?", "Dov'è la reception?", "Wo ist die Rezeption?"),
        entry("p110", 110, PhraseCategory.HOTEL, "Quero fazer o check-out agora.", "I would like to check out now.", "Quiero hacer el check-out ahora.", "Je voudrais partir maintenant.", "Vorrei fare il check-out ora.", "Ich möchte jetzt auschecken."),

        // Compras & Dinheiro (111 - 125)
        entry("p111", 111, PhraseCategory.SHOPPING, "Aceita cartão de crédito?", "Do you accept credit cards?", "¿Aceptan tarjeta de crédito?", "Acceptez-vous la carte bancaire ?", "Accettate carte di credito?", "Nehmen Sie Kreditkarten?"),
        entry("p112", 112, PhraseCategory.SHOPPING, "Posso pagar em dinheiro?", "Can I pay with cash?", "¿Puedo pagar en efectivo?", "Puis-je payer en espèces ?", "Posso pagare in contanti?", "Kann ich bar bezahlen?"),
        entry("p113", 113, PhraseCategory.SHOPPING, "Estou apenas olhando, obrigado.", "I'm just looking, thank you.", "Solo estoy mirando, gracias.", "Je regarde seulement, merci.", "Sto solo guardando, grazie.", "Ich schaue mich nur um, danke."),
        entry("p114", 114, PhraseCategory.SHOPPING, "Você tem um tamanho maior?", "Do you have a larger size?", "¿Tiene una talla más grande?", "Avez-vous une taille plus grande ?", "Ha una taglia più grande?", "Haben Sie das eine Nummer größer?"),
        entry("p115", 115, PhraseCategory.SHOPPING, "Você tem um tamanho menor?", "Do you have a smaller size?", "¿Tiene una talla más pequeña?", "Avez-vous une taille plus petite ?", "Ha una taglia più piccola?", "Haben Sie das eine Nummer kleiner?"),
        entry("p116", 116, PhraseCategory.SHOPPING, "Posso experimentar isto?", "Can I try this on?", "¿Puedo probarme esto?", "Puis-je essayer ceci ?", "Posso provare questo?", "Kann ich das anprobieren?"),
        entry("p117", 117, PhraseCategory.SHOPPING, "Onde fica o provador?", "Where is the fitting room?", "¿Dónde está el probador?", "Où est la cabine d'essayage ?", "Dov'è il camerino?", "Wo ist die Umkleidekabine?"),
        entry("p118", 118, PhraseCategory.SHOPPING, "Onde fica o caixa eletrônico?", "Where is the ATM?", "¿Dónde está el cajero automático?", "Où est le distributeur ?", "Dov'è il bancomat?", "Wo ist der Geldautomat?"),
        entry("p119", 119, PhraseCategory.SHOPPING, "Onde posso trocar dinheiro?", "Where can I exchange money?", "¿Dónde puedo cambiar dinero?", "Où puis-je changer de l'argent ?", "Dove posso cambiare i soldi?", "Wo kann ich Geld wechseln?"),
        entry("p120", 120, PhraseCategory.SHOPPING, "Pode me dar o recibo, por favor?", "Could I have the receipt, please?", "¿Me da el recibo, por favor?", "Puis-je avoir le reçu, s'il vous plaît ?", "Posso avere lo scontrino?", "Kann ich bitte die Quittung haben?"),
        entry("p121", 121, PhraseCategory.SHOPPING, "Você tem desconto?", "Do you offer a discount?", "¿Tienen algún descuento?", "Faites-vous une réduction ?", "C'è uno sconto?", "Gibt es einen Rabatt?"),
        entry("p122", 122, PhraseCategory.SHOPPING, "Isso está muito caro.", "That is too expensive.", "Eso está muy caro.", "C'est trop cher.", "È troppo caro.", "Das ist zu teuer."),
        entry("p123", 123, PhraseCategory.SHOPPING, "Vou levar este aqui.", "I'll take this one.", "Me llevo este.", "Je vais prendre celui-ci.", "Prendo questo.", "Ich nehme das hier."),
        entry("p124", 124, PhraseCategory.SHOPPING, "Preciso de uma sacola, por favor.", "I need a bag, please.", "Necesito una bolsa, por favor.", "J'ai besoin d'un sac, s'il vous plaît.", "Ho bisogno di un sacchetto.", "Ich brauche bitte eine Tüte."),
        entry("p125", 125, PhraseCategory.SHOPPING, "A que horas a loja fecha?", "What time does the store close?", "¿A qué hora cierra la tienda?", "À quelle heure ferme le magasin ?", "A che ora chiude il negozio?", "Wann schließt das Geschäft?"),

        // Saúde & Emergência (126 - 138)
        entry("p126", 126, PhraseCategory.HEALTH, "Chame uma ambulância!", "Call an ambulance!", "¡Llame a una ambulancia!", "Appelez une ambulance !", "Chiami un'ambulanza!", "Rufen Sie einen Krankenwagen!"),
        entry("p127", 127, PhraseCategory.HEALTH, "Chame a polícia!", "Call the police!", "¡Llame a la policía!", "Appelez la police !", "Chiami la polizia!", "Rufen Sie die Polizei!"),
        entry("p128", 128, PhraseCategory.HEALTH, "Onde fica o hospital mais próximo?", "Where is the nearest hospital?", "¿Dónde está el hospital más cercano?", "Où est l'hôpital le plus proche ?", "Dov'è l'ospedale più vicino?", "Wo ist das nächste Krankenhaus?"),
        entry("p129", 129, PhraseCategory.HEALTH, "Onde fica a farmácia?", "Where is the pharmacy?", "¿Dónde está la farmacia?", "Où est la pharmacie ?", "Dov'è la farmacia?", "Wo ist die Apotheke?"),
        entry("p130", 130, PhraseCategory.HEALTH, "Não estou me sentindo bem.", "I'm not feeling well.", "No me siento bien.", "Je ne me sens pas bien.", "Non mi sento bene.", "Ich fühle mich nicht wohl."),
        entry("p131", 131, PhraseCategory.HEALTH, "Estou com dor de cabeça.", "I have a headache.", "Tengo dolor de cabeza.", "J'ai mal à la tête.", "Ho mal di testa.", "Ich habe Kopfschmerzen."),
        entry("p132", 132, PhraseCategory.HEALTH, "Estou com febre.", "I have a fever.", "Tengo fiebre.", "J'ai de la fièvre.", "Ho la febbre.", "Ich habe Fieber."),
        entry("p133", 133, PhraseCategory.HEALTH, "Preciso de um médico.", "I need a doctor.", "Necesito un médico.", "J'ai besoin d'un médecin.", "Ho bisogno di un medico.", "Ich brauche einen Arzt."),
        entry("p134", 134, PhraseCategory.HEALTH, "Perdi meu passaporte.", "I lost my passport.", "Perdí mi pasaporte.", "J'ai perdu mon passeport.", "Ho perso il mio passaporto.", "Ich habe meinen Reisepass verloren."),
        entry("p135", 135, PhraseCategory.HEALTH, "Roubaram minha carteira.", "My wallet was stolen.", "Me robaron la cartera.", "On m'a volé mon portefeuille.", "Mi hanno rubato il portafoglio.", "Meine Brieftasche wurde gestohlen."),
        entry("p136", 136, PhraseCategory.HEALTH, "É uma emergência!", "It is an emergency!", "¡Es una emergencia!", "C'est une urgence !", "È un'emergenza!", "Es ist ein Notfall!"),
        entry("p137", 137, PhraseCategory.HEALTH, "Eu tenho seguro viagem.", "I have travel insurance.", "Tengo seguro de viaje.", "J'ai une assurance voyage.", "Ho un'assicurazione di viaggio.", "Ich habe eine Reiseversicherung."),
        entry("p138", 138, PhraseCategory.HEALTH, "Sou alérgico a este medicamento.", "I am allergic to this medicine.", "Soy alérgico a este medicamento.", "Je suis allergique à ce médicament.", "Sono allergico a questo medicinale.", "Ich bin allergisch gegen dieses Medikament."),

        // Dia a Dia & Trabalho (139 - 150)
        entry("p139", 139, PhraseCategory.DAILY, "Qual é o seu número de telefone?", "What is your phone number?", "¿Cuál es tu número de teléfono?", "Quel est votre numéro de téléphone ?", "Qual è il tuo numero di telefono?", "Wie lautet Ihre Telefonnummer?"),
        entry("p140", 140, PhraseCategory.DAILY, "Podemos manter contato?", "Can we stay in touch?", "¿Podemos mantener el contacto?", "Pouvons-nous rester en contact ?", "Possiamo restare in contatto?", "Können wir in Kontakt bleiben?"),
        entry("p141", 141, PhraseCategory.DAILY, "Vou te mandar uma mensagem.", "I will send you a message.", "Te enviaré un mensaje.", "Je vais vous envoyer un message.", "Ti manderò un messaggio.", "Ich schicke dir eine Nachricht."),
        entry("p142", 142, PhraseCategory.DAILY, "Tenho uma reunião agora.", "I have a meeting right now.", "Tengo una reunión ahora.", "J'ai une réunion maintenant.", "Ho una riunione adesso.", "Ich habe jetzt ein Meeting."),
        entry("p143", 143, PhraseCategory.DAILY, "Que dia é hoje?", "What day is today?", "¿Qué día es hoy?", "Quel jour sommes-nous ?", "Che giorno è oggi?", "Welcher Tag ist heute?"),
        entry("p144", 144, PhraseCategory.DAILY, "Hoje está um dia lindo!", "Today is a beautiful day!", "¡Hoy hace un día hermoso!", "Il fait très beau aujourd'hui !", "Oggi è una bellissima giornata!", "Heute ist ein wunderschöner Tag!"),
        entry("p145", 145, PhraseCategory.DAILY, "Vai chover mais tarde?", "Is it going to rain later?", "¿Va a llover más tarde?", "Va-t-il pleuvoir plus tard ?", "Pioverà più tardi?", "Wird es später regnen?"),
        entry("p146", 146, PhraseCategory.DAILY, "Está muito frio hoje.", "It is very cold today.", "Hace mucho frío hoy.", "Il fait très froid aujourd'hui.", "Fa molto freddo oggi.", "Heute ist es sehr kalt."),
        entry("p147", 147, PhraseCategory.DAILY, "Estou muito cansado.", "I am very tired.", "Estoy muy cansado.", "Je suis très fatigué.", "Sono molto stanco.", "Ich bin sehr müde."),
        entry("p148", 148, PhraseCategory.DAILY, "Estou com muita fome.", "I am very hungry.", "Tengo mucha hambre.", "J'ai très faim.", "Ho molta fame.", "Ich habe großen Hunger."),
        entry("p149", 149, PhraseCategory.DAILY, "Onde posso comprar um chip de celular?", "Where can I buy a SIM card?", "¿Dónde puedo comprar una tarjeta SIM?", "Où puis-je acheter une carte SIM ?", "Dove posso comprare una scheda SIM?", "Wo kann ich eine SIM-Karte kaufen?"),
        entry("p150", 150, PhraseCategory.DAILY, "Adorei visitar este lugar!", "I loved visiting this place!", "¡Me encantó visitar este lugar!", "J'ai adoré visiter cet endroit !", "Ho adorato visitare questo posto!", "Ich fand den Besuch hier großartig!")
    )
}
