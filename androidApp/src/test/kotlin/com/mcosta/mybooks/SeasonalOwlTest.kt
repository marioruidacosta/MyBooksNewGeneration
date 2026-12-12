package com.mcosta.mybooks

import com.mcosta.mybooks.domain.Occasion
import com.mcosta.mybooks.ui.components.owlFace
import com.mcosta.mybooks.ui.components.readingOwl
import org.junit.Assert.assertEquals
import org.junit.Test

class SeasonalOwlTest {
    @Test
    fun eachOccasionDressesTheOwlItsOwnWay() {
        assertEquals(
            listOf("OwlFaceChristmas", "OwlFaceThreeKings", "OwlFaceCarnival", "OwlFaceEaster", "OwlFaceWinter",
                "OwlFaceSpring", "OwlFaceSummer", "OwlFaceAutumn", "OwlFaceNewYear", "OwlFaceFreedomDay", "OwlFaceWorkersDay",
                "OwlFaceCorpusChristi", "OwlFacePortugalDay", "OwlFaceAssumption", "OwlFaceRepublicDay", "OwlFaceAllSaints",
                "OwlFaceRestorationDay", "OwlFaceImmaculateConception"),
            Occasion.entries.map { it.owlFace.name },
        )
    }

    @Test
    fun signInsOwlKeepsItsBookInEverySeason() {
        assertEquals(
            listOf("OwlReadingChristmas", "OwlReadingThreeKings", "OwlReadingCarnival", "OwlReadingEaster", "OwlReadingWinter",
                "OwlReadingSpring", "OwlReadingSummer", "OwlReadingAutumn", "OwlReadingNewYear", "OwlReadingFreedomDay",
                "OwlReadingWorkersDay", "OwlReadingCorpusChristi", "OwlReadingPortugalDay", "OwlReadingAssumption",
                "OwlReadingRepublicDay", "OwlReadingAllSaints", "OwlReadingRestorationDay", "OwlReadingImmaculateConception"),
            Occasion.entries.map { it.readingOwl.name },
        )
    }
}
