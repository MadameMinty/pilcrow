// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pilcrowmd.R
import com.pilcrowmd.domain.model.FontScaleRange
import com.pilcrowmd.domain.model.PdfColors
import com.pilcrowmd.domain.model.PdfMargins
import com.pilcrowmd.domain.model.ReadingWidth
import com.pilcrowmd.domain.model.StartTab
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.ui.theme.CUSTOM_FONT_ID
import com.pilcrowmd.ui.theme.CodeFont
import com.pilcrowmd.ui.theme.CodeFonts
import com.pilcrowmd.ui.theme.CustomFont
import com.pilcrowmd.ui.theme.DISABLED_ACTION_ALPHA
import com.pilcrowmd.ui.theme.FontKind
import com.pilcrowmd.ui.theme.FontSets
import com.pilcrowmd.ui.theme.HUE_TURN
import com.pilcrowmd.ui.theme.PilcrowTypography
import com.pilcrowmd.ui.theme.PreviewLineHeightMultiplier
import com.pilcrowmd.ui.theme.codeFontFeatures
import com.pilcrowmd.ui.theme.mdColors
import com.pilcrowmd.ui.theme.rotateHueOklch
import com.pilcrowmd.ui.theme.screenBase
import com.pilcrowmd.ui.theme.withAccentHue
import kotlin.math.roundToInt

/**
 * Full-screen Settings modal, reachable from the Welcome screen.
 *
 * Compact card layout grouped into APPEARANCE / INTEGRATIONS / PRO PLUGINS / ABOUT.
 * All colors come from the token layer (Safeguard 4 — no hardcoded hex).
 */
@Suppress("LongParameterList")
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    fontSetId: String = "source",
    onFontSetSelected: (String) -> Unit = {},
    codeFontId: String = CodeFonts.DEFAULT.id,
    onCodeFontSelected: (String) -> Unit = {},
    codeLigatures: Boolean = true,
    onCodeLigaturesChanged: (Boolean) -> Unit = {},
    codeSlashedZero: Boolean = false,
    onCodeSlashedZeroChanged: (Boolean) -> Unit = {},
    /** The user's own font files, offered in the font choices beside the bundled fonts. */
    customReadingFont: CustomFont? = null,
    customCodeFont: CustomFont? = null,
    /** "Choose a font file…" in a font choice: pick a file for that kind of font. */
    onChooseFontFile: (FontKind) -> Unit = {},
    previewFontScale: Float = 1.0f,
    onPreviewFontScaleChanged: (Float) -> Unit = {},
    /** S8-A159: a tablet with the file panel; false by default, so every existing golden is unchanged. */
    showReadingWidth: Boolean = false,
    readingWidth: ReadingWidth = ReadingWidth.MEDIUM,
    onReadingWidthSelected: (ReadingWidth) -> Unit = {},
    editorFontScale: Float = 1.0f,
    onEditorFontScaleChanged: (Float) -> Unit = {},
    lineNumbersEnabled: Boolean = true,
    onLineNumbersChanged: (Boolean) -> Unit = {},
    openingMode: ViewMode = ViewMode.DEFAULT_OPENING,
    onOpeningModeSelected: (ViewMode) -> Unit = {},
    wrapCodeLines: Boolean = false,
    onWrapCodeLinesChanged: (Boolean) -> Unit = {},
    indentFirstLine: Boolean = true,
    onIndentFirstLineChanged: (Boolean) -> Unit = {},
    formattingBarEnabled: Boolean = true,
    onFormattingBarChanged: (Boolean) -> Unit = {},
    fullScreenReading: Boolean = false,
    onFullScreenReadingChanged: (Boolean) -> Unit = {},
    fullScreenHybrid: Boolean = false,
    onFullScreenHybridChanged: (Boolean) -> Unit = {},
    themeMode: ThemeMode = ThemeMode.DARK,
    onThemeSelected: (ThemeMode) -> Unit = {},
    followSystemTheme: Boolean = false,
    onFollowSystemThemeSelected: () -> Unit = {},
    nightTheme: ThemeMode = ThemeMode.DARK,
    onNightThemeSelected: (ThemeMode) -> Unit = {},
    /** Settings > Theme > Hue, in degrees. Null shows no Hue row, as every golden before it has. */
    accentHue: Int? = null,
    /** The Hue slider moved: show the hue, do not store it yet. */
    onAccentHueChange: (Int) -> Unit = {},
    /** The Hue slider let go, or Default tapped: store the hue. */
    onAccentHueSelected: (Int) -> Unit = {},
    confirmExit: Boolean = true,
    onConfirmExitChanged: (Boolean) -> Unit = {},
    pdfColors: PdfColors = PdfColors.LIGHT_FOR_PRINTING,
    onPdfColorsSelected: (PdfColors) -> Unit = {},
    pdfMargins: PdfMargins = PdfMargins.NORMAL,
    onPdfMarginsSelected: (PdfMargins) -> Unit = {},
    /** S8-A171: false in a build without the file panel, which has no tabs to start on. */
    showStartTab: Boolean = true,
    startTab: StartTab = StartTab.RECENT,
    onStartTabSelected: (StartTab) -> Unit = {},
    appLanguage: AppLanguage = AppLanguage.SYSTEM,
    onAppLanguageSelected: (AppLanguage) -> Unit = {},
    appVersion: String = "",
    /** M-176: Google Play installed the app. False by default, so every existing golden is unchanged. */
    showRateCard: Boolean = false,
    onRate: () -> Unit = {},
    onClose: () -> Unit = {},
    onOpenLicenses: () -> Unit = {},
    /** Unused while the Email us card is commented out. */
    @Suppress("UnusedParameter") onEmailUs: () -> Unit = {},
    onReportIssue: () -> Unit = {},
    onOpenUpstream: () -> Unit = {},
    /** The Annotations section ([AnnotationsSettings]), above Feedback. Null shows none, as every golden has it. */
    annotations: (@Composable () -> Unit)? = null,
    /** "Reset hints", the last row above Feedback. Null shows none, as every golden has it. */
    onResetHints: (() -> Unit)? = null,
    /** Opens the tip page; the About card shows its tip box only when this is given (no golden has it). */
    onLeaveTip: (() -> Unit)? = null,
) {
    val c = mdColors()
    val screenTitle = stringResource(R.string.settings_title)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.primaryBackground)
            // M-309: TalkBack speaks the pane title when the screen appears.
            .semantics { paneTitle = screenTitle }
            .systemBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        // Header — title + subtitle, circular close button.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = screenTitle,
                    style = PilcrowTypography.h3Style,
                    color = c.primaryText,
                )
                Text(
                    text = stringResource(R.string.settings_subtitle),
                    color = c.secondaryText,
                    fontSize = 12.sp,
                )
            }
            ButtonName(stringResource(R.string.settings_close)) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(c.secondarySurface)
                        // M-307: without a role TalkBack reads "Close Settings" and nothing to say it acts.
                        .clickable(role = Role.Button) { onClose() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.settings_close),
                        tint = c.primaryText,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ───────────── APPEARANCE ─────────────
        SettingsSectionLabel(stringResource(R.string.settings_section_appearance))

        SettingsCard {
            LanguageRow(appLanguage = appLanguage, onAppLanguageSelected = onAppLanguageSelected)
        }

        CardGap()
        SettingsCard {
            SettingsCardTitle(stringResource(R.string.settings_theme))
            Spacer(Modifier.height(8.dp))
            // S8-A116: Follow system sits above the fixed themes; one radio group for TalkBack.
            Column(modifier = Modifier.selectableGroup()) {
                ThemeOption(
                    icon = Icons.Outlined.BrightnessAuto,
                    label = stringResource(R.string.settings_theme_follow_system),
                    selected = followSystemTheme,
                    onClick = onFollowSystemThemeSelected,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OptionGroup(
                    choices = THEME_CHOICES,
                    selected = themeMode.takeUnless { followSystemTheme },
                    onSelected = onThemeSelected,
                )
            }
            if (followSystemTheme) {
                Spacer(Modifier.height(14.dp))
                SettingsCardTitle(stringResource(R.string.settings_theme_at_night))
                Spacer(Modifier.height(8.dp))
                OptionGroup(
                    choices = NIGHT_THEME_CHOICES,
                    selected = nightTheme,
                    onSelected = onNightThemeSelected,
                    modifier = Modifier.selectableGroup(),
                )
            }
            if (accentHue != null) {
                Spacer(Modifier.height(6.dp))
                HueRow(hue = accentHue, onChange = onAccentHueChange, onSelected = onAccentHueSelected)
            }
        }

        CardGap()
        PdfCard(pdfColors, onPdfColorsSelected, pdfMargins, onPdfMarginsSelected)

        CardGap()
        SettingsCard {
            val ownReadingFont = customReadingFont?.let { DialogChoice(CUSTOM_FONT_ID, it.name, it.family) }
            FontRow(
                title = stringResource(R.string.settings_reading_font),
                fonts = FontSets.ALL.map { DialogChoice(it.id, stringResource(it.displayNameRes), it.readingFamily) } +
                    listOfNotNull(ownReadingFont),
                selectedId = fontSetId,
                onSelected = onFontSetSelected,
                onChooseFile = { onChooseFontFile(FontKind.READING) },
            )
            Spacer(Modifier.height(8.dp))
            SizeControl(
                name = stringResource(R.string.settings_reading_text_size),
                scale = previewFontScale,
                onChange = onPreviewFontScaleChanged,
            )
            Spacer(Modifier.height(8.dp))
            // Live sample in the selected reading font, sized and line-spaced as Read mode's prose.
            FontSizeSample(
                text = "Sphinx of black quartz, judge my vow!",
                family = ownReadingFont?.family?.takeIf { fontSetId == CUSTOM_FONT_ID }
                    ?: FontSets.byId(fontSetId).readingFamily,
                sizeSp = PilcrowTypography.PROSE_BODY_FONT_SIZE_SP * previewFontScale,
                lineSpacingMultiplier = PreviewLineHeightMultiplier,
            )
            Spacer(Modifier.height(4.dp))
            // F51: how a paragraph starts, with the reading font it is drawn in.
            SwitchRow(
                title = stringResource(R.string.settings_indent_first_line),
                summary = stringResource(R.string.settings_indent_first_line_summary),
                checked = indentFirstLine,
                onCheckedChange = onIndentFirstLineChanged,
            )
        }

        // S8-A159: the tablet reader's text column. Hidden, not greyed, where it would change nothing.
        if (showReadingWidth) {
            CardGap()
            SettingsCard {
                SettingsCardTitle(stringResource(R.string.settings_reading_width))
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    READING_WIDTH_CHOICES.forEach { (width, labelRes) ->
                        ChoicePill(
                            label = stringResource(labelRes),
                            selected = width == readingWidth,
                            onClick = { onReadingWidthSelected(width) },
                        )
                    }
                }
            }
        }

        // Everything about code in one card: its font, its size with a sample, ligatures, line numbers.
        CardGap()
        SettingsCard {
            val codeFont = CodeFonts.byId(codeFontId)
            // The user's own code font: nothing is known of its ligatures or zero, so both switches stay live.
            val ownCodeFont = customCodeFont?.let { DialogChoice(CUSTOM_FONT_ID, it.name, it.family) }
            FontRow(
                title = stringResource(R.string.settings_code_font),
                fonts = CodeFonts.ALL.map { DialogChoice(it.id, stringResource(it.displayNameRes), it.family) } +
                    listOfNotNull(ownCodeFont),
                selectedId = codeFontId,
                onSelected = onCodeFontSelected,
                onChooseFile = { onChooseFontFile(FontKind.CODE) },
            )
            Spacer(Modifier.height(8.dp))
            SizeControl(
                name = stringResource(R.string.settings_edit_text_size),
                scale = editorFontScale,
                onChange = onEditorFontScaleChanged,
            )
            Spacer(Modifier.height(8.dp))
            // Live sample in the selected mono font, sized to the editor scale; its zero and punctuation show how
            // distinct 0 ( ) ; / & ? read at that size, <- whether ligatures are drawn, and 0 its slash.
            FontSizeSample(
                text = "let answer = (42 + 0); // <- & question?",
                family = ownCodeFont?.family?.takeIf { codeFontId == CUSTOM_FONT_ID } ?: codeFont.family,
                sizeSp = PilcrowTypography.CODE_BLOCK_FONT_SIZE_SP * editorFontScale,
                fontFeatureSettings = codeFontFeatures(codeLigatures, codeSlashedZero),
            )
            Spacer(Modifier.height(4.dp))
            CodeLigaturesRow(
                stored = codeLigatures,
                available = codeFont.hasLigatures,
                onCheckedChange = onCodeLigaturesChanged,
            )
            CodeSlashedZeroRow(codeSlashedZero, codeFont, onCodeSlashedZeroChanged)
            SwitchRow(
                title = stringResource(R.string.settings_line_numbers),
                summary = stringResource(R.string.settings_line_numbers_summary),
                checked = lineNumbersEnabled,
                onCheckedChange = onLineNumbersChanged,
            )
        }

        // M-90: a setting, not a per-session toggle. That distinction was made in public when the
        // request was accepted, and it is what makes this worth building at all: a toggle would
        // still be a tap on every file, which is the thing being complained about. Widened from an
        // Edit switch to the three modes once Hybrid existed.
        CardGap()
        SettingsCard {
            SettingsCardTitle(stringResource(R.string.settings_opening_mode))
            Text(
                text = stringResource(R.string.settings_opening_mode_summary),
                color = c.secondaryText,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(8.dp))
            OptionGroup(
                choices = OPENING_MODE_CHOICES,
                selected = openingMode,
                onSelected = onOpeningModeSelected,
                modifier = Modifier.selectableGroup(),
            )
        }

        // M-217: the editor's formatting bar, on by default.
        CardGap()
        SettingsCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = formattingBarEnabled,
                        role = Role.Switch,
                        onValueChange = onFormattingBarChanged,
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    SettingsCardTitle(stringResource(R.string.settings_formatting_bar))
                    Text(
                        text = stringResource(R.string.settings_formatting_bar_summary),
                        color = c.secondaryText,
                        fontSize = 12.sp,
                    )
                }
                SettingSwitch(formattingBarEnabled)
            }
        }

        CardGap()
        // M-134: a setting, default OFF, because issue #8 asked for both behaviours — wrapping, and
        // keeping side-scroll. The default was promised in public; it is not a tuning knob.
        SettingsCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = wrapCodeLines, role = Role.Switch, onValueChange = onWrapCodeLinesChanged),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    SettingsCardTitle(stringResource(R.string.settings_wrap_code_lines))
                    Text(
                        text = stringResource(R.string.settings_wrap_code_lines_summary),
                        color = c.secondaryText,
                        fontSize = 12.sp,
                    )
                }
                SettingSwitch(wrapCodeLines)
            }
        }

        CardGap()
        // S8-A41: off by default, so reading looks exactly as before until the reader asks. One card says
        // what full screen does; under it a switch for Read and one for Hybrid, each off by default.
        SettingsCard {
            SettingsCardTitle(stringResource(R.string.settings_full_screen))
            Text(
                text = stringResource(R.string.settings_full_screen_summary),
                color = c.secondaryText,
                fontSize = 12.sp,
            )
            FullScreenSwitchRow(
                mode = stringResource(R.string.settings_full_screen_in_read),
                checked = fullScreenReading,
                onCheckedChange = onFullScreenReadingChanged,
            )
            FullScreenSwitchRow(
                mode = stringResource(R.string.settings_full_screen_in_hybrid),
                checked = fullScreenHybrid,
                onCheckedChange = onFullScreenHybridChanged,
            )
            // Holds for both switches, so it belongs to neither: TalkBack reads it once, after them.
            Text(
                text = stringResource(R.string.settings_full_screen_reading_hint),
                color = c.secondaryText,
                fontSize = 12.sp,
            )
        }

        if (annotations != null) {
            Spacer(Modifier.height(18.dp))
            annotations()
        }

        if (onResetHints != null) {
            Spacer(Modifier.height(18.dp))
            SettingsCard { ResetHintsRow(onResetHints) }
        }

        Spacer(Modifier.height(18.dp))

        // ───────────── GENERAL ─────────────
        SettingsSectionLabel(stringResource(R.string.settings_section_general))
        if (showStartTab) StartTabCard(startTab, onStartTabSelected)
        // S8-A120 (#20): on by default, so Back at the root behaves as before until the user asks.
        SettingsCard {
            SwitchRow(
                title = stringResource(R.string.settings_confirm_exit),
                summary = stringResource(R.string.settings_confirm_exit_summary),
                checked = confirmExit,
                onCheckedChange = onConfirmExitChanged,
            )
        }

        Spacer(Modifier.height(18.dp))

        // ───────────── FEEDBACK ─────────────
        SettingsSectionLabel(stringResource(R.string.settings_section_feedback))
        // Hedera: hidden, since the address is upstream's. Restoring it needs the Icons.Outlined.MailOutline import.
        // InfoCard(
        //     leadingIcon = Icons.Outlined.MailOutline,
        //     title = stringResource(R.string.settings_email_us),
        //     subtitle = stringResource(R.string.settings_email_us_summary),
        //     onClick = onEmailUs,
        //     trailing = {
        //         Icon(
        //             imageVector = Icons.Outlined.OpenInNew,
        //             contentDescription = null,
        //             tint = c.secondaryText,
        //             modifier = Modifier.size(20.dp),
        //         )
        //     },
        // )
        // CardGap()
        InfoCard(
            leadingIcon = Icons.Outlined.BugReport,
            title = stringResource(R.string.settings_report_issue),
            subtitle = stringResource(R.string.settings_report_issue_summary),
            onClick = onReportIssue,
            trailing = {
                Icon(
                    imageVector = Icons.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = c.secondaryText,
                    modifier = Modifier.size(20.dp),
                )
            },
        )
        // M-176: Play installs only (the gate is decided on the device, never in the build — the
        // Play, F-Droid and GitHub builds are the same bytes). Opens the store listing; no network.
        if (showRateCard) {
            CardGap()
            InfoCard(
                leadingIcon = Icons.Outlined.StarOutline,
                title = stringResource(R.string.settings_rate),
                subtitle = stringResource(R.string.store_rating_ask),
                onClick = onRate,
                trailing = {
                    Icon(
                        imageVector = Icons.Outlined.OpenInNew,
                        contentDescription = null,
                        tint = c.secondaryText,
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
        }

        Spacer(Modifier.height(18.dp))

        // ───────────── ABOUT ─────────────
        AboutCard(
            appVersion = appVersion,
            onOpenLicenses = onOpenLicenses,
            onOpenUpstream = onOpenUpstream,
            onLeaveTip = onLeaveTip,
        )

        Spacer(Modifier.height(16.dp))
    }
}

/** The tip jar, in its own colours, and "Leave a tip": opens the tip page in the browser. */
@Composable
private fun TipBox(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = mdColors()
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(c.primaryBackground)
            .border(1.dp, c.toolbarBorder, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_tip_jar),
            contentDescription = null,
            modifier = Modifier.size(40.dp),
        )
        Text(
            text = stringResource(R.string.settings_leave_tip),
            color = c.primaryText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

// ── Building blocks ────────────────────────────────────────────────────────

@Composable
internal fun SettingsSectionLabel(text: String) {
    val c = mdColors()
    Text(
        text = text.uppercase(),
        color = c.secondaryText,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        modifier = Modifier
            .padding(start = 4.dp, bottom = 6.dp)
            .semantics { heading() },
    )
}

@Composable
internal fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val c = mdColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.secondarySurface)
            .border(1.dp, c.toolbarBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        content = content,
    )
}

@Composable
private fun CardGap() = Spacer(Modifier.height(8.dp))

/** One mode's full-screen switch: the whole row is the switch, named by its [mode]. */
@Composable
private fun FullScreenSwitchRow(mode: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val c = mdColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = mode, color = c.primaryText, fontSize = 14.sp, modifier = Modifier.weight(1f))
        SettingSwitch(checked)
    }
}

/** A switch setting inside a card that holds more than it: the whole row is the switch. */
@Composable
private fun SwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = mdColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .alpha(if (enabled) 1f else DISABLED_ACTION_ALPHA),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            SettingsCardTitle(title)
            Text(text = summary, color = c.secondaryText, fontSize = 12.sp)
        }
        SettingSwitch(checked)
    }
}

/**
 * The small switch every switch row draws; the row, not the switch, takes the tap. The on thumb takes
 * the page colour, so it stands out from the accent track in every theme.
 */
@Composable
private fun SettingSwitch(checked: Boolean) {
    val c = mdColors()
    Switch(
        checked = checked,
        onCheckedChange = null,
        modifier = Modifier.scale(0.8f),
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.primaryBackground,
            checkedTrackColor = c.accent,
            uncheckedThumbColor = c.secondaryText,
            uncheckedTrackColor = c.secondarySurface,
        ),
    )
}

@Composable
internal fun SettingsCardTitle(text: String) {
    val c = mdColors()
    Text(
        text = text,
        color = c.primaryText,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
    )
}

/** The Language card (languages spec D1): the current choice, opening [LanguageDialog] on tap. */
@Composable
private fun LanguageRow(appLanguage: AppLanguage, onAppLanguageSelected: (AppLanguage) -> Unit) {
    val c = mdColors()
    var dialogOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) { dialogOpen = true },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            SettingsCardTitle(stringResource(R.string.settings_language))
            Text(text = appLanguage.label(), color = c.secondaryText, fontSize = 12.sp)
        }
        ChoicesMark()
    }
    if (dialogOpen) {
        LanguageDialog(
            selected = appLanguage,
            onSelected = onAppLanguageSelected,
            onDismiss = { dialogOpen = false },
        )
    }
}

private val PDF_COLORS_CHOICES = listOf(
    PdfColors.LIGHT_FOR_PRINTING to R.string.settings_pdf_colors_light,
    PdfColors.MATCH_APP_THEME to R.string.settings_pdf_colors_theme,
)

private val PDF_MARGINS_CHOICES = listOf(
    PdfMargins.NORMAL to R.string.settings_pdf_margins_normal,
    PdfMargins.NARROW to R.string.settings_pdf_margins_narrow,
)

/** The panel's own tab names, so the setting and the tab it opens always read the same. */
private val START_TAB_CHOICES = listOf(
    StartTab.RECENT to R.string.file_panel_tab_recent,
    StartTab.FAVORITES to R.string.file_panel_tab_favorites,
    StartTab.MY_FOLDERS to R.string.file_panel_tab_folders,
    StartTab.ANNOTATIONS to R.string.annotations_title,
    StartTab.LAST_USED to R.string.settings_start_tab_last_used,
)

/** The Start tab card and the gap under it. */
@Composable
private fun StartTabCard(startTab: StartTab, onSelected: (StartTab) -> Unit) {
    SettingsCard {
        ChoiceRow(stringResource(R.string.settings_start_tab), START_TAB_CHOICES, startTab, onSelected)
    }
    CardGap()
}

/** How exported PDFs look. The rows leave out "PDF", which the card says; their dialogs say it. */
@Composable
private fun PdfCard(
    colors: PdfColors,
    onColorsSelected: (PdfColors) -> Unit,
    margins: PdfMargins,
    onMarginsSelected: (PdfMargins) -> Unit,
) {
    SettingsCard {
        SettingsCardTitle(stringResource(R.string.settings_pdf))
        ChoiceRow(
            title = stringResource(R.string.settings_pdf_colors_row),
            choices = PDF_COLORS_CHOICES,
            selected = colors,
            onSelected = onColorsSelected,
            dialogTitle = stringResource(R.string.settings_pdf_colors),
        )
        ChoiceRow(
            title = stringResource(R.string.settings_pdf_margins_row),
            choices = PDF_MARGINS_CHOICES,
            selected = margins,
            onSelected = onMarginsSelected,
            dialogTitle = stringResource(R.string.settings_pdf_margins),
        )
    }
}

/** [ChoiceRow] for a few fixed choices, each with its label. */
@Composable
private fun <T> ChoiceRow(
    title: String,
    choices: List<Pair<T, Int>>,
    selected: T,
    onSelected: (T) -> Unit,
    dialogTitle: String = title,
) {
    val labelled = choices.map { (value, labelRes) -> DialogChoice(value, stringResource(labelRes)) }
    ChoiceRow(title, labelled, selected, onSelected, action = null, dialogTitle = dialogTitle)
}

/**
 * Settings > Theme > Hue: a slider whose track is the theme's accent at every hue round the circle, and
 * whose thumb is the accent now. "Default", shown only off 0, puts the theme's own color back. The hue
 * shows while the slider moves ([onChange]) and is stored when it is let go ([onSelected]).
 */
@OptIn(ExperimentalMaterial3Api::class) // Slider's thumb and track slots
@Composable
private fun HueRow(hue: Int, onChange: (Int) -> Unit, onSelected: (Int) -> Unit) {
    val c = mdColors()
    // A scheme that is no screen theme's turn cannot be turned again: its accent alone turns instead.
    val base = c.screenBase()
    val track = remember(base ?: c) {
        Brush.horizontalGradient(
            (0..HUE_TURN step HUE_TRACK_STEP).map { stop ->
                base?.withAccentHue(stop)?.accent ?: c.accent.rotateHueOklch(stop - c.accentHue)
            },
        )
    }
    // The last value moved to, stored when the slider is let go; a recomposition may not have run in between.
    var moved by remember { mutableStateOf<Int?>(null) }
    // "Default" goes away once tapped; focus moves to the slider first, so TalkBack keeps its place.
    val sliderFocus = remember { FocusRequester() }
    val label = stringResource(R.string.settings_theme_hue)
    val degrees = "$hue°"
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { SettingsCardTitle(label) }
        if (hue != 0) {
            val resetDescription = stringResource(R.string.settings_theme_hue_reset_description)
            Text(
                text = stringResource(R.string.settings_theme_hue_default),
                color = c.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) {
                        sliderFocus.requestFocus()
                        onSelected(0)
                    }
                    .semantics { contentDescription = resetDescription } // the Hue title is a node of its own
                    .wrapContentHeight()
                    .padding(horizontal = 8.dp),
            )
        }
    }
    Slider(
        value = hue.toFloat(),
        onValueChange = { value ->
            val degreesNow = value.roundToInt() % HUE_TURN
            moved = degreesNow
            onChange(degreesNow)
        },
        onValueChangeFinished = {
            moved?.let(onSelected)
            moved = null
        },
        valueRange = 0f..(HUE_TURN - 1).toFloat(),
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .focusRequester(sliderFocus)
            .semantics {
                contentDescription = label
                stateDescription = degrees
            },
        thumb = {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(c.accent)
                    .border(2.dp, c.primaryText, CircleShape),
            )
        },
        track = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(track),
            )
        },
    )
}

/** Degrees between two stops of the Hue slider's track; the stops run from 0 to a whole turn. */
private const val HUE_TRACK_STEP = 15

/** One option of a radio-style card row: an icon, a label and the value it stands for. */
private class Choice<T>(val icon: ImageVector, @StringRes val labelRes: Int, val value: T)

// AMOLED's solid disc tells it from Dark's crescent without a letter, so it reads the same in every language.
private val THEME_CHOICES = listOf(
    Choice(Icons.Outlined.DarkMode, R.string.settings_theme_dark, ThemeMode.DARK),
    Choice(Icons.Filled.Circle, R.string.settings_theme_amoled, ThemeMode.AMOLED),
    Choice(Icons.Outlined.LightMode, R.string.settings_theme_light, ThemeMode.LIGHT),
)

/** S8-A116: the themes Follow system can use at night. */
private val NIGHT_THEME_CHOICES = THEME_CHOICES.filter { it.value != ThemeMode.LIGHT }

// The same words and icons as the toolbar's mode button, so the setting and the button match.
private val OPENING_MODE_CHOICES = listOf(
    Choice(Icons.AutoMirrored.Outlined.MenuBook, R.string.toolbar_read, ViewMode.READER),
    Choice(Icons.Outlined.EditNote, R.string.toolbar_edit, ViewMode.EDITOR),
    Choice(Icons.Outlined.HistoryEdu, R.string.toolbar_hybrid, ViewMode.HYBRID),
)

/** Brings the one-time hints back: each shows once more, where it did the first time. */
@Composable
private fun ResetHintsRow(onResetHints: () -> Unit) {
    val c = mdColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onResetHints),
        verticalArrangement = Arrangement.Center,
    ) {
        SettingsCardTitle(stringResource(R.string.settings_reset_hints))
        Text(text = stringResource(R.string.settings_reset_hints_summary), color = c.secondaryText, fontSize = 12.sp)
    }
}

/** The mark at the end of a row that opens a list of choices: a small triangle in the accent color. */
@Composable
private fun ChoicesMark() {
    Icon(
        imageVector = Icons.Filled.ArrowDropDown,
        contentDescription = null,
        tint = mdColors().accent,
        modifier = Modifier.size(28.dp),
    )
}

/**
 * A setting with a few named choices: [title] over the current choice's label, and a [ChoiceDialog]
 * on tap, named [dialogTitle]. With [action], the dialog's last row.
 */
@Suppress("LongParameterList") // The row, its dialog and the dialog's extras.
@Composable
private fun <T> ChoiceRow(
    title: String,
    choices: List<DialogChoice<T>>,
    selected: T,
    onSelected: (T) -> Unit,
    action: Pair<String, () -> Unit>? = null,
    dialogTitle: String = title,
) {
    val c = mdColors()
    var dialogOpen by remember { mutableStateOf(false) }
    val current = choices.firstOrNull { it.value == selected } ?: choices.first()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) { dialogOpen = true },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            SettingsCardTitle(title)
            Text(text = current.label, color = c.secondaryText, fontFamily = current.family, fontSize = 12.sp)
        }
        ChoicesMark()
    }
    if (dialogOpen) {
        ChoiceDialog(
            title = dialogTitle,
            choices = choices,
            selected = current.value,
            onSelected = onSelected,
            onDismiss = { dialogOpen = false },
            action = action,
        )
    }
}

/**
 * M-92: the options sit in one row. When a label would not fit beside its
 * icon in its share of the row (large system font, narrow screen), the options' padding shrinks; a
 * label still too wide shrinks to fit rather than break mid-word. A null [selected] selects none.
 *
 * The group does not make a radio group of its own: the caller passes `Modifier.selectableGroup()` in
 * [modifier], or wraps it in a group that holds more options (the Theme card's Follow system), so
 * TalkBack never sees a group nested in a group.
 */
@Composable
private fun <T> OptionGroup(
    choices: List<Choice<T>>,
    selected: T?,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = LocalTextStyle.current.merge(TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium))
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val labels = choices.map { stringResource(it.labelRes) }
        val widestLabelPx = labels.maxOf { measurer.measure(it, labelStyle).size.width }
        val gapsPx = with(density) { ((choices.size - 1) * 8).dp.toPx() }
        val sharePx = (constraints.maxWidth - gapsPx) / choices.size
        fun roomPx(padding: OptionPadding) = sharePx - with(density) { padding.aroundLabel.toPx() }
        val padding = if (widestLabelPx <= roomPx(OptionPadding.NORMAL)) OptionPadding.NORMAL else OptionPadding.TIGHT
        // A label still too wide shrinks to fit: a single word such as AMOLED must not break.
        val labelScale = (roomPx(padding) / widestLabelPx).coerceIn(0f, 1f)
        // The options share the tallest one's height, so a label that wraps does not leave one taller.
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            choices.forEach { choice ->
                ThemeOption(
                    icon = choice.icon,
                    padding = padding,
                    labelScale = labelScale,
                    label = stringResource(choice.labelRes),
                    selected = selected == choice.value,
                    onClick = { onSelected(choice.value) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

/** The height of a theme, opening mode or font choice: short of the 48 dp touch target, for a compact card. */
private val CHOICE_MIN_HEIGHT = 42.dp

private val OPTION_ICON_SIZE = 16.dp
private val OPTION_BORDER = 1.dp

/** The room at the [sides] of a [ThemeOption] and between its icon and its label ([gap]). */
private enum class OptionPadding(val sides: Dp, val gap: Dp) {
    NORMAL(sides = 12.dp, gap = 8.dp),
    TIGHT(sides = 5.dp, gap = 5.dp),
    ;

    /** Everything beside the label: the icon, the paddings and the border. */
    val aroundLabel: Dp get() = OPTION_ICON_SIZE + gap + (sides + OPTION_BORDER) * 2
}

/** A theme or opening mode choice card (icon + label, optional "coming soon" subtitle). */
@Suppress("LongParameterList")
@Composable
private fun ThemeOption(
    icon: ImageVector,
    label: String,
    labelScale: Float = 1f,
    padding: OptionPadding = OptionPadding.NORMAL,
    selected: Boolean,
    enabled: Boolean = true,
    subtitle: String? = null,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = mdColors()
    val contentColor = when {
        !enabled -> c.secondaryText.copy(alpha = 0.6f)
        selected -> c.accent
        else -> c.primaryText
    }
    val borderColor = if (selected) c.accent else c.border
    Row(
        modifier = modifier
            // M-92: a minimum, not a fixed height, so a label that wraps at a large font size
            // grows the option instead of being cut off.
            .heightIn(min = CHOICE_MIN_HEIGHT)
            .clip(RoundedCornerShape(9.dp))
            .background(
                if (selected) c.accent.copy(alpha = 0.12f) else c.primaryBackground,
            )
            .border(OPTION_BORDER, borderColor, RoundedCornerShape(9.dp))
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = padding.sides),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(padding.gap, Alignment.CenterHorizontally),
    ) {
        Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(OPTION_ICON_SIZE))
        Column {
            Text(
                text = label,
                color = contentColor,
                fontSize = 13.sp * labelScale,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
            if (subtitle != null) {
                Text(text = subtitle, color = c.secondaryText.copy(alpha = 0.7f), fontSize = 10.sp)
            }
        }
    }
}

/** S8-A159: the Reading width choices, in the order shown. */
private val READING_WIDTH_CHOICES = listOf(
    ReadingWidth.NARROW to R.string.settings_reading_width_narrow,
    ReadingWidth.MEDIUM to R.string.settings_reading_width_medium,
    ReadingWidth.WIDE to R.string.settings_reading_width_wide,
)

/** A selectable pill, one of a row that shares its width. */
@Composable
private fun RowScope.ChoicePill(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = mdColors()
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            // A floor, not a fixed height: at large system font scales the label outgrows 34 dp
            // and a fixed box cut it off at the bottom.
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) c.accent else c.primaryBackground)
            .border(
                1.dp,
                if (selected) c.accent else c.border,
                RoundedCornerShape(9.dp),
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            // Breathing room once the label outgrows the floor; inert at 1.0 (label is centred).
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) c.primaryBackground else c.primaryText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

private const val PERCENT = 100
private const val SCALE_MIN_PCT = (FontScaleRange.MIN * PERCENT).toInt()
private const val SCALE_MAX_PCT = (FontScaleRange.MAX * PERCENT).toInt()
private const val STEP_PCT = 5

/**
 * Scale as a clean integer percent. `roundToInt` (not `toInt`) — 1.05f is really
 * ~1.0499999, so truncation produced "104"; rounding gives 105.
 */
internal fun scaleToPercent(scale: Float): Int = (scale * PERCENT).roundToInt()

/**
 * Step the scale by [deltaPct] off its nearest 5% stop, clamped to range, in integer-percent
 * space so A−/A+ always land on …95, 100, 105, 110… (no float drift).
 */
internal fun steppedScale(scale: Float, deltaPct: Int): Float {
    val nearestFivePct = (scaleToPercent(scale).toFloat() / STEP_PCT).roundToInt() * STEP_PCT
    return (nearestFivePct + deltaPct).coerceIn(SCALE_MIN_PCT, SCALE_MAX_PCT).toFloat() / PERCENT
}

/**
 * Small-A / slider / big-A with a live % readout. The A glyphs step the value. [name] is what the
 * slider sets ("Reading text size"): it has no title of its own on screen, so TalkBack reads this.
 */
@Composable
private fun SizeControl(name: String, scale: Float, onChange: (Float) -> Unit) {
    val c = mdColors()
    val smallerText = stringResource(R.string.settings_smaller_text)
    val largerText = stringResource(R.string.settings_larger_text)
    val percentText = stringResource(R.string.settings_percent, scaleToPercent(scale))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ButtonName(smallerText) {
            Text(
                text = "A",
                color = c.secondaryText,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onChange(steppedScale(scale, -5)) }
                    .clearAndSetSemantics { contentDescription = smallerText }
                    .padding(4.dp),
            )
        }
        Slider(
            value = scale,
            onValueChange = { onChange((it * 100f).roundToInt() / 100f) }, // snap to whole-% steps
            valueRange = FontScaleRange.MIN..FontScaleRange.MAX,
            // One stop per whole percent of the range; 100% lands exactly on the grid.
            steps = SCALE_MAX_PCT - SCALE_MIN_PCT - 1,
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
                .padding(horizontal = 4.dp)
                // Speak the percent the readout shows, not the fraction of the range.
                .semantics {
                    contentDescription = name
                    stateDescription = percentText
                },
            colors = SliderDefaults.colors(
                thumbColor = c.accent,
                activeTrackColor = c.accent,
                inactiveTrackColor = c.border,
                // 151 stops are too close to read as marks; they merge into a line.
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
        ButtonName(largerText) {
            Text(
                text = "A",
                color = c.secondaryText,
                fontSize = 19.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onChange(steppedScale(scale, +5)) }
                    .clearAndSetSemantics { contentDescription = largerText }
                    .padding(4.dp),
            )
        }
        Box(
            modifier = Modifier
                .padding(horizontal = 10.dp)
                .width(1.dp)
                .height(18.dp)
                .background(c.border),
        )
        Text(
            text = percentText,
            color = c.accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            // A floor, not a fixed width: at large system font scales "100%" is wider than 40 dp
            // and wrapped into "10" / "0%". The slider (weight 1f) gives way instead.
            modifier = Modifier.widthIn(min = 40.dp),
        )
    }
}

/**
 * A live preview under a SizeControl, rendered in [family] at [sizeSp] so the user can judge the
 * chosen size in place while dragging the slider. Never cut: it wraps when the size, the font or the
 * system font scale makes it wider than the card. Color from the token layer (Safeguard 4).
 *
 * With [lineSpacingMultiplier], wrapped lines sit as a TextView spaces them with that multiplier: the
 * font's own line height times it, the extra space below each line but the last.
 */
@Composable
private fun FontSizeSample(
    text: String,
    family: FontFamily,
    sizeSp: Float,
    lineSpacingMultiplier: Float? = null,
    fontFeatureSettings: String? = null,
) {
    val style = TextStyle(fontFamily = family, fontSize = sizeSp.sp, fontFeatureSettings = fontFeatureSettings)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val lineHeight = if (lineSpacingMultiplier == null) {
        TextUnit.Unspecified
    } else {
        // One line's height with no line height set is the font's ascent to descent, as in a TextView.
        // As a multiple of the font size (em), so no sp conversion, non-linear at large font scales,
        // comes between the measured and the drawn size.
        val naturalPerEm = remember(style, density) {
            measurer.measure(text = "A", style = style).size.height / with(density) { style.fontSize.toPx() }
        }
        (naturalPerEm * lineSpacingMultiplier).em
    }
    Text(
        text = text,
        style = style.copy(
            color = mdColors().primaryText,
            lineHeight = lineHeight,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Top, LineHeightStyle.Trim.LastLineBottom),
        ),
    )
}

/**
 * A font choice: the bundled [fonts] under their own names, each drawn in its font, the user's own
 * font if there is one, and a last row that picks a font file.
 */
@Composable
private fun FontRow(
    title: String,
    fonts: List<DialogChoice<String>>,
    selectedId: String,
    onSelected: (String) -> Unit,
    onChooseFile: () -> Unit,
) {
    ChoiceRow(
        title = title,
        choices = fonts,
        selected = selectedId,
        onSelected = onSelected,
        action = stringResource(R.string.settings_font_choose_file) to onChooseFile,
    )
}

/** The slashed zero switch. For a font whose zero always has a slash it is on, disabled, and says so. */
@Composable
private fun CodeSlashedZeroRow(stored: Boolean, codeFont: CodeFont, onCheckedChange: (Boolean) -> Unit) {
    SwitchRow(
        title = stringResource(R.string.settings_code_slashed_zero),
        summary = if (codeFont.alwaysSlashedZero) {
            stringResource(R.string.settings_code_slashed_zero_always, stringResource(codeFont.displayNameRes))
        } else {
            stringResource(R.string.settings_code_slashed_zero_summary)
        },
        checked = stored || codeFont.alwaysSlashedZero,
        enabled = !codeFont.alwaysSlashedZero,
        onCheckedChange = onCheckedChange,
    )
}

/**
 * GitHub #53: the "Code ligatures" switch. A code font without ligatures ([available] false) shows it off and
 * disabled with the reason in place of the summary; the stored choice is not touched, so another font gives it
 * back.
 */
@Composable
private fun CodeLigaturesRow(stored: Boolean, available: Boolean, onCheckedChange: (Boolean) -> Unit) {
    SwitchRow(
        title = stringResource(R.string.settings_code_ligatures),
        summary = stringResource(
            if (available) R.string.settings_code_ligatures_summary else R.string.settings_code_ligatures_none,
        ),
        checked = stored && available,
        enabled = available,
        onCheckedChange = onCheckedChange,
    )
}

/** A generic icon + title + subtitle row card with an optional trailing slot. */
@Composable
private fun InfoCard(
    leadingIcon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = mdColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.secondarySurface)
            .border(1.dp, c.toolbarBorder, RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button) { onClick() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = c.accent,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            SettingsCardTitle(title)
            Text(text = subtitle, color = c.secondaryText, fontSize = 12.sp)
        }
        if (trailing != null) trailing()
    }
}

/** Proper names in the About card's credit line; not translated. */
private const val UPSTREAM_APP_NAME = "PilcrowMD"
private const val UPSTREAM_AUTHOR = "pleree"

/** "Based on PilcrowMD by pleree": the app name styled as a link; the whole line opens upstream's listing. */
@Composable
private fun BasedOnUpstreamLine(onOpenUpstream: () -> Unit) {
    val c = mdColors()
    val line = stringResource(R.string.settings_about_based_on, UPSTREAM_APP_NAME, UPSTREAM_AUTHOR)
    val start = line.indexOf(UPSTREAM_APP_NAME)
    val styled = buildAnnotatedString {
        append(line)
        if (start >= 0) {
            addStyle(
                SpanStyle(color = c.accent, textDecoration = TextDecoration.Underline),
                start,
                start + UPSTREAM_APP_NAME.length,
            )
        }
    }
    Text(
        text = styled,
        color = c.secondaryText,
        fontSize = 12.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onOpenUpstream() }
            .padding(vertical = 4.dp),
    )
}

/** About row that expands to show version + OSS/font credits. Expanded by default. */
@Composable
private fun AboutCard(
    appVersion: String,
    onOpenLicenses: () -> Unit = {},
    onOpenUpstream: () -> Unit = {},
    onLeaveTip: (() -> Unit)? = null,
) {
    val c = mdColors()
    var expanded by remember { mutableStateOf(true) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.secondarySurface)
            .border(1.dp, c.toolbarBorder, RoundedCornerShape(12.dp))
            .clickable { expanded = !expanded }
            .padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(20.dp),
            )
            // The version sits under the title, not beside it: with the release month it no longer
            // fitted beside it at the phone's width, and the title wrapped (M-174).
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_about_title),
                    color = c.primaryText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (appVersion.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_about_version, appVersion),
                        color = c.secondaryText,
                        fontSize = 12.sp,
                    )
                }
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = c.secondaryText,
                modifier = Modifier.size(20.dp),
            )
        }
        if (expanded) {
            // Hedera: the tip box opens the card's body, right above the credit to upstream.
            if (onLeaveTip != null) {
                Spacer(Modifier.height(8.dp))
                TipBox(onLeaveTip, Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(4.dp))
            BasedOnUpstreamLine(onOpenUpstream)
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_about_description),
                color = c.secondaryText,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.settings_built_with),
                color = c.primaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(3.dp))
            listOf(
                R.string.settings_credit_markwon,
                R.string.settings_credit_prism4j,
                R.string.settings_credit_sora,
                R.string.settings_credit_jlatexmath,
                R.string.settings_credit_fonts,
            ).forEach { creditRes ->
                Text(
                    text = stringResource(R.string.settings_credit_bullet, stringResource(creditRes)),
                    color = c.secondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { onOpenLicenses() }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.settings_open_source_licenses),
                    color = c.primaryText,
                    fontSize = 12.sp,
                )
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = c.secondaryText,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
