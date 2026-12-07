// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** F50: which addresses written out in prose become links, where each ends, and where it goes. */
class BareAddressesTest {

    /** Each address in [text] as `written -> destination`. */
    private fun found(text: String): List<String> =
        BareAddresses.find(text).map { "${text.substring(it.start, it.end)} -> ${it.destination}" }

    @Test
    fun `every agreed scheme is a link, as written`() {
        listOf(
            "https://example.com/a?b=c#d",
            "http://example.com",
            "ftp://files.example.com/x",
            "ftps://files.example.com/x",
            "sftp://host/x",
            "obsidian://open?vault=v&file=f",
            "market://details?id=x",
            "mailto:a@example.com",
            "tel:+48123456789",
            "sms:+48123456789",
            "geo:52.23,21.01",
            "magnet:?xt=urn:btih:abc",
        ).forEach { address ->
            assertEquals(address, listOf("$address -> $address"), found("see $address now"))
        }
    }

    @Test
    fun `a scheme is read in any case`() {
        assertEquals(listOf("HTTPS://Example.com -> HTTPS://Example.com"), found("HTTPS://Example.com"))
    }

    @Test
    fun `www and an e-mail address get the scheme they open with`() {
        assertEquals(listOf("www.example.com -> https://www.example.com"), found("go to www.example.com"))
        val email = "jo.doe+x@mail.example.org"
        assertEquals(listOf("$email -> mailto:$email"), found(email))
    }

    @Test
    fun `bare domains, file names and phone numbers stay text`() {
        listOf(
            "notes.md",
            "see main.py and run.sh",
            "example.com",
            "call +48 123 456 789",
            "e.g. this",
            "ratio 3:4 at 12:30",
            "Note: the end",
            "tel: 123",
            "https:// alone",
            "a@b",
            "user@host.c0m",
            "xhttps://example.com",
        ).forEach { assertEquals(it, emptyList<String>(), found(it)) }
    }

    @Test
    fun `sentence punctuation after an address is not part of it`() {
        assertEquals(listOf("https://example.com/a -> https://example.com/a"), found("See https://example.com/a."))
        assertEquals(listOf("https://example.com -> https://example.com"), found("(see https://example.com)"))
        assertEquals(listOf("https://example.com -> https://example.com"), found("\"https://example.com\","))
        assertEquals(listOf("a@example.com -> mailto:a@example.com"), found("Write to a@example.com."))
        assertEquals(listOf("https://example.com -> https://example.com"), found("https://example.com。"))
    }

    @Test
    fun `brackets the address opened stay in it`() {
        val wiki = "https://en.wikipedia.org/wiki/Foo_(bar)"
        assertEquals(listOf("$wiki -> $wiki"), found("see $wiki."))
        assertEquals(listOf("$wiki -> $wiki"), found("($wiki)"))
    }

    @Test
    fun `an address ends at a space, a quote or an angle bracket`() {
        assertEquals(
            listOf("https://a.example -> https://a.example", "https://b.example -> https://b.example"),
            found("https://a.example https://b.example<x>"),
        )
    }

    @Test
    fun `www inside a scheme's address is not a second link`() {
        assertEquals(listOf("https://www.example.com -> https://www.example.com"), found("https://www.example.com"))
    }

    @Test
    fun `a long run with nothing to link is read quickly`() {
        val run = "a".repeat(200_000) + " " + ".".repeat(200_000) + " " + "-".repeat(200_000)
        val started = System.nanoTime()
        assertEquals(emptyList<String>(), found("$run x@ $run"))
        val ms = (System.nanoTime() - started) / 1_000_000
        assertTrue("took $ms ms", ms < SLOW_MS)
    }

    private companion object {
        const val SLOW_MS = 2_000
    }
}
