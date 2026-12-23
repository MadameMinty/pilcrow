// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.annotation.StringRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.ResourcesCompat
import com.pilcrowmd.R
import java.io.DataInputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * The fonts handed to the reader and the editor: a reading font (preview body, headings, tables,
 * front matter) and a monospace font (fenced and inline code, the editor). [FontSets] lists the
 * reading choices, each with the code font it came with before the two were chosen apart;
 * [withCode] swaps in the code font chosen on its own.
 *
 * All families here are SIL OFL — the only license we may bundle (hard constraint).
 *
 * The `*Regular` resource ids are what the Markwon block entries and the Sora editor
 * load via `ResourcesCompat.getFont` at bind/init time (bold is synthesised by the
 * platform, matching the pre-existing single-font behaviour). The Compose `FontFamily`
 * values are for any Compose-side text that wants the set.
 */
data class FontSet(
    val id: String,
    /** The reading font's own name, a proper name. */
    @StringRes val displayNameRes: Int,
    @FontRes val readingRegular: Int,
    @FontRes val readingBold: Int,
    @FontRes val monoRegular: Int,
    @FontRes val monoBold: Int,
    // S8-A176: whether the code font draws ligatures (JetBrains Mono does, through `calt`; IBM Plex Mono has none).
    val hasLigatures: Boolean = true,
    /** Code draws its font's slashed zero (the OpenType `zero` feature). */
    val codeSlashedZero: Boolean = false,
    /** The user's own reading font file, drawn instead of [readingRegular] and [readingBold]. */
    val readingFile: String? = null,
    /** The user's own code font file, drawn instead of [monoRegular] and [monoBold]. */
    val monoFile: String? = null,
) {
    val readingFamily: FontFamily = readingFile?.let(::fileFamily) ?: FontFamily(
        Font(readingRegular, FontWeight.Normal),
        Font(readingBold, FontWeight.Bold),
    )
    val monoFamily: FontFamily = monoFile?.let(::fileFamily) ?: FontFamily(
        Font(monoRegular, FontWeight.Normal),
        Font(monoBold, FontWeight.Bold),
    )

    /** The reading typeface: the user's file, or the bundled font if there is none or it no longer loads. */
    fun readingTypeface(context: Context): Typeface? =
        readingFile?.let(FontFiles::typeface) ?: ResourcesCompat.getFont(context, readingRegular)

    /** The bold reading typeface. A user's file has one weight, so its bold is the platform's. */
    fun readingBoldTypeface(context: Context): Typeface? =
        readingFile?.let(FontFiles::typeface)?.let { Typeface.create(it, Typeface.BOLD) }
            ?: ResourcesCompat.getFont(context, readingBold)

    /** The code typeface: the user's file, or the bundled font if there is none or it no longer loads. */
    fun monoTypeface(context: Context): Typeface? =
        monoFile?.let(FontFiles::typeface) ?: ResourcesCompat.getFont(context, monoRegular)

    /** This set's reading font with [code] for everything drawn in monospace. */
    fun withCode(code: CodeFont): FontSet =
        copy(monoRegular = code.regular, monoBold = code.bold, hasLigatures = code.hasLigatures)
}

/** Which of the two font choices a font is for. */
enum class FontKind { READING, CODE }

/** A font file the user picked, copied into the app: the [name] shown for it and where the copy is. */
data class CustomFont(val name: String, val path: String) {
    val family: FontFamily get() = fileFamily(path)
}

/** The font id that stands for the user's own font file, in either choice. */
const val CUSTOM_FONT_ID = "custom"

private fun fileFamily(path: String): FontFamily = FontFamily(Font(File(path)))

/** Typefaces of the user's font files, loaded once each. A file that will not load gives null. */
object FontFiles {
    private val loaded = ConcurrentHashMap<String, Typeface>()

    fun typeface(path: String): Typeface? = loaded[path] ?: load(File(path))?.also { loaded[path] = it }

    /** [file] as a typeface, or null if it is missing or is not a font the platform can draw. */
    fun load(file: File): Typeface? =
        if (!isFontFile(file)) null else runCatching { Typeface.Builder(file).build() }.getOrNull()

    // The four-byte tags a TrueType, OpenType or collection file starts with: 1.0, OTTO, true, ttcf.
    // Checked before the platform sees the file: some platforms hand back a default typeface for anything.
    private val FONT_TAGS = setOf(0x00010000, 0x4F54544F, 0x74727565, 0x74746366)

    private fun isFontFile(file: File): Boolean = file.isFile &&
        runCatching {
            DataInputStream(file.inputStream()).use { it.readInt() } in FONT_TAGS
        }.getOrDefault(false)
}

/**
 * S8-A176: the OpenType features that turn every ligature of the code font off, so `->` is drawn as the two
 * characters typed. With ligatures on nothing is set at all ([codeFontFeatures] answers null), which draws as
 * before.
 */
const val NO_CODE_LIGATURES = "'liga' 0, 'clig' 0, 'dlig' 0, 'hlig' 0, 'calt' 0"

/** The font feature that draws a code font's zero with a slash. */
const val CODE_SLASHED_ZERO = "'zero' 1"

/**
 * The font feature settings for code with [ligatures] on or off and its zero slashed or not; null
 * leaves the font's defaults.
 */
fun codeFontFeatures(ligatures: Boolean, slashedZero: Boolean = false): String? =
    listOfNotNull(NO_CODE_LIGATURES.takeUnless { ligatures }, CODE_SLASHED_ZERO.takeIf { slashedZero })
        .joinToString(", ")
        .ifEmpty { null }

/**
 * Whether code is drawn with ligatures under the reader's [stored] choice: only a font that has them can. The
 * stored value is left as it is, so a font that has them gives the reader's choice back.
 */
fun FontSet.drawsCodeLigatures(stored: Boolean): Boolean = stored && hasLigatures

/** A bundled monospace font for code. Its name is a proper name, the same in every language. */
data class CodeFont(
    val id: String,
    @StringRes val displayNameRes: Int,
    @FontRes val regular: Int,
    @FontRes val bold: Int,
    /** The font draws `->` and `!=` as single symbols (an OpenType `calt` or `liga` feature). */
    val hasLigatures: Boolean,
    /** The font's own zero has a slash, so the slashed zero setting changes nothing in it. */
    val alwaysSlashedZero: Boolean = false,
) {
    val family: FontFamily = FontFamily(
        Font(regular, FontWeight.Normal),
        Font(bold, FontWeight.Bold),
    )
}

/** Registry of selectable code fonts. Persisted by id (`code_font_id`). */
object CodeFonts {
    val JETBRAINS_MONO = CodeFont(
        id = "jetbrains_mono",
        displayNameRes = R.string.render_code_font_jetbrains_mono,
        regular = R.font.jetbrains_mono_regular,
        bold = R.font.jetbrains_mono_bold,
        hasLigatures = true,
    )

    val IBM_PLEX_MONO = CodeFont(
        id = "ibm_plex_mono",
        displayNameRes = R.string.render_code_font_ibm_plex_mono,
        regular = R.font.ibm_plex_mono_regular,
        bold = R.font.ibm_plex_mono_bold,
        hasLigatures = false,
    )

    /** A subset: the characters the other two code fonts have, with its ligatures. Narrow. */
    val IOSEVKA = CodeFont(
        id = "iosevka",
        displayNameRes = R.string.render_code_font_iosevka,
        regular = R.font.iosevka_regular,
        bold = R.font.iosevka_bold,
        hasLigatures = true,
        alwaysSlashedZero = true,
    )

    val ALL = listOf(JETBRAINS_MONO, IBM_PLEX_MONO, IOSEVKA)
    val DEFAULT = JETBRAINS_MONO

    fun byId(id: String?): CodeFont = ALL.firstOrNull { it.id == id } ?: DEFAULT

    /** The code font that came with reading font [fontSetId]: the choice of a user who never picked one. */
    fun pairedWith(fontSetId: String?): CodeFont =
        FontSets.byId(fontSetId).let { set -> ALL.firstOrNull { it.regular == set.monoRegular } ?: DEFAULT }
}

/** Registry of selectable reading fonts. Persisted by id (`font_set_id`). */
object FontSets {
    // Classic keeps the id "source" so an existing user's persisted selection survives the rename.
    val CLASSIC = FontSet(
        id = "source",
        displayNameRes = R.string.render_reading_font_source_serif_4,
        readingRegular = R.font.source_serif_4_regular,
        readingBold = R.font.source_serif_4_bold,
        monoRegular = R.font.jetbrains_mono_regular,
        monoBold = R.font.jetbrains_mono_bold,
    )

    val BOOK = FontSet(
        id = "book",
        displayNameRes = R.string.render_reading_font_merriweather,
        readingRegular = R.font.merriweather_regular,
        readingBold = R.font.merriweather_bold,
        monoRegular = R.font.ibm_plex_mono_regular,
        monoBold = R.font.ibm_plex_mono_bold,
        hasLigatures = false,
    )

    val MODERN = FontSet(
        id = "modern",
        displayNameRes = R.string.render_reading_font_atkinson_hyperlegible,
        readingRegular = R.font.atkinson_hyperlegible_next_regular,
        readingBold = R.font.atkinson_hyperlegible_next_bold,
        monoRegular = R.font.jetbrains_mono_regular,
        monoBold = R.font.jetbrains_mono_bold,
    )

    // GitHub #39: Roboto bundled (Roboto 3 static, OFL-1.1), not the system font: Samsung and other
    // makers replace the system sans, so only the bundled file is the same on every phone.
    val ROBOTO = FontSet(
        id = "roboto",
        displayNameRes = R.string.render_font_set_roboto,
        readingRegular = R.font.roboto_regular,
        readingBold = R.font.roboto_bold,
        monoRegular = R.font.jetbrains_mono_regular,
        monoBold = R.font.jetbrains_mono_bold,
    )

    val ALL = listOf(CLASSIC, BOOK, MODERN, ROBOTO)
    val DEFAULT = CLASSIC

    // Old ids ("literata", "inter") fall back to DEFAULT after the E1 lineup swap.
    fun byId(id: String?): FontSet = ALL.firstOrNull { it.id == id } ?: DEFAULT

    /**
     * The fonts the reader, the editor and the PDF draw with: reading font [fontSetId], code font
     * [codeFontId], its zero slashed or not. With the id [CUSTOM_FONT_ID], a
     * choice is the user's own file: [customReading] or [customCode].
     */
    @Suppress("LongParameterList") // One input per font setting.
    fun of(
        fontSetId: String?,
        codeFontId: String?,
        codeSlashedZero: Boolean = false,
        customReading: CustomFont? = null,
        customCode: CustomFont? = null,
    ): FontSet {
        val bundled = byId(fontSetId).withCode(CodeFonts.byId(codeFontId))
            .copy(codeSlashedZero = codeSlashedZero)
        // A custom id with no file (never picked, or cleared) is the default font, as any unknown id is.
        val reading = customReading?.takeIf { fontSetId == CUSTOM_FONT_ID }
        val code = customCode?.takeIf { codeFontId == CUSTOM_FONT_ID }
        return bundled.copy(
            id = if (reading != null) CUSTOM_FONT_ID else bundled.id,
            readingFile = reading?.path,
            monoFile = code?.path,
            // Not known of a file, so the setting stays live.
            hasLigatures = code != null || bundled.hasLigatures,
        )
    }
}
