// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.rendering

import com.pilcrowmd.domain.markdown.BareAddresses
import org.commonmark.node.AbstractVisitor
import org.commonmark.node.Block
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.Link
import org.commonmark.node.Node
import org.commonmark.node.Text

/**
 * Makes the addresses written out in [document]'s prose ([BareAddresses]) into links, drawn and
 * tapped like a Markdown link. The text is unchanged, character for character, so search,
 * annotations and selections read it as before. Only the parsed tree changes; the file never does.
 *
 * Never inside a link or an image's alt text, nor after an HTML `<a>`, `<code>` or `<kbd>` left open
 * in the same block, as [BareUrlLinkPlugin] has it. Code, inline or in a block, holds no Text.
 * What this pass links, that plugin finds linked already and leaves alone.
 */
internal fun linkBareAddresses(document: Node) {
    val texts = mutableListOf<Text>()
    document.accept(object : AbstractVisitor() {
        private var block: Node? = null
        private val openTags = HashMap<String, Int>()

        override fun visit(text: Text) {
            enter(text)
            if (openTags.isEmpty() && BareAddresses.mayHold(text.literal)) texts += text
        }

        override fun visit(html: HtmlInline) {
            enter(html)
            val tag = HTML_TAG.find(html.literal) ?: return
            val opening = tag.groupValues[1].isEmpty()
            if (opening && html.literal.trimEnd().endsWith("/>")) return
            val name = tag.groupValues[2].lowercase()
            val count = (openTags[name] ?: 0) + if (opening) 1 else -1
            if (count > 0) openTags[name] = count else openTags.remove(name)
        }

        override fun visit(link: Link) = Unit

        override fun visit(image: Image) = Unit

        /** An HTML tag is open only as far as its block reaches. */
        private fun enter(inline: Node) {
            val own = generateSequence(inline.parent) { it.parent }.firstOrNull { it is Block }
            if (own !== block) {
                block = own
                openTags.clear()
            }
        }
    })
    texts.forEach(::splitAround)
}

/** An opening (group 1 empty) or closing HTML `<a>`, `<code>` or `<kbd>`; group 2 is the name. */
private val HTML_TAG = Regex("^<(/?)(a|code|kbd)(?=[\\s>/])", RegexOption.IGNORE_CASE)

private fun splitAround(text: Text) {
    val literal = text.literal
    val found = BareAddresses.find(literal)
    if (found.isEmpty()) return
    var at = 0
    for (address in found) {
        if (address.start > at) text.insertBefore(Text(literal.substring(at, address.start)))
        text.insertBefore(
            Link(address.destination, null).apply { appendChild(Text(literal.substring(address.start, address.end))) },
        )
        at = address.end
    }
    if (at < literal.length) text.insertBefore(Text(literal.substring(at)))
    text.unlink()
}
