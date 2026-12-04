package com.devbytes.vixplayer.app.player.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    private fun synced(text: String): List<LyricLine> {
        val lyrics = LrcParser.parse(text)
        assertTrue("expected synced lyrics, got $lyrics", lyrics is Lyrics.Synced)
        return (lyrics as Lyrics.Synced).lines
    }

    @Test
    fun readsEveryTimeTagForm() {
        val lines = synced(
            """
            [00:01.5]one
            [00:02.25]two
            [00:03.125]three
            [00:04]four
            [00:05:50]five
            [61:02.00]long song
            """.trimIndent(),
        )
        assertEquals(
            listOf(1_500L, 2_250L, 3_125L, 4_000L, 5_500L, 3_662_000L),
            lines.map { it.timeMs },
        )
        assertEquals("long song", lines.last().text)
    }

    @Test
    fun repeatsALineWithSeveralTimesAndSortsByTime() {
        val lines = synced(
            """
            [00:10.00][00:30.00]Chorus line
            [00:20.00]Verse line
            """.trimIndent(),
        )
        assertEquals(
            listOf(LyricLine(10_000, "Chorus line"), LyricLine(20_000, "Verse line"), LyricLine(30_000, "Chorus line")),
            lines,
        )
    }

    @Test
    fun skipsIdTagsAndAppliesTheOffset() {
        val lines = synced(
            """
            [ar:Someone]
            [ti:A Song]
            [al:An Album]
            [by:a fan]
            [length:03:20]
            [offset:+500]
            [00:02.00]First
            [00:00.20]Too early
            """.trimIndent(),
        )
        // A positive offset shows the lines sooner; nothing goes below zero.
        assertEquals(listOf(LyricLine(0, "Too early"), LyricLine(1_500, "First")), lines)
    }

    @Test
    fun negativeOffsetShowsLinesLater() {
        val lines = synced("[offset:-250]\n[00:01.00]Late")
        assertEquals(1_250L, lines.single().timeMs)
    }

    @Test
    fun dropsWordTimings() {
        val lines = synced("[00:12.00]<00:12.00>Hello <00:12.50>there <00:13.00>friend")
        assertEquals("Hello there friend", lines.single().text)
    }

    @Test
    fun keepsInstrumentalBreaksButNotTwoInARow() {
        val lines = synced(
            """
            [00:01.00]Sing
            [00:05.00]
            [00:06.00]
            [00:09.00]Again
            """.trimIndent(),
        )
        assertEquals(listOf("Sing", "", "Again"), lines.map { it.text })
    }

    @Test
    fun linesSharingATimeBecomeOneEntry() {
        val lines = synced(
            """
            [00:01.00]Bonjour
            [00:01.00]Hello
            [00:03.00]Merci
            """.trimIndent(),
        )
        assertEquals(listOf(LyricLine(1_000, "Bonjour\nHello"), LyricLine(3_000, "Merci")), lines)
    }

    @Test
    fun handlesBomAndWindowsLineEnds() {
        val lines = synced("﻿[00:01.00]One\r\n[00:02.00]Two\r\n")
        assertEquals(listOf("One", "Two"), lines.map { it.text })
    }

    @Test
    fun textWithoutTimesIsPlainLyrics() {
        val lyrics = LrcParser.parse(
            """
            [ti:A Song]

            [Chorus: Someone]
            First line
            Second line

            """.trimIndent(),
        )
        assertEquals(Lyrics.Plain("[Chorus: Someone]\nFirst line\nSecond line"), lyrics)
    }

    @Test
    fun nothingUsableIsNull() {
        assertNull(LrcParser.parse(""))
        assertNull(LrcParser.parse("[ar:Someone]\n[ti:Song]\n"))
        // Only empty timed lines: there is nothing to show.
        assertNull(LrcParser.parse("[00:01.00]\n[00:02.00]"))
    }

    @Test
    fun capsTheNumberOfLines() {
        val text = (0 until LrcParser.MAX_LINES + 50).joinToString("\n") { i ->
            "[%02d:%02d.00]line %d".format(i / 60, i % 60, i)
        }
        assertEquals(LrcParser.MAX_LINES, synced(text).size)
    }
}
