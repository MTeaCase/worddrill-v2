package com.worddrill.app.domain.quiz

import com.worddrill.app.domain.model.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WordFormsTest {

    @Test
    fun producesPastAndIrregularPlurals() {
        assertEquals("went", WordForms.pastForm("go"))
        assertEquals("stopped", WordForms.pastForm("stop"))
        assertEquals("visited", WordForms.pastForm("visit"))
        assertEquals("studied", WordForms.pastForm("study"))
        assertEquals("admitted", WordForms.pastForm("admit"))
        assertEquals("preferred", WordForms.pastForm("prefer"))
        assertEquals("panicked", WordForms.pastForm("panic"))
        val runForm = WordForms.questionFor(Word(3, 1, 3, "run", "n.&v.", "跑", false))
        assertEquals("ran", runForm?.answer)
        val burnForm = WordForms.questionFor(Word(4, 1, 4, "burn", "v.", "燃烧", false))
        assertEquals("burnt", burnForm?.answer)
        assertEquals(listOf("burned"), burnForm?.accept)
        assertEquals("children", WordForms.questionFor(Word(1, 1, 1, "child", "n.", "孩子", false))?.answer)
        assertNull(WordForms.questionFor(Word(2, 1, 2, "book", "n.", "书", false)))
        // Newly added irregular verbs from dictionary audit
        assertEquals("arose", WordForms.pastForm("arise"))
        assertEquals("forbade", WordForms.pastForm("forbid"))
        assertEquals("foresaw", WordForms.pastForm("foresee"))
        assertEquals("withdrew", WordForms.pastForm("withdraw"))
        assertEquals("wept", WordForms.pastForm("weep"))
        assertEquals("swelled", WordForms.pastForm("swell"))
        val awakeForm = WordForms.questionFor(Word(5, 1, 5, "awake", "v.", "醒来", false))
        assertEquals("awoke", awakeForm?.answer)
        assertEquals(listOf("awaked"), awakeForm?.accept)
        val quitForm = WordForms.questionFor(Word(6, 1, 6, "quit", "v.", "放弃", false))
        assertEquals("quit", quitForm?.answer)
        assertEquals(listOf("quitted"), quitForm?.accept)
    }
}
