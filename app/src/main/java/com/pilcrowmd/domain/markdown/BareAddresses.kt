// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.markdown

/** An address written out in plain text: `[start, end)` of the text, and where a tap on it goes. */
data class BareAddress(val start: Int, val end: Int, val destination: String)

/**
 * Addresses written out in prose, with no Markdown around them, that Read mode makes tappable:
 * - with a scheme: `https://`, `http://`, `ftp://`, `ftps://`, `sftp://`, `obsidian://`, `market://`,
 *   `mailto:`, `tel:`, `sms:`, `geo:`, `magnet:`;
 * - `www.` with no scheme, opened as `https://`;
 * - an e-mail address, opened as `mailto:`.
 *
 * Not a bare domain (`notes.md`, `main.py` and `run.sh` are domains too) and not a bare phone
 * number (any long number would be one). Punctuation that ends a sentence is not part of an address,
 * nor is a closing bracket the address did not open, as GitHub has it.
 */
object BareAddresses {

    private const val SCHEMES = "(?:https?|s?ftp|ftps|obsidian|market)://|(?:mailto|tel|sms|geo|magnet):"

    // Each alternative starts only where a word does, so a long run with no match is read once.
    private val CANDIDATE = Regex(
        "(?<![\\p{L}\\p{N}])(?:$SCHEMES)[^\\s<>\"]+" +
            "|(?<![\\p{L}\\p{N}._/@-])www\\.[^\\s<>\"]+" +
            "|(?<![\\p{L}\\p{N}._%+-])[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}-]+(?:\\.[\\p{L}\\p{N}-]+)+",
        RegexOption.IGNORE_CASE,
    )

    private val SCHEME_ONLY = Regex("^(?:$SCHEMES)", RegexOption.IGNORE_CASE)

    /** Characters that end a sentence or a quote rather than an address. */
    private const val TRAILING = ".,:;!?'\"*_~。、，；：！？」』"

    private val CLOSING = mapOf(')' to '(', ']' to '[', '}' to '{', '）' to '（')

    /** Whether [text] can hold an address at all: the cheap test before the pattern. */
    fun mayHold(text: String): Boolean =
        text.indexOf(':') >= 0 || text.indexOf('@') >= 0 || text.contains("www.", ignoreCase = true)

    /** Every address in [text], left to right, none overlapping. */
    fun find(text: String): List<BareAddress> {
        if (!mayHold(text)) return emptyList()
        return CANDIDATE.findAll(text).mapNotNull { match ->
            val start = match.range.first
            val end = start + trimmedLength(match.value)
            val address = text.substring(start, end)
            destinationOf(address)?.let { BareAddress(start, end, it) }
        }.toList()
    }

    /** The address's length without the punctuation after it. */
    private fun trimmedLength(candidate: String): Int {
        var end = candidate.length
        while (end > 0) {
            val last = candidate[end - 1]
            val opening = CLOSING[last]
            val drop = when {
                last in TRAILING -> true
                opening != null -> count(candidate, last, end) > count(candidate, opening, end)
                else -> false
            }
            if (!drop) break
            end--
        }
        return end
    }

    private fun count(s: String, c: Char, end: Int): Int {
        var n = 0
        for (i in 0 until end) if (s[i] == c) n++
        return n
    }

    /** Where [address] goes, or null when it is not one after all (a scheme with nothing after it). */
    private fun destinationOf(address: String): String? {
        val scheme = SCHEME_ONLY.find(address)
        return when {
            scheme != null -> address.takeIf { it.length > scheme.value.length }
            address.startsWith("www.", ignoreCase = true) -> "https://$address".takeIf { address.length > WWW.length }
            else -> "mailto:$address".takeIf { isEmail(address) }
        }
    }

    /** An e-mail address whose domain ends in a name of letters, as every top-level domain is. */
    private fun isEmail(address: String): Boolean {
        val tld = address.substringAfterLast('.', "")
        return '@' in address && tld.length >= 2 && tld.all { it.isLetter() }
    }

    private const val WWW = "www."
}
