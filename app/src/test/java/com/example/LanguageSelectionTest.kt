package com.example

import com.example.data.model.AvailableLanguages
import org.junit.Assert.*
import org.junit.Test

class LanguageSelectionTest {

    @Test
    fun testAvailableLanguages_containsCompleteMlKitCatalogue() {
        val all = AvailableLanguages.list
        assertTrue("Deve conter mais de 50 idiomas suportados pelo Google ML Kit", all.size >= 50)
        
        // Verifica idiomas essenciais
        val pt = AvailableLanguages.find("pt")
        assertEquals("Português", pt.displayName)
        assertEquals("🇧🇷", pt.flagEmoji)
        assertTrue(pt.isPopular)

        val en = AvailableLanguages.find("en")
        assertEquals("Inglês", en.displayName)
        assertEquals("🇺🇸", en.flagEmoji)

        val es = AvailableLanguages.find("es")
        assertEquals("Espanhol", es.displayName)
    }

    @Test
    fun testLanguageSearch_matchesAccentInsensitiveAndCode() {
        val pt = AvailableLanguages.find("pt")
        assertTrue(pt.matchesQuery("portugues")) // sem acento
        assertTrue(pt.matchesQuery("Português")) // com acento
        assertTrue(pt.matchesQuery("pt")) // pelo código
        assertTrue(pt.matchesQuery("PT")) // pelo código maiúsculo

        val de = AvailableLanguages.find("de")
        assertTrue(de.matchesQuery("alemao"))
        assertTrue(de.matchesQuery("Deutsch"))
        assertTrue(de.matchesQuery("de"))
    }

    @Test
    fun testPopularLanguagesList() {
        val popular = AvailableLanguages.popularList
        assertTrue("Lista de populares não deve ser vazia", popular.isNotEmpty())
        assertTrue("Português deve ser popular", popular.any { it.baseCode == "pt" || it.code == "pt" })
        assertTrue("Inglês deve ser popular", popular.any { it.baseCode == "en" || it.code == "en" })
        assertTrue("Espanhol deve ser popular", popular.any { it.baseCode == "es" || it.code == "es" })
    }
}
