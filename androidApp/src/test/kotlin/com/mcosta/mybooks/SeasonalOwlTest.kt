package com.mcosta.mybooks

import com.mcosta.mybooks.domain.Occasion
import com.mcosta.mybooks.ui.components.owlFace
import org.junit.Assert.assertEquals
import org.junit.Test

class SeasonalOwlTest {
    @Test
    fun eachOccasionDressesTheOwlItsOwnWay() {
        assertEquals(
            listOf("OwlFaceChristmas", "OwlFaceThreeKings", "OwlFaceCarnival", "OwlFaceEaster", "OwlFaceWinter",
                "OwlFaceSpring", "OwlFaceSummer", "OwlFaceAutumn"),
            Occasion.entries.map { it.owlFace.name },
        )
    }
}
