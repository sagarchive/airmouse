package dev.airmouse

import org.junit.Assert.assertEquals
import org.junit.Test

/** Field → computer text sync. Each case replays the plan on a model of the computer's text. */
class PlanEditTest {
    /** Applies a plan to (text, caret) the way the computer would: arrows, backspaces, then typing. */
    private fun apply(text: String, caret: Int, p: KeyPlan): Pair<String, Int> {
        var c = (caret + p.arrows).coerceIn(0, text.length)
        val t = text.substring(0, c - p.erase) + p.type + text.substring(c)
        c = c - p.erase + p.type.length
        return t to c
    }

    private fun check(old: String, new: String, cursor: Int, newSel: Int) {
        val (plan, caret) = planEdit(old, new, cursor, newSel)
        val (text, c) = apply(old, cursor, plan)
        assertEquals("text after $plan", new, text)
        assertEquals("caret after $plan", caret, c)
    }

    @Test fun appendAtEnd() = check("hel", "hell", 3, 4)
    @Test fun backspaceAtEnd() = check("hello", "hell", 5, 4)
    @Test fun insertInsideRepeatedLetters() {
        check("hello", "helllo", 3, 4)
        assertEquals(KeyPlan(0, 0, "l"), planEdit("hello", "helllo", 3, 4).first) // no stray arrow keys
    }
    @Test fun deleteInsideRepeatedLetters() {
        check("helllo", "hello", 4, 3)
        assertEquals(KeyPlan(0, 1, ""), planEdit("helllo", "hello", 4, 3).first)
    }
    @Test fun editWhereUserTappedTheCaret() = check("hello world", "hello brave world", 11, 12) // caret was at end, edit in middle
    @Test fun replaceSelection() = check("cat", "dog", 3, 3)
}
