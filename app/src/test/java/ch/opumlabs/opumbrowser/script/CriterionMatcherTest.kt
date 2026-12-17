package ch.opumlabs.opumbrowser.script

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Userscript @include / @exclude: globs, and regular expressions as written. */
class CriterionMatcherTest {
    @Test
    fun regexKeepsItsUpperCaseClasses() {
        // \D is "not a digit": lower-cased it would be \d
        assertTrue(CriterionMatcher.matches("/^https://example\\.com/\\D+$/", "https://example.com/abc"))
        assertFalse(CriterionMatcher.matches("/^https://example\\.com/\\D+$/", "https://example.com/123"))
    }

    @Test
    fun regexIgnoresCase() {
        assertTrue(CriterionMatcher.matches("/EXAMPLE\\.com/", "https://www.example.com/page"))
    }

    @Test
    fun brokenRegexMatchesNothingAndDoesNotThrow() {
        assertFalse(CriterionMatcher.matches("/[/", "https://example.com/"))
    }

    @Test
    fun globStillWorks() {
        assertTrue(CriterionMatcher.matches("https://*.example.com/*", "https://www.Example.com/a"))
        assertFalse(CriterionMatcher.matches("https://*.example.com/*", "https://example.org/a"))
    }
}
