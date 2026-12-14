package com.example

import com.example.model.AppLanguage
import com.example.model.SearchCategory
import com.example.services.speech.ParsedVoiceIntent
import com.example.services.speech.SpeechPronunciationNormalizer
import com.example.services.speech.VoiceCommandParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandParserTest {

    @Test
    fun parsesConversationalNearbyRailwayStationPhrases() {
        val intent1 = VoiceCommandParser.parse("I would like to go near by railway station")
        assertEquals(
            ParsedVoiceIntent.FindNearbyCategory(SearchCategory.RAILWAY, autoPlanFirst = true),
            intent1
        )

        val intent2 = VoiceCommandParser.parse("give me near railway station")
        assertEquals(
            ParsedVoiceIntent.FindNearbyCategory(SearchCategory.RAILWAY, autoPlanFirst = false),
            intent2
        )

        val intent3 = VoiceCommandParser.parse("Hey RaahaSaathi please show me nearest railway station")
        assertEquals(
            ParsedVoiceIntent.FindNearbyCategory(SearchCategory.RAILWAY, autoPlanFirst = false),
            intent3
        )
    }

    @Test
    fun distinguishesNamedRailwayStationFromGenericNearbyCategory() {
        val intent = VoiceCommandParser.parse("I would like to go to Majestic Railway Station")
        assertEquals(
            ParsedVoiceIntent.SearchSpecificPlace(
                query = "Majestic Railway Station",
                wantsRouteImmediately = true
            ),
            intent
        )
    }

    @Test
    fun parsesOtherCategoriesAndHindiCommands() {
        assertEquals(
            ParsedVoiceIntent.FindNearbyCategory(SearchCategory.HOSPITAL, autoPlanFirst = true),
            VoiceCommandParser.parse("can you take me to nearby hospital please")
        )
        assertEquals(
            ParsedVoiceIntent.FindNearbyCategory(SearchCategory.BUS_STOP, autoPlanFirst = false),
            VoiceCommandParser.parse("show me bus stand near me")
        )
        assertEquals(
            ParsedVoiceIntent.FindNearbyCategory(SearchCategory.PHARMACY, autoPlanFirst = true),
            VoiceCommandParser.parse("I want to go to a medical store close by")
        )
        assertEquals(
            ParsedVoiceIntent.FindNearbyCategory(SearchCategory.METRO, autoPlanFirst = false),
            VoiceCommandParser.parse("find metro station near here")
        )
        assertEquals(
            ParsedVoiceIntent.FindNearbyCategory(SearchCategory.RAILWAY, autoPlanFirst = true),
            VoiceCommandParser.parse("नज़दीकी रेलवे स्टेशन ले चलो")
        )
        assertEquals(
            ParsedVoiceIntent.NavigateHome,
            VoiceCommandParser.parse("Hey RaahSaathi take me home")
        )
    }

    @Test
    fun extractsCleanDestinationPhrase() {
        assertEquals(
            "railway station",
            VoiceCommandParser.extractDestinationPhrase("I would like to go near by railway station")
        )
        assertEquals(
            "railway station",
            VoiceCommandParser.extractDestinationPhrase("give me near railway station")
        )
        assertEquals(
            "Indiranagar 100 Feet Road",
            VoiceCommandParser.extractDestinationPhrase("please give me directions to Indiranagar 100 Feet Road")
        )
    }

    @Test
    fun normalizesRaahaSaathiPronunciationInEnglishAndHindi() {
        val en = SpeechPronunciationNormalizer.normalizeForSpeech(
            "Welcome to RaahSaathi AI. GPS is ready.",
            AppLanguage.ENGLISH
        )
        assertEquals("Welcome to Raaha Saathi A. I. G. P. S. is ready.", en)

        val hi = SpeechPronunciationNormalizer.normalizeForSpeech(
            "RaahSaathi AI में आपका स्वागत है।",
            AppLanguage.HINDI
        )
        assertTrue(hi.contains("राहा साथी ए आई"))
    }
}
