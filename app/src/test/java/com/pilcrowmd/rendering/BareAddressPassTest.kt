// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.rendering

import android.app.Activity
import android.text.Spanned
import android.widget.TextView
import io.noties.markwon.core.spans.LinkSpan
import org.commonmark.node.AbstractVisitor
import org.commonmark.node.Code
import org.commonmark.node.Link
import org.commonmark.node.Node
import org.commonmark.node.Text
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** F50: addresses written out in prose become links in the reader's tree, through the reader's own parser. */
@RunWith(RobolectricTestRunner::class)
class BareAddressPassTest {

    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val markwon = buildPilcrowMarkwon(activity)

    private fun parse(markdown: String): Node = markwon.parse(markdown).also { linkBareAddresses(it) }

    /** Each link as `label -> destination`, in document order. */
    private fun links(document: Node): List<String> {
        val found = mutableListOf<String>()
        document.accept(object : AbstractVisitor() {
            override fun visit(link: Link) {
                found += "${textOf(link)} -> ${link.destination}"
            }
        })
        return found
    }

    private fun textOf(node: Node): String {
        val sb = StringBuilder()
        node.accept(object : AbstractVisitor() {
            override fun visit(text: Text) {
                sb.append(text.literal)
            }

            override fun visit(code: Code) {
                sb.append(code.literal)
            }
        })
        return sb.toString()
    }

    @Test
    fun `an address inside an HTML a, code or kbd is left alone, and one after it is a link`() {
        assertEquals(emptyList<String>(), links(parse("""<a href="https://a.com">https://b.com</a>""")))
        assertEquals(emptyList<String>(), links(parse("<code>curl https://a.com</code> and <kbd>www.a.com</kbd>")))
        assertEquals(
            listOf("https://c.com -> https://c.com"),
            links(parse("<a id=\"top\"/><code>https://a.com</code> then https://c.com")),
        )
        // THE CONTROL: a tag left open ends with its paragraph.
        assertEquals(
            listOf("https://c.com -> https://c.com"),
            links(parse("<code>https://a.com\n\nhttps://c.com")),
        )
    }

    @Test
    fun `an address in prose becomes a link and the text is unchanged`() {
        val document = parse("Visit https://www.example.com, or write to a@example.com.")
        assertEquals(
            listOf("https://www.example.com -> https://www.example.com", "a@example.com -> mailto:a@example.com"),
            links(document),
        )
        assertEquals("Visit https://www.example.com, or write to a@example.com.", textOf(document))
    }

    @Test
    fun `addresses in headings, lists and quotes become links`() {
        val document = parse("# See www.example.com\n\n- tel:+48123\n\n> obsidian://open?vault=v\n")
        assertEquals(
            listOf(
                "www.example.com -> https://www.example.com",
                "tel:+48123 -> tel:+48123",
                "obsidian://open?vault=v -> obsidian://open?vault=v",
            ),
            links(document),
        )
    }

    @Test
    fun `never inside code, a link or an image`() {
        val markdown = "`https://a.example` and\n\n```\nhttps://b.example\n```\n\n" +
            "[https://c.example](https://d.example) ![https://e.example](x.png) <https://f.example>\n"
        assertEquals(
            listOf("https://c.example -> https://d.example", "https://f.example -> https://f.example"),
            links(parse(markdown)),
        )
    }

    @Test
    fun `an address with underscores stays whole`() {
        assertEquals(
            listOf("https://example.com/a_b_c -> https://example.com/a_b_c"),
            links(parse("see https://example.com/a_b_c now")),
        )
    }

    @Test
    fun `a second pass over the same tree adds nothing`() {
        val document = parse("https://example.com")
        linkBareAddresses(document)
        assertEquals(listOf("https://example.com -> https://example.com"), links(document))
    }

    @Test
    fun `the reader draws the link as a link span`() {
        val textView = TextView(activity)
        val document = parse("Go to www.example.com now")
        markwon.setParsedMarkdown(textView, markwon.render(document))
        val spanned = textView.text as Spanned
        val span = spanned.getSpans(0, spanned.length, LinkSpan::class.java).single()
        assertEquals("https://www.example.com", span.link)
        val label = spanned.subSequence(spanned.getSpanStart(span), spanned.getSpanEnd(span))
        assertEquals("www.example.com", label.toString())
    }
}
