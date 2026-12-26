package com.worddrill.app.domain.quiz

import com.worddrill.app.domain.model.Word

object WordForms {

    data class FormQuestion(
        val label: String,
        val answer: String,
        val accept: List<String> = emptyList(),
    )

    private val IRREGULAR_PAST_ALT = mapOf(
        "awake" to listOf("awaked"),
        "be" to listOf("were"),
        "burn" to listOf("burned"),
        "forbid" to listOf("forbad"),
        "kneel" to listOf("kneeled"),
        "knit" to listOf("knit"),
        "lean" to listOf("leant"),
        "leap" to listOf("leapt"),
        "learn" to listOf("learned"),
        "light" to listOf("lighted"),
        "quit" to listOf("quitted"),
        "shrink" to listOf("shrunk"),
        "smell" to listOf("smelt"),
        "spell" to listOf("spelt"),
        "spill" to listOf("spilt"),
        "spit" to listOf("spit"),
        "spoil" to listOf("spoilt"),
        "spring" to listOf("sprung"),
        "thrive" to listOf("throve"),
        "weave" to listOf("weaved"),
    )

    private val STRESS_FINAL_DOUBLING = setOf(
        "admit", "commit", "compel", "confer", "control", "defer", "deter",
        "emit", "equip", "excel", "expel", "fulfil", "incur", "infer", "occur",
        "omit", "patrol", "permit", "prefer", "propel", "rebel", "recur",
        "refer", "regret", "remit", "repel", "submit", "transfer", "transmit",
    )

    private val IRREGULAR_PAST = mapOf(
        "arise" to "arose", "awake" to "awoke",
        "be" to "was", "bear" to "bore", "beat" to "beat", "become" to "became",
        "begin" to "began", "bite" to "bit", "blow" to "blew", "break" to "broke",
        "bring" to "brought", "build" to "built", "burn" to "burnt", "buy" to "bought",
        "cast" to "cast", "catch" to "caught", "choose" to "chose", "come" to "came",
        "cost" to "cost", "creep" to "crept", "cut" to "cut", "deal" to "dealt",
        "dig" to "dug", "do" to "did", "draw" to "drew", "drink" to "drank",
        "drive" to "drove", "eat" to "ate", "fall" to "fell", "feed" to "fed",
        "feel" to "felt", "fight" to "fought", "find" to "found", "fly" to "flew",
        "forbid" to "forbade", "foresee" to "foresaw", "forget" to "forgot",
        "forgive" to "forgave", "freeze" to "froze", "get" to "got", "give" to "gave",
        "go" to "went", "grind" to "ground", "grow" to "grew", "hang" to "hung",
        "have" to "had", "hear" to "heard", "hide" to "hid", "hit" to "hit",
        "hold" to "held", "hurt" to "hurt", "keep" to "kept", "kneel" to "knelt",
        "knit" to "knitted", "know" to "knew", "lay" to "laid", "lead" to "led",
        "lean" to "leaned", "leap" to "leaped", "learn" to "learnt", "leave" to "left",
        "lend" to "lent", "let" to "let", "lie" to "lay", "light" to "lit",
        "lose" to "lost", "make" to "made", "mean" to "meant", "meet" to "met",
        "mislead" to "misled", "overcome" to "overcame", "overtake" to "overtook",
        "pay" to "paid", "prove" to "proved", "put" to "put", "quit" to "quit",
        "read" to "read", "rebuild" to "rebuilt", "rewrite" to "rewrote", "rid" to "rid",
        "ride" to "rode", "ring" to "rang", "rise" to "rose", "run" to "ran",
        "say" to "said", "see" to "saw", "seek" to "sought", "sell" to "sold",
        "send" to "sent", "set" to "set", "sew" to "sewed", "shake" to "shook",
        "shed" to "shed", "shine" to "shone", "shoot" to "shot", "show" to "showed",
        "shrink" to "shrank", "shut" to "shut", "sing" to "sang", "sink" to "sank",
        "sit" to "sat", "sleep" to "slept", "slide" to "slid", "smell" to "smelled",
        "sow" to "sowed", "speak" to "spoke", "spell" to "spelled", "spend" to "spent",
        "spill" to "spilled", "spin" to "spun", "spit" to "spat", "split" to "split",
        "spoil" to "spoiled", "spread" to "spread", "spring" to "sprang", "stand" to "stood",
        "steal" to "stole", "stick" to "stuck", "sting" to "stung", "strike" to "struck",
        "swear" to "swore", "sweep" to "swept", "swell" to "swelled", "swim" to "swam",
        "swing" to "swung", "take" to "took", "teach" to "taught", "tear" to "tore",
        "tell" to "told", "think" to "thought", "throw" to "threw", "thrust" to "thrust",
        "thrive" to "thrived", "undergo" to "underwent", "undertake" to "undertook",
        "undo" to "undid", "understand" to "understood", "upset" to "upset",
        "wake" to "woke", "wear" to "wore", "weave" to "wove", "weep" to "wept",
        "win" to "won", "wind" to "wound", "withdraw" to "withdrew",
        "withstand" to "withstood", "write" to "wrote",
    )

    private val IRREGULAR_PLURAL = mapOf(
        "child" to "children", "man" to "men", "woman" to "women", "foot" to "feet",
        "tooth" to "teeth", "mouse" to "mice", "goose" to "geese", "person" to "people",
        "knife" to "knives", "leaf" to "leaves", "life" to "lives", "wife" to "wives",
        "half" to "halves", "shelf" to "shelves", "wolf" to "wolves",
        "potato" to "potatoes", "tomato" to "tomatoes", "hero" to "heroes",
    )

    fun questionFor(word: Word): FormQuestion? {
        val base = word.text.trim().lowercase()
        if (base.isEmpty() || base.any { !it.isLetter() }) return null
        val posTokens = Regex("[a-z]+").findAll(word.pos.lowercase()).map { it.value }.toSet()
        val isVerb = "v" in posTokens || "vt" in posTokens || "vi" in posTokens
        val isNoun = "n" in posTokens
        if (isVerb) {
            pastForm(base)?.let {
                return FormQuestion("过去式", it, IRREGULAR_PAST_ALT[base].orEmpty())
            }
        }
        if (isNoun) {
            IRREGULAR_PLURAL[base]?.let { return FormQuestion("复数", it) }
        }
        return null
    }

    fun pastForm(base: String): String? {
        if (base.isEmpty() || base.any { !it.isLetter() }) return null
        IRREGULAR_PAST[base]?.let { return it }
        if (base.length < 3) return null
        return when {
            base.endsWith("e") -> base + "d"
            base.endsWith("y") && !isVowel(base[base.length - 2]) -> base.dropLast(1) + "ied"
            base.endsWith("ic") -> base + "ked"
            base in STRESS_FINAL_DOUBLING || isDoubling(base) -> base + base.last() + "ed"
            else -> base + "ed"
        }
    }

    private fun isVowel(ch: Char): Boolean = ch in "aeiou"

    private fun isDoubling(word: String): Boolean {
        if (word.length < 3) return false
        val last = word[word.length - 1]
        val middle = word[word.length - 2]
        val first = word[word.length - 3]
        if (last in "wxy") return false
        if (isVowel(last) || !isVowel(middle) || isVowel(first)) return false
        return vowelGroups(word) == 1
    }

    private fun vowelGroups(word: String): Int {
        var groups = 0
        var previous = false
        for (ch in word) {
            val vowel = isVowel(ch)
            if (vowel && !previous) groups++
            previous = vowel
        }
        return groups
    }
}
