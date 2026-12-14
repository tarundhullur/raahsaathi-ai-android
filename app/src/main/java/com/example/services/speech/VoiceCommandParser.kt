package com.example.services.speech

import com.example.model.AppLanguage
import com.example.model.SearchCategory

sealed interface ParsedVoiceIntent {
    data class SwitchLanguage(val language: AppLanguage) : ParsedVoiceIntent
    data object IncreaseVoiceSpeed : ParsedVoiceIntent
    data object DecreaseVoiceSpeed : ParsedVoiceIntent
    data object RepeatLast : ParsedVoiceIntent
    data object StartNavigation : ParsedVoiceIntent
    data object StopNavigation : ParsedVoiceIntent
    data object PauseNavigation : ParsedVoiceIntent
    data object ResumeNavigation : ParsedVoiceIntent
    data object PauseCamera : ParsedVoiceIntent
    data object ResumeCamera : ParsedVoiceIntent
    data object DescribeSurroundings : ParsedVoiceIntent
    data object ReportObstacle : ParsedVoiceIntent
    data object OpenEmergency : ParsedVoiceIntent
    data object OpenSettings : ParsedVoiceIntent
    data object WhereAmI : ParsedVoiceIntent
    data object NavigateHome : ParsedVoiceIntent
    data class FindNearbyCategory(
        val category: SearchCategory,
        val autoPlanFirst: Boolean
    ) : ParsedVoiceIntent
    data class SearchSpecificPlace(
        val query: String,
        val wantsRouteImmediately: Boolean
    ) : ParsedVoiceIntent
    data class ConversationalQuery(val rawText: String) : ParsedVoiceIntent
}

/**
 * Natural-language parser for English, Indian English, Hinglish, and Hindi voice/text instructions.
 * Accurately handles phrases such as:
 * - "I would like to go near by railway station"
 * - "give me near railway station"
 * - "take me to nearest hospital"
 * - "show me bus stand near me"
 * - "I want to go to Majestic Railway Station"
 */
object VoiceCommandParser {

    private data class CategoryRule(
        val category: SearchCategory,
        val synonyms: List<String>
    )

    // Ordered from most specific to most general so "metro station" / "bus station"
    // are matched before generic "railway station" / "station".
    private val CATEGORY_RULES = listOf(
        CategoryRule(
            SearchCategory.METRO,
            listOf("metro station", "metro rail", "metro", "subway station", "subway", "मेट्रो स्टेशन", "मेट्रो")
        ),
        CategoryRule(
            SearchCategory.BUS_STOP,
            listOf(
                "bus stop", "bus stand", "bus station", "bus depot", "bus terminal", "bus bay",
                "बस स्टॉप", "बस स्टैंड", "बस अड्डा", "बस स्टेशन"
            )
        ),
        CategoryRule(
            SearchCategory.RAILWAY,
            listOf(
                "railway station", "railways station", "rail station", "train station",
                "railway junction", "railway", "train", "रेलवे स्टेशन", "रेलवे", "ट्रेन स्टेशन", "ट्रेन"
            )
        ),
        CategoryRule(
            SearchCategory.HOSPITAL,
            listOf(
                "hospital", "hospitals", "clinic", "emergency room", "medical center",
                "medical centre", "health center", "health centre", "nursing home", "doctor",
                "अस्पताल", "हॉस्पिटल", "क्लीनिक", "डॉक्टर"
            )
        ),
        CategoryRule(
            SearchCategory.PHARMACY,
            listOf(
                "pharmacy", "pharmacies", "medical store", "medical shop", "chemist",
                "medicine shop", "medicine store", "drug store", "drugstore", "medicine",
                "दवाई की दुकान", "दवाई", "मेडिकल स्टोर", "मेडिकल"
            )
        ),
        CategoryRule(
            SearchCategory.COLLEGE,
            listOf(
                "college", "colleges", "university", "campus", "institute", "school",
                "कॉलेज", "विश्वविद्यालय", "स्कूल"
            )
        ),
        CategoryRule(
            SearchCategory.ATM,
            listOf(
                "atm", "atms", "cash machine", "bank atm", "bank",
                "एटीएम", "बैंक"
            )
        ),
        CategoryRule(
            SearchCategory.RESTAURANT,
            listOf(
                "restaurant", "restaurants", "hotel", "cafe", "coffee shop", "dhaba",
                "food", "eatery", "canteen", "रेस्तरां", "होटल", "खाना"
            )
        ),
        CategoryRule(
            SearchCategory.PUBLIC_PLACE,
            listOf(
                "public place", "park", "garden", "playground", "mall", "shopping mall",
                "market", "bazaar", "temple", "mandir", "mosque", "masjid", "church",
                "सार्वजनिक स्थान", "पार्क", "बगीचा", "बाज़ार", "मंदिर"
            )
        )
    )

    private val WAKE_WORD_REGEX = Regex(
        "^(?:hey|ok|okay|hi|hello|namaste)?\\s*(?:raaha\\s*saathi|raah\\s*saathi|rahasathi|raahsathi|rasta\\s*sathi)(?:\\s*ai)?[,.:!?\\s]*",
        RegexOption.IGNORE_CASE
    )

    private val LEADING_INTENT_PHRASES = listOf(
        "i would like to go to",
        "i would like to go",
        "i'd like to go to",
        "i'd like to go",
        "i would like to visit",
        "i would like to find",
        "i would like to reach",
        "i want to go to",
        "i want to go",
        "i wanna go to",
        "i wanna go",
        "i need to go to",
        "i need to go",
        "i need directions to",
        "can you please take me to",
        "could you please take me to",
        "please take me to",
        "can you take me to",
        "could you take me to",
        "take me to",
        "take me",
        "please navigate me to",
        "please navigate to",
        "navigate me to",
        "navigate to",
        "guide me to",
        "walk me to",
        "walk to",
        "direct me to",
        "give me directions to",
        "give me route to",
        "give me way to",
        "give me a route to",
        "give me the route to",
        "give me",
        "get me directions to",
        "get me to",
        "get me",
        "show me directions to",
        "show me route to",
        "show me",
        "tell me",
        "find me",
        "please find",
        "can you find",
        "find",
        "search for",
        "search",
        "look for",
        "looking for",
        "locate",
        "where is",
        "where are",
        "how do i get to",
        "how can i reach",
        "how to reach",
        "how to go to",
        "route to",
        "directions to",
        "way to",
        "go to",
        "head to",
        "reach",
        "visit",
        "मुझे ले चलो",
        "ले चलो",
        "रास्ता बताओ",
        "दिशा बताओ",
        "खोजो"
    )

    private val NAVIGATION_TRIGGER_VERBS = listOf(
        "take me", "navigate", "guide me", "walk me", "walk to",
        "go to", "would like to go", "i'd like to go", "want to go",
        "wanna go", "need to go", "directions to", "route to", "get me to",
        "ले चलो", "जाना है", "रास्ता"
    )

    private val PROXIMITY_WORDS = listOf(
        "near by", "nearby", "nearest", "closest", "close by", "around me",
        "around here", "near me", "near here", "near to me", "near",
        "नज़दीकी", "नजदीकी", "पास का", "पास के", "पास की", "पास", "करीब", "paas", "nazdeek"
    )

    private val FILLER_TOKENS = setOf(
        "a", "an", "the", "any", "some", "my", "to", "for", "of", "at", "in",
        "me", "here", "there", "please", "plz", "pls", "now", "one", "some",
        "near", "nearby", "by", "nearest", "closest", "close", "around", "from",
        "is", "are", "be", "can", "could", "would", "should", "i", "like", "want",
        "need", "give", "show", "find", "search", "go", "going", "get", "take",
        "navigate", "directions", "route", "way", "location", "place", "places",
        "नज़दीकी", "नजदीकी", "पास", "करीब", "का", "के", "की", "में", "पर", "को", "कृपया", "मुझे"
    )

    /**
     * When Android SpeechRecognizer returns multiple n-best hypotheses,
     * prefers one that matches a clear RaahaSaathi command or known category.
     */
    fun selectBestTranscript(candidates: List<String>): String {
        val cleaned = candidates.map { it.trim() }.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) return ""
        if (cleaned.size == 1) return cleaned.first()

        for (candidate in cleaned) {
            when (parse(candidate)) {
                is ParsedVoiceIntent.ConversationalQuery -> continue
                else -> return candidate
            }
        }
        return cleaned.first()
    }

    /**
     * Parses a spoken or typed command into a structured [ParsedVoiceIntent].
     */
    fun parse(rawInput: String): ParsedVoiceIntent {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ParsedVoiceIntent.ConversationalQuery("")

        val normalized = stripWakeWords(trimmed)
        val lower = normalized.lowercase().replace(Regex("\\s+"), " ").trim()

        // 1. Direct system & accessibility commands
        when {
            lower.contains("switch to hindi") || lower.contains("speak in hindi") ||
                lower.contains("hindi mode") || lower == "hindi" ||
                lower.contains("हिन्दी") || lower.contains("हिंदी") ->
                return ParsedVoiceIntent.SwitchLanguage(AppLanguage.HINDI)

            lower.contains("switch to english") || lower.contains("speak in english") ||
                lower.contains("english mode") || lower == "english" ||
                lower.contains("अंग्रेजी") || lower.contains("अंग्रेज़ी") ->
                return ParsedVoiceIntent.SwitchLanguage(AppLanguage.ENGLISH)

            lower.contains("increase voice speed") || lower.contains("speak faster") ||
                lower.contains("faster voice") || lower.contains("speed up") ||
                lower.contains("आवाज़ तेज़") || lower.contains("तेज़ बोलो") ->
                return ParsedVoiceIntent.IncreaseVoiceSpeed

            lower.contains("decrease voice speed") || lower.contains("speak slower") ||
                lower.contains("slower voice") || lower.contains("slow down") ||
                lower.contains("आवाज़ धीमी") || lower.contains("धीरे बोलो") ->
                return ParsedVoiceIntent.DecreaseVoiceSpeed

            lower.contains("repeat") || lower.contains("say again") || lower.contains("दोहरा") ->
                return ParsedVoiceIntent.RepeatLast

            lower.contains("stop navigation") || lower.contains("end navigation") ||
                lower.contains("cancel navigation") || lower.contains("नेविगेशन बंद") ->
                return ParsedVoiceIntent.StopNavigation

            lower.contains("pause navigation") || lower.contains("नेविगेशन रोक") ->
                return ParsedVoiceIntent.PauseNavigation

            lower.contains("resume navigation") || lower.contains("continue navigation") ||
                lower.contains("नेविगेशन फिर") ->
                return ParsedVoiceIntent.ResumeNavigation

            lower.contains("start navigation") || lower.contains("begin navigation") ||
                lower.contains("नेविगेशन शुरू") ->
                return ParsedVoiceIntent.StartNavigation

            lower.contains("pause camera") || lower.contains("stop camera") || lower.contains("कैमरा रोक") ->
                return ParsedVoiceIntent.PauseCamera

            lower.contains("resume camera") || lower.contains("start camera") || lower.contains("कैमरा शुरू") ->
                return ParsedVoiceIntent.ResumeCamera

            lower.contains("describe my surroundings") || lower.contains("what is in front") ||
                lower.contains("what is ahead") || lower.contains("check obstacles") ||
                lower.contains("surroundings") || lower.contains("open camera") ||
                lower.contains("आसपास") || lower.contains("आगे क्या है") ->
                return ParsedVoiceIntent.DescribeSurroundings

            lower.contains("report obstacle") || lower.contains("report an obstacle") ||
                lower.contains("report hazard") || lower.contains("बाधा रिपोर्ट") ->
                return ParsedVoiceIntent.ReportObstacle

            lower.contains("emergency") || lower.contains("sos") || lower.contains("help me call") ||
                lower.contains("आपातकाल") ->
                return ParsedVoiceIntent.OpenEmergency

            lower.contains("open settings") || lower == "settings" || lower.contains("सेटिंग्स") ->
                return ParsedVoiceIntent.OpenSettings

            lower.contains("where am i") || lower.contains("my current location") ||
                lower.contains("what is my location") || lower.contains("मैं कहाँ हूँ") ||
                lower.contains("मेरी लोकेशन") ->
                return ParsedVoiceIntent.WhereAmI

            Regex("\\b(take me home|go home|navigate home|walk home|back home)\\b").containsMatchIn(lower) ||
                lower.contains("घर ले चलो") || lower.contains("घर जाना है") ->
                return ParsedVoiceIntent.NavigateHome
        }

        // 2. Destination & Nearby Category extraction
        val wantsRoute = NAVIGATION_TRIGGER_VERBS.any { lower.contains(it) }
        val hasProximityCue = PROXIMITY_WORDS.any { lower.contains(it) }
        val hasSearchCue = wantsRoute || hasProximityCue ||
            LEADING_INTENT_PHRASES.any { lower.startsWith(it) || lower.contains(" $it ") }

        val cleanedTarget = extractDestinationPhrase(normalized)
        val matchedCategory = findBestCategoryMatch(cleanedTarget.ifBlank { lower })

        if (matchedCategory != null) {
            val (category, matchedSynonym) = matchedCategory
            // Check if the user named a SPECIFIC place (e.g., "Majestic Railway Station", "Apollo Hospital")
            // vs asking generically for a nearby category (e.g., "I would like to go near by railway station",
            // "give me near railway station", "railway station near me").
            val remainingTokens = tokenize(cleanedTarget)
                .filterNot { token ->
                    token in FILLER_TOKENS ||
                        tokenize(matchedSynonym).contains(token) ||
                        token == "station" || token == "stop" || token == "stand" || token == "store" || token == "shop"
                }

            return if (remainingTokens.isEmpty()) {
                // Pure category request -> nearby category search!
                ParsedVoiceIntent.FindNearbyCategory(
                    category = category,
                    autoPlanFirst = wantsRoute
                )
            } else {
                // Specific named place containing a category word (e.g., "Howrah Railway Station")
                ParsedVoiceIntent.SearchSpecificPlace(
                    query = cleanedTarget,
                    wantsRouteImmediately = wantsRoute
                )
            }
        }

        // 3. Specific non-category destination ("take me to MG Road", "I would like to go to Central Park")
        if (hasSearchCue && cleanedTarget.isNotBlank()) {
            return ParsedVoiceIntent.SearchSpecificPlace(
                query = cleanedTarget,
                wantsRouteImmediately = wantsRoute
            )
        }

        return ParsedVoiceIntent.ConversationalQuery(trimmed)
    }

    /**
     * Cleans conversational phrasing from a spoken/typed search box query.
     * Example: "I would like to go near by railway station" -> "railway station"
     * Example: "give me near railway station" -> "railway station"
     * Example: "take me to Kempegowda Bus Stand please" -> "Kempegowda Bus Stand"
     */
    fun extractDestinationPhrase(rawInput: String): String {
        var text = stripWakeWords(rawInput)
            .replace(Regex("[?!.,]+$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

        // Strip leading conversational prefixes iteratively (e.g., "please" + "give me" + "near by")
        var changed = true
        while (changed && text.isNotEmpty()) {
            changed = false
            val lower = text.lowercase()
            for (prefix in LEADING_INTENT_PHRASES) {
                if (lower == prefix) {
                    text = ""
                    changed = true
                    break
                }
                if (lower.startsWith("$prefix ")) {
                    text = text.substring(prefix.length).trim()
                    changed = true
                    break
                }
            }
            if (!changed) {
                val leadingFiller = Regex(
                    "^(?:please|plz|pls|a|an|the|any|some|my|to|for|at|in|me|nearest|closest|near\\s+by|nearby|close\\s+by|near\\s+me|near\\s+here|near\\s+to\\s+me|around\\s+me|around\\s+here|near|नज़दीकी|नजदीकी|पास\\s+का|पास\\s+के|पास\\s+की|पास|करीब)\\s+",
                    RegexOption.IGNORE_CASE
                )
                val stripped = leadingFiller.replaceFirst(text, "").trim()
                if (stripped != text) {
                    text = stripped
                    changed = true
                }
            }
        }

        // Strip trailing proximity/politeness suffixes
        var suffixChanged = true
        while (suffixChanged && text.isNotEmpty()) {
            suffixChanged = false
            val trailingFiller = Regex(
                "\\s+(?:near\\s+me|near\\s+here|near\\s+by|nearby|close\\s+by|around\\s+me|around\\s+here|near\\s+to\\s+me|please|plz|pls|now|ले\\s+चलो|खोजो|बताओ|के\\s+पास|नज़दीक)$",
                RegexOption.IGNORE_CASE
            )
            val stripped = trailingFiller.replaceFirst(text, "").trim()
            if (stripped != text) {
                text = stripped
                suffixChanged = true
            }
        }

        return text.trim()
    }

    private fun stripWakeWords(input: String): String =
        WAKE_WORD_REGEX.replaceFirst(input.trim(), "").trim()

    private fun findBestCategoryMatch(text: String): Pair<SearchCategory, String>? {
        val lower = text.lowercase()
        for (rule in CATEGORY_RULES) {
            for (synonym in rule.synonyms) {
                val pattern = if (synonym.all { it.code < 128 }) {
                    Regex("\\b${Regex.escape(synonym)}\\b", RegexOption.IGNORE_CASE)
                } else {
                    Regex(Regex.escape(synonym))
                }
                if (pattern.containsMatchIn(lower)) {
                    return rule.category to synonym
                }
            }
        }
        return null
    }

    private fun tokenize(text: String): List<String> =
        text.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
}
