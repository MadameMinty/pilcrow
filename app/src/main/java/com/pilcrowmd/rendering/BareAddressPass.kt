// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.rendering

import com.pilcrowmd.domain.markdown.BareAddresses
import org.commonmark.node.AbstractVisitor
import org.commonmark.node.Image
import org.commonmark.node.Link
import org.commonmark.node.Node
import org.commonmark.node.Text

/**
 * Makes the addresses written out in [document]'s prose ([BareAddresses]) into links, drawn and
 * tapped like a Markdown link. The text is unchanged, character for character, so search,
 * annotations and selections read it as before. Only the parsed tree changes; the file never does.
 *
 * Never inside a link or an image's alt text. Code, inline or in a block, holds no Text.
 */
internal fun linkBareAddresses(document: Node) {
    val texts = mutableListOf<Text>()
    document.accept(object : AbstractVisitor() {
        override fun visit(text: Text) {
            if (BareAddresses.mayHold(text.literal)) texts += text
        }

        override fun visit(link: Link) = Unit

        override fun visit(image: Image) = Unit
    })
    texts.forEach(::splitAround)
}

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
