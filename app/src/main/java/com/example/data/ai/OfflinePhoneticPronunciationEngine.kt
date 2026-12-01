package com.example.data.ai

import android.os.Build

/**
 * Pure Kotlin + Android ICU offline phonetic transliteration engine.
 * Guarantees that every translation can receive a readable Brazilian-Portuguese
 * phonetic approximation immediately without internet or AI availability.
 */
object OfflinePhoneticPronunciationEngine {

    private val wordRegex = Regex("[\\p{L}\\p{M}'’]+|[^\\p{L}\\p{M}'’\\s]+|\\s+")

    fun generate(
        translatedText: String,
        targetLanguageCode: String
    ): String {
        val clean = translatedText.trim()
        if (clean.isEmpty()) return ""

        val baseLang = targetLanguageCode.substringBefore('-').lowercase()
        val hasNonLatin = clean.any { ch -> ch.code > 0x024F }

        val preparedText = if (hasNonLatin) {
            romanizeNonLatinOffline(clean)
        } else {
            clean
        }

        return when (baseLang) {
            "en" -> phoneticizeEnglish(preparedText)
            "es" -> phoneticizeSpanish(preparedText)
            "fr" -> phoneticizeFrench(preparedText)
            "it" -> phoneticizeItalian(preparedText)
            "de" -> phoneticizeGerman(preparedText)
            "pt" -> preparedText.lowercase()
            else -> adaptRomanizedToPortuguese(preparedText)
        }.replace(Regex("\\s+"), " ").trim()
    }

    private fun phoneticizeEnglish(text: String): String {
        val sb = StringBuilder()
        wordRegex.findAll(text).forEach { match ->
            val token = match.value
            if (token.isBlank() || !token.any { it.isLetter() }) {
                sb.append(token)
            } else {
                sb.append(englishWordToPortuguese(token))
            }
        }
        return sb.toString()
    }

    private fun englishWordToPortuguese(rawWord: String): String {
        val normalized = rawWord.lowercase().replace('’', '\'')
        englishDictionary[normalized]?.let { return it }

        // Handle simple possessives or plurals built from known base words
        if (normalized.endsWith("'s") && normalized.length > 2) {
            val base = normalized.dropLast(2)
            englishDictionary[base]?.let { return "${it}s" }
        }
        if (normalized.endsWith("s") && normalized.length > 3 && !normalized.endsWith("ss")) {
            val base = normalized.dropLast(1)
            englishDictionary[base]?.let { return "${it}s" }
        }

        // Rule-based phonetic breakdown for unknown English words
        var w = normalized.replace("'", "")
        if (w.isEmpty()) return ""

        if (w.startsWith("kn")) w = "n" + w.drop(2)
        if (w.startsWith("wr")) w = "r" + w.drop(2)
        if (w.startsWith("wh")) w = "u" + w.drop(2)
        if (w.startsWith("ps")) w = "s" + w.drop(2)
        if (w.endsWith("mb") && w.length > 3) w = w.dropLast(1)

        // Suffixes first
        val suffixReplacements = listOf(
            "tion" to "-shon",
            "sion" to "-jon",
            "ture" to "-tchur",
            "cious" to "-shâs",
            "tious" to "-shâs",
            "ight" to "ait",
            "ough" to "ou",
            "augh" to "ó",
            "able" to "-ei-bol",
            "ible" to "-i-bol",
            "ment" to "-ment",
            "ness" to "-nes",
            "less" to "-les",
            "ful" to "-ful",
            "ing" to "-in",
            "ed" to "d",
            "ly" to "-li",
            "er" to "-er",
            "or" to "-or"
        )
        var suffixOut = ""
        for ((suf, rep) in suffixReplacements) {
            if (w.length >= suf.length + 1 && w.endsWith(suf)) {
                w = w.dropLast(suf.length)
                suffixOut = rep
                break
            }
        }

        // Magic-e long vowel pattern at end of stem when no suffix was stripped
        if (suffixOut.isEmpty() && w.length >= 4 && w.endsWith("e") && !w.endsWith("ee")) {
            val beforeE = w[w.length - 2]
            val vowelBefore = w[w.length - 3]
            if (beforeE !in "aeiou" && vowelBefore in "aiou") {
                val mappedVowel = when (vowelBefore) {
                    'a' -> "ei"
                    'i' -> "ai"
                    'o' -> "ou"
                    'u' -> "iú"
                    else -> vowelBefore.toString()
                }
                w = w.dropLast(3) + mappedVowel + beforeE
            } else if (w.length > 3) {
                w = w.dropLast(1)
            }
        }

        val stem = StringBuilder()
        var i = 0
        while (i < w.length) {
            val rem = w.substring(i)
            when {
                rem.startsWith("igh") -> { stem.append("ai"); i += 3 }
                rem.startsWith("sh") -> { stem.append("sh"); i += 2 }
                rem.startsWith("ch") -> { stem.append("tch"); i += 2 }
                rem.startsWith("ph") -> { stem.append("f"); i += 2 }
                rem.startsWith("th") -> { stem.append("th"); i += 2 }
                rem.startsWith("qu") -> { stem.append("ku"); i += 2 }
                rem.startsWith("ee") || rem.startsWith("ea") -> { stem.append("í"); i += 2 }
                rem.startsWith("oo") -> { stem.append("u"); i += 2 }
                rem.startsWith("ai") || rem.startsWith("ay") -> { stem.append("ei"); i += 2 }
                rem.startsWith("oa") || rem.startsWith("ow") -> { stem.append("ou"); i += 2 }
                rem.startsWith("ou") -> { stem.append("áu"); i += 2 }
                rem.startsWith("oi") || rem.startsWith("oy") -> { stem.append("ói"); i += 2 }
                rem.startsWith("au") || rem.startsWith("aw") -> { stem.append("ó"); i += 2 }
                rem.startsWith("ce") || rem.startsWith("ci") || rem.startsWith("cy") -> {
                    stem.append("s").append(if (rem[1] == 'y') 'i' else rem[1]); i += 2
                }
                rem.startsWith("ge") || rem.startsWith("gi") -> {
                    stem.append("dj").append(rem[1]); i += 2
                }
                rem[0] == 'h' -> { stem.append("r"); i += 1 }
                rem[0] == 'j' -> { stem.append("dj"); i += 1 }
                rem[0] == 'c' -> { stem.append("k"); i += 1 }
                rem[0] == 'w' -> { stem.append("u"); i += 1 }
                rem[0] == 'y' -> { stem.append("i"); i += 1 }
                else -> { stem.append(rem[0]); i += 1 }
            }
        }

        val combined = stem.toString() + suffixOut
        return combined.trim('-').replace("--", "-")
    }

    private fun phoneticizeSpanish(text: String): String {
        return text.lowercase()
            .replace("que", "ke")
            .replace("qui", "ki")
            .replace("ll", "lh")
            .replace("ñ", "nh")
            .replace("ch", "tch")
            .replace(Regex("\\bh"), "")
            .replace(Regex("j([aeiouáéíóú])"), "rr$1")
            .replace(Regex("g([eiéí])"), "rr$1")
            .replace("z", "s")
            .replace(Regex("c([eiéí])"), "s$1")
            .replace(Regex("\\bv"), "b")
    }

    private fun phoneticizeFrench(text: String): String {
        val words = wordRegex.findAll(text.lowercase()).joinToString("") { match ->
            var w = match.value
            if (!w.any { it.isLetter() }) {
                w
            } else {
                w = w
                    .replace("eaux", "ô")
                    .replace("eau", "ô")
                    .replace("au", "ô")
                    .replace("ou", "u")
                    .replace("oi", "uá")
                    .replace("ch", "sh")
                    .replace("qu", "k")
                    .replace("gn", "nh")
                    .replace("ph", "f")
                    .replace("ç", "s")
                    .replace(Regex("\\bh"), "")
                if (w.length > 2 && w.last() in listOf('s', 't', 'd', 'p', 'x', 'z', 'e')) {
                    w = w.dropLast(1)
                }
                w
            }
        }
        return words
    }

    private fun phoneticizeItalian(text: String): String {
        return text.lowercase()
            .replace("ch", "k")
            .replace("gh", "gu")
            .replace("h", "")
            .replace("sci", "shi")
            .replace("sce", "she")
            .replace(Regex("gli([aeiouáéíóú])"), "lh$1")
            .replace("gli", "lhi")
            .replace("gn", "nh")
            .replace(Regex("ci([aouáóú])"), "tch$1")
            .replace(Regex("c([eiéí])"), "tch$1")
            .replace(Regex("g([eiéí])"), "dj$1")
            .replace("qu", "ku")
    }

    private fun phoneticizeGerman(text: String): String {
        val sb = StringBuilder()
        wordRegex.findAll(text.lowercase()).forEach { match ->
            var w = match.value
            if (!w.any { it.isLetter() }) {
                sb.append(w)
            } else {
                if (w.startsWith("sp")) w = "shp" + w.drop(2)
                if (w.startsWith("st")) w = "sht" + w.drop(2)
                w = w
                    .replace("sch", "sh")
                    .replace("tsch", "tch")
                    .replace("äu", "ói")
                    .replace("eu", "ói")
                    .replace("ei", "ai")
                    .replace("ie", "í")
                    .replace("au", "áu")
                    .replace("ch", "rr")
                    .replace("ü", "i")
                    .replace("ö", "ê")
                    .replace("ä", "é")
                    .replace("ß", "ss")
                    .replace("v", "f")
                    .replace("w", "v")
                    .replace("j", "i")
                    .replace("z", "ts")
                sb.append(w)
            }
        }
        return sb.toString()
    }

    private fun romanizeNonLatinOffline(text: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val transliterator = android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII")
                val result = transliterator.transliterate(text).trim()
                if (result.isNotBlank() && result.any { it in 'a'..'z' || it in 'A'..'Z' }) {
                    return result
                }
            } catch (_: Throwable) {
                // Fall back to pure-Kotlin tables below (e.g. older API or Robolectric host ICU gaps)
            }
        }

        val sb = StringBuilder()
        for (ch in text) {
            sb.append(basicTransliterationMap[ch] ?: ch)
        }
        return sb.toString()
    }

    private fun adaptRomanizedToPortuguese(text: String): String {
        return text.lowercase()
            .replace("sh", "sh")
            .replace("ch", "tch")
            .replace("th", "t")
            .replace("kh", "rr")
            .replace("zh", "j")
            .replace("j", "dj")
            .replace("w", "u")
            .replace("y", "i")
    }

    private val englishDictionary: Map<String, String> = mapOf(
        "i" to "ai", "i'm" to "aim", "im" to "aim", "i'll" to "ail", "i've" to "aiv", "i'd" to "aid",
        "you" to "iú", "you're" to "iúr", "you'll" to "iúl", "you've" to "iúv",
        "he" to "rí", "he's" to "ríz", "she" to "shí", "she's" to "shíz",
        "it" to "it", "it's" to "its", "we" to "uí", "we're" to "uír", "they" to "dei", "they're" to "deir",
        "my" to "mai", "your" to "iór", "his" to "ríz", "her" to "râr", "our" to "áu-er", "their" to "dér",
        "this" to "dís", "that" to "dét", "that's" to "déts", "these" to "díiz", "those" to "dôuz",
        "here" to "rír", "there" to "dér", "there's" to "dérz", "where" to "uér", "where's" to "uérz",
        "when" to "uén", "what" to "uót", "what's" to "uóts", "who" to "rú", "why" to "uái", "how" to "ráo",
        "am" to "ém", "is" to "iz", "isn't" to "í-zent", "are" to "ár", "aren't" to "árnt",
        "was" to "uóz", "were" to "uâr", "be" to "bí", "been" to "bín", "being" to "bí-in",
        "have" to "rév", "haven't" to "ré-vent", "has" to "réz", "had" to "réd",
        "do" to "dú", "don't" to "dount", "does" to "dâz", "doesn't" to "dâ-zent", "did" to "díd", "didn't" to "dí-dent",
        "can" to "kén", "can't" to "ként", "cannot" to "ké-nót", "could" to "kúd", "couldn't" to "kú-dent",
        "would" to "úd", "wouldn't" to "ú-dent", "should" to "shúd", "shouldn't" to "shú-dent",
        "will" to "uíl", "won't" to "uôunt", "may" to "mei", "might" to "mait", "must" to "mâst",
        "the" to "dâ", "a" to "â", "an" to "én", "and" to "énd", "or" to "ór", "but" to "bât",
        "if" to "íf", "of" to "óv", "in" to "in", "on" to "on", "at" to "ét", "to" to "tu",
        "for" to "fór", "from" to "from", "with" to "uíf", "without" to "ui-dáut", "by" to "bai",
        "about" to "a-báut", "into" to "ín-tu", "over" to "ôu-ver", "under" to "ân-der", "after" to "éf-ter", "before" to "bi-fór",
        "because" to "bi-kóz", "very" to "vé-ri", "much" to "mâtch", "many" to "mé-ni",
        "more" to "mór", "most" to "môust", "some" to "sâm", "any" to "é-ni", "all" to "ól",
        "no" to "nou", "not" to "nót", "yes" to "iés", "ok" to "ou-kei", "okay" to "ou-kei",
        "please" to "plíz", "thank" to "thénk", "thanks" to "thénks", "welcome" to "uél-kam",
        "sorry" to "só-ri", "excuse" to "eks-kiúz", "pardon" to "pár-don",
        "hello" to "rê-lou", "hi" to "rai", "hey" to "rei", "good" to "gud", "great" to "greit",
        "morning" to "mór-nin", "afternoon" to "éf-ter-nún", "evening" to "ív-nin", "night" to "nait",
        "bye" to "bai", "goodbye" to "gud-bai", "well" to "uél", "fine" to "fain", "nice" to "nais",
        "vacation" to "vei-kei-shon", "holiday" to "ró-li-dei", "trip" to "trip", "travel" to "tré-vel",
        "passport" to "pass-port", "hotel" to "rou-tél", "reservation" to "re-zer-vei-shon",
        "airport" to "ér-port", "flight" to "flait", "ticket" to "tí-ket", "baggage" to "bé-guedj", "luggage" to "lâ-guedj",
        "taxi" to "ték-si", "bus" to "bâs", "train" to "trein", "subway" to "sâb-uei", "station" to "stei-shon",
        "street" to "strít", "avenue" to "é-ve-niú", "address" to "é-dres", "map" to "mép",
        "water" to "uó-ter", "coffee" to "kó-fi", "tea" to "tí", "beer" to "bíar", "wine" to "uain",
        "food" to "fúd", "breakfast" to "brék-fast", "lunch" to "lântch", "dinner" to "dí-ner",
        "menu" to "mé-niú", "restaurant" to "rés-to-rant", "table" to "tei-bol", "bill" to "bíl", "check" to "tchék",
        "bathroom" to "béf-rum", "restroom" to "rést-rum", "toilet" to "tói-let", "room" to "rum", "bed" to "bed", "key" to "kí",
        "wifi" to "uai-fai", "password" to "pass-uârd", "phone" to "foun", "help" to "rélp", "police" to "po-lís", "hospital" to "rós-pi-tal",
        "speak" to "spík", "talk" to "tók", "english" to "ín-glish", "portuguese" to "pór-tchu-guíz", "spanish" to "spé-nish",
        "slowly" to "slôu-li", "again" to "a-guén", "repeat" to "ri-pít", "understand" to "an-der-sténd",
        "know" to "nou", "think" to "thínk", "want" to "uónt", "need" to "níd", "like" to "laik", "love" to "lâv",
        "go" to "gou", "going" to "gôu-in", "come" to "kâm", "see" to "sí", "look" to "luk",
        "eat" to "ít", "eating" to "í-tin", "drink" to "drínk", "buy" to "bai", "pay" to "pei", "cost" to "kóst",
        "price" to "prais", "money" to "mâ-ni", "card" to "kárd", "cash" to "késh",
        "time" to "taim", "now" to "náu", "later" to "lei-ter", "today" to "tu-dei", "tomorrow" to "tu-mó-rou", "yesterday" to "iés-ter-dei",
        "week" to "uík", "weeks" to "uíks", "day" to "dei", "days" to "deiz", "month" to "mânth", "year" to "íar",
        "zero" to "zí-rou", "one" to "uân", "two" to "tu", "three" to "trí", "four" to "fór", "five" to "faiv",
        "six" to "siks", "seven" to "sé-ven", "eight" to "eit", "nine" to "nain", "ten" to "ten",
        "hundred" to "rân-dred", "thousand" to "tháu-zand",
        "right" to "rait", "left" to "left", "straight" to "streit", "near" to "níar", "far" to "fár",
        "open" to "ôu-pen", "closed" to "klôuzd", "work" to "uârk", "working" to "uâr-kin",
        "name" to "neim", "friend" to "frend", "family" to "fé-mi-li", "people" to "pí-pol",
        "thing" to "thín", "something" to "sâm-fin", "nothing" to "nâ-fin", "everything" to "év-ri-fin",
        "world" to "uârld", "brazil" to "bra-zíl", "city" to "sí-ti", "country" to "kân-tri",
        "book" to "búk", "house" to "ráuz", "home" to "roum", "car" to "kár", "take" to "teik", "make" to "meik", "get" to "guét", "give" to "guív"
    )

    private val basicTransliterationMap: Map<Char, String> = mapOf(
        // Cyrillic basic mapping
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "ie", 'ё' to "io",
        'ж' to "j", 'з' to "z", 'и' to "i", 'й' to "i", 'к' to "k", 'л' to "l", 'м' to "m",
        'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
        'ф' to "f", 'х' to "rr", 'ц' to "ts", 'ч' to "tch", 'ш' to "sh", 'щ' to "sh",
        'ъ' to "", 'ы' to "i", 'ь' to "", 'э' to "e", 'ю' to "iu", 'я' to "ia",
        'А' to "a", 'Б' to "b", 'В' to "v", 'Г' to "g", 'Д' to "d", 'Е' to "ie", 'Ё' to "io",
        'Ж' to "j", 'З' to "z", 'И' to "i", 'Й' to "i", 'К' to "k", 'Л' to "l", 'М' to "m",
        'Н' to "n", 'О' to "o", 'П' to "p", 'Р' to "r", 'С' to "s", 'Т' to "t", 'У' to "u",
        'Ф' to "f", 'Х' to "rr", 'Ц' to "ts", 'Ч' to "tch", 'Ш' to "sh", 'Щ' to "sh",
        'Ъ' to "", 'Ы' to "i", 'Ь' to "", 'Э' to "e", 'Ю' to "iu", 'Я' to "ia",
        // Hiragana common syllables
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'た' to "ta", 'ち' to "tchi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ra", 'ひ' to "ri", 'ふ' to "fu", 'へ' to "re", 'ほ' to "ro",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ia", 'ゆ' to "iu", 'よ' to "io",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "ua", 'を' to "o", 'ん' to "n",
        'が' to "ga", 'ぎ' to "gui", 'ぐ' to "gu", 'げ' to "gue", 'ご' to "go",
        'ざ' to "za", 'じ' to "dji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'で' to "de", 'ど' to "do",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po"
    )
}
