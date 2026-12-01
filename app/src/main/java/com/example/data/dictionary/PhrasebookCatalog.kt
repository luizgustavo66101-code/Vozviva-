package com.example.data.dictionary

object PhrasebookCatalog {
    val builtInLanguageCodes: Set<String> = setOf("pt", "en", "es", "fr", "it", "de")

    val allEntries: List<PhrasebookEntry> by lazy {
        (PhrasebookCatalogCore.entries + PhrasebookCatalogExtended.entries)
            .sortedBy { it.rank }
    }
}
