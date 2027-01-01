package com.tarazara.app.catalog

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogOptionNameTest {
    @Test
    fun trimsAndCollapsesWhitespace() {
        assertEquals("لوازم اداری", normalizeCatalogOptionName("  لوازم   اداری  "))
    }

    @Test
    fun keepsInternalPersianCharacters() {
        assertEquals("مواد غذایی", normalizeCatalogOptionName("مواد غذایی"))
    }

    @Test
    fun blankOptionRemainsBlank() {
        assertEquals("", normalizeCatalogOptionName("   "))
    }
}
