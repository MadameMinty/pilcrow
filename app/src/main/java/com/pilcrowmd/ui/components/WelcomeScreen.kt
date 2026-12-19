// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.animation.ValueAnimator
import android.net.Uri
import android.text.format.DateUtils
import android.view.ViewConfiguration
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pilcrowmd.R
import com.pilcrowmd.ui.theme.DISABLED_ACTION_ALPHA
import com.pilcrowmd.ui.theme.mdColors
import com.pilcrowmd.ui.theme.sourceSerif4Family
import com.pilcrowmd.viewmodel.RecentFileUi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Test handle for the hedera mark. It is decorative — no text, no content description — and a golden
 * cannot bound it: the welcome goldens' tolerance passes a 40dp shift, and the wordmark's
 * antialiased edges fall inside the mark's own luminance band, so no threshold reads it off an
 * image either. A semantics tag is what is left to assert its placement from.
 */
const val WELCOME_WATERMARK_TEST_TAG = "welcome-watermark"

/** Test handle for each action square's label, which Browse hides from TalkBack behind its spoken name. */
const val WELCOME_ACTION_LABEL_TEST_TAG = "welcome-action-label"

/** Test handle for a square's hold label, which TalkBack never reads. */
const val WELCOME_HOLD_LABEL_TEST_TAG = "welcome-hold-label"

/**
 * How far a held square's label has turned into its hold label: 0 at rest, 1 as the long press fires.
 * For tests; accessibility services are not given custom properties.
 */
internal val HoldMorphProgress = SemanticsPropertyKey<Float>("HoldMorphProgress")
private var SemanticsPropertyReceiver.holdMorphProgress by HoldMorphProgress

/** New's long press, "From template". Off until templates exist: New then has no long press and no morph. */
private const val NEW_FROM_TEMPLATE_READY = false

/**
 * The share of its line the "Hedera" lockup may occupy before it is scaled down to fit.
 *
 * This is a SAFETY MARGIN, not a taste decision. At the S24+'s real portrait viewport the lockup at
 * its design size measured 895px against 900px available — a 0.55% margin — and the final "D" left
 * the line on a physical device at the largest OS font size while every emulator and unit test
 * reported it fitting. Below 384dp it did not fit at all: `maxLines = 1` clipped the "D" outright.
 * Fitting to a budget rather than to the exact width is what stops a sub-percent difference in text
 * advance — a font revision, a rasteriser, an accessibility setting we have not met — from taking
 * the last glyph off the release's headline element again.
 */
private const val WORDMARK_WIDTH_BUDGET = 0.92f

/** Text does not shrink exactly in step with its size, so a fitted lockup aims just under the budget. */
private const val WORDMARK_FIT_SLACK = 0.99f

/** The lockup's design size. Density-pixels, so the OS font scale never changes how big it draws. */
private val WORDMARK_SIZE = 58.dp

/**
 * From the wordmark's baseline to the divider row. Measured on the goldens' ink rows so the gap from
 * the wordmark down to the ✦ equals the gap from the ✦ down to the tagline.
 */
private val WORDMARK_TO_DIVIDER = 19.dp

/**
 * Ends the layout box at the last baseline. The text still draws in full; only the room under the
 * baseline ("Hedera" has no descenders) stops counting as height.
 */
private fun Modifier.endingAtBaseline(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val baseline = placeable[LastBaseline]
    layout(placeable.width, if (baseline == AlignmentLine.Unspecified) placeable.height else baseline) {
        placeable.place(0, 0)
    }
}

/**
 * M-196: the recents rows the lead gap is sized for, whatever the real count. Six puts the block
 * where it sat with six recents before M-196; rows past the screen scroll into view.
 */
private const val RESERVED_RECENT_ROWS = 6

/** Stand-in rows for [RESERVED_RECENT_ROWS]: measured for their height only, never shown. */
private val RESERVED_RECENTS =
    List(RESERVED_RECENT_ROWS) { RecentFileUi(Uri.EMPTY, "reserved.md", 0L, available = true) }

/**
 * Welcome / start screen (shown when no file is open). Visual design per the
 * reference mockup: faint hedera watermark (upper third), green-accent
 * serif wordmark, sparkle divider, subtitle, four action squares (cream Open, outlined New and Browse,
 * Vaults in the accent), recent files list, footer. All colors from the token layer.
 */
/**
 * Places [content] under a leading gap of at most [gapRange]'s end where the viewport has room for it, and shrinks
 * that gap by exactly as much as it must where the viewport does not, then places [below] directly
 * under [content].
 *
 * **M-196: the gap yields to [content] plus [reserve], never to [below].** [reserve] is measured and
 * never placed or drawn, and has no semantics. So [content] has one position however tall [below]
 * grows or shrinks, and [below] runs past the bottom of the screen into the scroll when it is taller
 * than what [reserve] set aside.
 *
 * **[gapRange]'s start is a floor under that** (the settings gear's bottom edge, so the wordmark never starts
 * above it where large text leaves no room), and it gives way where the viewport cannot fit
 * [content] below it: [content] staying on screen wins over clearing the gear.
 *
 * There is deliberately NO "short viewport" threshold here. A tuned screen constant is what put the
 * Open button off the bottom in landscape in the first place, and any constant picked today is wrong
 * on a phone nobody here has measured. The gap is whatever [viewportHeight] has left once [content]
 * and [reserve] have been measured, clamped to [gapRange]: tall screens clamp, short ones give back only
 * the difference, and foldables, tablets and split-screen are covered without anyone having tested
 * them because nothing is keyed to a particular screen.
 *
 * [viewportHeight] must be passed in: this sits inside a vertical scroll, where the incoming max
 * height is infinite, so the layout cannot discover the visible height for itself.
 */
@Composable
private fun YieldingTopGap(
    viewportHeight: Dp,
    gapRange: ClosedRange<Dp>,
    reserve: @Composable () -> Unit,
    below: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val unplacedReserve: @Composable () -> Unit = { Box(Modifier.clearAndSetSemantics {}) { reserve() } }
    Layout(contents = listOf(content, below, unplacedReserve)) { (contentM, belowM, reserveM), constraints ->
        val placeable = contentM.single().measure(constraints)
        val belowPlaceable = belowM.single().measure(constraints)
        val reserved = reserveM.single().measure(constraints).height
        val room = viewportHeight.roundToPx() - placeable.height
        val gap = maxOf(room - reserved, gapRange.start.roundToPx())
            .coerceAtMost(room)
            .coerceIn(0, gapRange.endInclusive.roundToPx())
        layout(
            maxOf(placeable.width, belowPlaceable.width),
            gap + placeable.height + belowPlaceable.height,
        ) {
            placeable.placeRelative(0, gap)
            belowPlaceable.placeRelative(0, gap + placeable.height)
        }
    }
}

/**
 * The faint hedera brand mark. Its drawable's viewport is the glyph's ink box, so **the top edge of
 * its ink is the top edge of this composable** and it can be anchored with a plain positive padding.
 *
 * The size is taken in [Dp]: the mark is a brand graphic, not body text, and must not scale with
 * the OS accessibility font setting.
 */
@Composable
private fun HederaMark(height: Dp, color: Color, modifier: Modifier = Modifier) {
    val painter = painterResource(R.drawable.ic_hedera)
    val aspect = painter.intrinsicSize.width / painter.intrinsicSize.height
    Image(
        painter = painter,
        contentDescription = null,
        colorFilter = ColorFilter.tint(color),
        modifier = modifier
            .testTag(WELCOME_WATERMARK_TEST_TAG)
            .size(width = height * aspect, height = height),
    )
}

/** M-307: moves focus to [target] when this enters composition, in keyboard mode only. */
@Composable
private fun FocusOnEntryInKeyboardMode(target: FocusRequester) {
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(Unit) {
        if (inputMode.inputMode == InputMode.Keyboard) target.requestFocus()
    }
}

@Composable
@Suppress("LongParameterList") // A leaf composable's callbacks; one more than the threshold.
fun WelcomeScreen(
    modifier: Modifier = Modifier,
    recentFiles: List<RecentFileUi> = emptyList(),
    /**
     * A document is being restored. **M-115.** While true the ways in — Open, New, Browse,
     * Vaults and a recent — are disabled and a progress line is shown, because a load that completes emits
     * its document straight over whatever is in the slot: a document created or opened in that
     * window is silently replaced, and anything typed into it is gone (Safeguard 1).
     *
     * Defaults to false, so every existing call site and every golden renders exactly as before.
     *
     * **This is a NARROWING, not a closure.** `openFromIntent` — an "Open with" from another app —
     * reaches the ViewModel without passing through this screen. Closing it needs the M-109
     * redesign; see that row.
     */
    isLoading: Boolean = false,
    /**
     * The reason the last open attempt failed, or null if none. **M-126.** Shown as a persistent
     * line here rather than only as a toast, because this is where a user whose file failed to
     * open actually ends up: a toast that clears itself after 2.8s leaves them looking at a
     * welcome screen with no document and no explanation, which is what they read as "the app is
     * broken". It stays until the next open attempt.
     *
     * Defaults to null, so every existing call site and every golden renders exactly as before —
     * the same construction `isLoading` uses above.
     */
    loadErrorMessage: String? = null,
    /**
     * Why the last document was not reopened at launch, or null. Set when the previous reopen never
     * finished (crash-loop guard); said once. Defaults to null, so every existing call site and
     * golden renders as before.
     */
    notReopenedMessage: String? = null,
    onOpenFile: () -> Unit = {},
    onCreateFile: () -> Unit = {},
    onOpenAnyFile: () -> Unit = {},
    onOpenRecent: (Uri) -> Unit = {},
    onRemoveRecent: (Uri) -> Unit = {},
    onClearRecents: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    /** Which of [TAGLINES] sits under the wordmark. The app passes [launchTagline]. */
    tagline: Int = 0,
    /** Hints shown under the Vaults square and under the Open square ([HintPopup]). Null: none. */
    vaultsHint: (@Composable () -> Unit)? = null,
    openHint: (@Composable () -> Unit)? = null,
    /** Opens the Annotations screen: every document with kept annotations. */
    onOpenAnnotations: () -> Unit = {},
    /**
     * M-177: the one-time rating card. Decided in the ViewModel; false by default, so every
     * existing call site and golden renders exactly as before.
     */
    showRatingCard: Boolean = false,
    onRatingNotNow: () -> Unit = {},
    onRatingRate: () -> Unit = {},
    // M-162b: the Files screen, for the notes folders the user added.
    onOpenFiles: () -> Unit = {},
    // New's long press; unused while NEW_FROM_TEMPLATE_READY is false.
    onCreateFromTemplate: () -> Unit = {},
) {
    val c = mdColors()
    // Guard the destructive "Clear recents" with a confirm dialog (QA #5). rememberSaveable so the
    // dialog survives a rotation, matching the app's other confirm dialogs.
    var showClearConfirm by rememberSaveable { mutableStateOf(false) }
    // The wordmark is a brand graphic, not body text: size it in density-pixels (dp → sp at the
    // current density) so it stays stable under the OS accessibility font scale instead of
    // ballooning/truncating. Identical to sp at the default scale. (The hedera mark takes its size
    // in dp directly, in [HederaMark].)
    //
    // The two edges the hedera mark is anchored between, in root coordinates, so their difference is
    // this Box's own top-to-gear-bottom distance whatever sits above the screen. Written by
    // onGloballyPositioned during layout; read one frame later. Measuring beats deriving here: the
    // gear's bottom is 4dp of padding plus half a minimum-touch-target IconButton plus half a 22dp
    // glyph, and three numbers that must be kept in step by hand is exactly the kind of tuned
    // arithmetic this rule exists to replace.
    var boxTopInRoot by remember { mutableFloatStateOf(Float.NaN) }
    var gearBottomInRoot by remember { mutableFloatStateOf(Float.NaN) }

    // M-196: the bottom edge of the gear BUTTON (its 40dp circle, not the glyph inside it). The
    // welcome block's wordmark never starts above it, whatever the font scale.
    var gearButtonBottomInRoot by remember { mutableFloatStateOf(Float.NaN) }
    val wordmarkFontSize = with(LocalDensity.current) { WORDMARK_SIZE.toSp() }
    // M-307: with a hardware keyboard the screen opens with the gear focused (Close file, Back from
    // Settings), not with focus nowhere. Touch mode and TalkBack are left alone.
    val gearFocus = remember { FocusRequester() }
    FocusOnEntryInKeyboardMode(gearFocus)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.primaryBackground)
            .onGloballyPositioned { boxTopInRoot = it.positionInRoot().y }
            // M-309: TalkBack speaks the pane title when the screen appears.
            .semantics { paneTitle = "Hedera" },
    ) {
        // Large faint hedera mark behind the wordmark. It is BACKGROUND TEXTURE, not a frame: its ink
        // is narrower than the wordmark and the word overhangs it, which is intentional.
        //
        // WHERE IT SITS IS A RULE, NOT A NUMBER: the TOP EDGE OF THE MARK'S INK sits on the BOTTOM
        // EDGE OF THE SETTINGS GEAR, in both orientations. That edge is read from the layout below
        // (`gearBottomInRoot`), so moving the gear, repadding it or resizing its glyph moves the
        // mark with it. No negative offset: [HederaMark]'s box IS the ink, so a positive padding
        // expresses the rule, and the only cut that remains is the screen's own bottom edge.
        //
        // The goldens do NOT guard this placement: their 0.05 tolerance passes a 40dp shift over a
        // mark drawn at 0.06 alpha. WelcomeWatermarkAnchorTest reads the rule off the layout instead,
        // in both orientations.
        //
        // Composed only once the gear has been measured — one frame later, at 6% alpha, which is
        // why this is a plain null check and not a placeholder.
        // NaN until both edges have been reported; NaN - NaN is NaN, so one check covers both.
        val gearBottom = with(LocalDensity.current) {
            (gearBottomInRoot - boxTopInRoot).takeIf { it.isFinite() }?.toDp()
        }
        // 0 until the gear has been measured, one frame after the first layout.
        val gearButtonBottom = with(LocalDensity.current) {
            (gearButtonBottomInRoot - boxTopInRoot).takeIf { it.isFinite() }?.toDp() ?: 0.dp
        }
        if (gearBottom != null) {
            HederaMark(
                height = 230.dp,
                color = c.primaryText.copy(alpha = 0.06f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = gearBottom),
            )
        }

        // Brand + CTA + recents + footer in one scroll. The inner box is at least a viewport
        // tall, so the footer sits at the screen bottom when the list is short, and scrolls
        // into view (no overlap) once the recents list grows past the screen.
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val viewportHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = viewportHeight),
                ) {
                    // Content (top-anchored)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // M-196: THE BLOCK HAS ONE POSITION. The gap is sized as if the recents
                        // list held RESERVED_RECENT_ROWS rows, whatever it really holds, 0 included,
                        // so the block (wordmark to the four action squares) never moves as the list
                        // grows or empties, and a tap aimed at Open lands on Open. Where the squares
                        // leave no room for that many rows, the wordmark sits at the gap's floor, the
                        // gear's bottom edge (large text, landscape). Rows past the screen continue below
                        // the fold and the page scrolls; nothing is hidden. The list and the transient
                        // loading/error lines sit BELOW the block and are not measured into the gap,
                        // so they cannot move it either. (Supersedes M-67's first-run position, which
                        // gave the empty screen the full gap.)
                        //
                        // The lead gap is 206dp WHERE THERE IS ROOM, and yields where there is not, so
                        // the squares are never pushed off the bottom: [BrandAndActions] sizes them to
                        // the viewport under the gap's floor, with one square gap of clearance under the
                        // last row (a block flush against the bottom edge was rejected on a device). 206dp because the
                        // wordmark font is 58dp, down from the original 72dp; the 20dp
                        // over the original 186dp put the divider and tagline back on their rows.
                        YieldingTopGap(
                            viewportHeight = viewportHeight,
                            gapRange = gearButtonBottom..206.dp,
                            reserve = { RecentsSection(RESERVED_RECENTS) },
                            below = {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    // M-115: the restore is running and the actions above are inert —
                                    // say so, rather than leaving taps silently doing nothing. Token
                                    // colour only (Safeguard 4); rendered only while loading, so the
                                    // resting layout and every golden are untouched.
                                    if (isLoading) {
                                        Spacer(Modifier.height(16.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = c.secondaryText,
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = stringResource(R.string.welcome_loading_last_document),
                                                color = c.secondaryText,
                                                fontSize = 13.sp,
                                            )
                                        }
                                    }
                                    // M-126: a failed open says so, and keeps saying so. Colour from
                                    // the token layer only (Safeguard 4); rendered only when a load has
                                    // actually failed, so the resting layout and every golden are
                                    // untouched.
                                    if (loadErrorMessage != null) {
                                        Spacer(Modifier.height(16.dp))
                                        Text(
                                            text = loadErrorMessage,
                                            color = c.error,
                                            fontSize = 13.sp,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                    NotReopenedNote(notReopenedMessage)
                                    // M-177: between the action squares and Recent. In the slot below
                                    // the block, like the recents, so it cannot move the block (M-196).
                                    PromptSlot(
                                        showRatingCard = showRatingCard,
                                        onRatingNotNow = onRatingNotNow,
                                        onRatingRate = onRatingRate,
                                    )
                                    RecentsSection(recentFiles, onOpenRecent, onRemoveRecent, isLoading) {
                                        showClearConfirm = true
                                    }
                                }
                            },
                        ) {
                            BrandAndActions(
                                viewportHeight = viewportHeight,
                                floor = gearButtonBottom,
                                brand = {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        // Serif wordmark over the faint hedera watermark (drawn in the outer Box). One
                                        // continuous string at a uniform size, its initial in the accent.
                                        //
                                        // SHRINK TO FIT THE LINE, never grow past the design size. The lockup is
                                        // measured against the width it actually has and scaled down only if it
                                        // does not fit inside [WORDMARK_WIDTH_BUDGET]; where it already fits it
                                        // renders untouched. `softWrap = false` is the second half of the rule and
                                        // the more important half: should a fit ever be missed, the run must run
                                        // past its box rather than break "Hedera" in the middle of a word.
                                        val wordmark = buildAnnotatedString {
                                            withStyle(SpanStyle(color = c.accent)) { append("H") }
                                            withStyle(SpanStyle(color = c.primaryText)) { append("edera") }
                                        }
                                        val measurer = rememberTextMeasurer()
                                        BoxWithConstraints(
                                            modifier = Modifier.fillMaxWidth(),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            val style = TextStyle(
                                                fontFamily = sourceSerif4Family,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = wordmarkFontSize,
                                            )
                                            val budget = constraints.maxWidth * WORDMARK_WIDTH_BUDGET
                                            val natural = measurer
                                                .measure(wordmark, style, softWrap = false, maxLines = 1)
                                                .size.width
                                            // SCALE IN DP, NOT SP. Above the OS's large font settings the sp->px
                                            // conversion is non-linear (API 34+ `FontScaleConverter`), so
                                            // multiplying an sp size by a fraction does NOT shrink the drawn text
                                            // by that fraction — measured here at 842px against an 828px budget
                                            // when the arithmetic was done in sp. Dp is linear, and `toSp()` is an
                                            // exact inverse of the converter, so doing the arithmetic in dp and
                                            // converting once lands on the size that was actually asked for.
                                            val fittedDp = if (natural == 0 || natural <= budget) {
                                                WORDMARK_SIZE
                                            } else {
                                                WORDMARK_SIZE * (budget / natural) * WORDMARK_FIT_SLACK
                                            }
                                            val fitted = with(LocalDensity.current) { fittedDp.toSp() }
                                            Text(
                                                text = wordmark,
                                                fontFamily = sourceSerif4Family,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = fitted,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.endingAtBaseline(),
                                            )
                                        }

                                        // The wordmark's box ends at its baseline, so this spacer plus the
                                        // divider's own room above the ✦ is the gap you see, equal to the one
                                        // under the ✦ down to the tagline's capitals.
                                        Spacer(Modifier.height(WORDMARK_TO_DIVIDER))

                                        // Sparkle divider: line ✦ line
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Box(
                                                Modifier.height(
                                                    1.dp,
                                                ).width(44.dp).background(c.accent.copy(alpha = 0.45f)),
                                            )
                                            Text(
                                                text = "✦",
                                                color = c.accent,
                                                fontSize = 14.sp,
                                                modifier = Modifier.clearAndSetSemantics {},
                                            )
                                            Box(
                                                Modifier.height(
                                                    1.dp,
                                                ).width(44.dp).background(c.accent.copy(alpha = 0.45f)),
                                            )
                                        }

                                        Spacer(Modifier.height(16.dp))

                                        Text(
                                            text = stringResource(TAGLINES[tagline.mod(TAGLINES.size)]),
                                            fontFamily = sourceSerif4Family,
                                            fontSize = 16.sp,
                                            color = c.secondaryText,
                                        )
                                    }
                                },
                            ) {
                                // Two rows, the lower one nearest the thumb. The two filled squares, Open and
                                // Vaults, sit on one diagonal; the outlined two, Annotations and New, on the other.
                                // Every document whose annotations are kept in the app.
                                ActionSquare(
                                    icon = Icons.AutoMirrored.Outlined.Comment,
                                    label = stringResource(R.string.annotations_title),
                                    enabled = !isLoading,
                                    onClick = onOpenAnnotations,
                                )
                                // The primary action: the picker filtered to text/Markdown.
                                OpenSquare(
                                    enabled = !isLoading,
                                    onOpenFile = onOpenFile,
                                    onOpenAnyFile = onOpenAnyFile,
                                    hint = openHint,
                                )
                                // M-162b: the Files screen, the folders of notes the user added.
                                ActionSquare(
                                    icon = Icons.Outlined.Folder,
                                    label = stringResource(R.string.files_title),
                                    enabled = !isLoading,
                                    fill = ActionFill.ACCENT,
                                    onClick = onOpenFiles,
                                    hint = vaultsHint,
                                )
                                // M-91: start from nothing, a blank document in the editor.
                                NewSquare(
                                    enabled = !isLoading,
                                    onCreateFile = onCreateFile,
                                    onCreateFromTemplate = onCreateFromTemplate,
                                )
                            }
                        }

                        // Clearance so the last item never collides with the footer below.
                        Spacer(Modifier.height(96.dp))
                    }

                    // Footer: line 📄 line, 51dp above the bottom of the >=viewport box.
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 51.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier.height(
                                    1.dp,
                                ).width(36.dp).background(c.secondaryText.copy(alpha = 0.25f)),
                            )
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = c.secondaryText.copy(alpha = 0.5f),
                                modifier = Modifier.size(18.dp),
                            )
                            Box(
                                Modifier.height(
                                    1.dp,
                                ).width(36.dp).background(c.secondaryText.copy(alpha = 0.25f)),
                            )
                        }
                    }
                }
            }
        }

        // Settings entry: app-wide settings, also in the document toolbar's ⋮ menu.
        // Drawn last so it sits above the scrollable content and stays tappable.
        val settingsLabel = stringResource(R.string.welcome_settings_description)
        Tooltip(settingsLabel, Modifier.align(Alignment.TopEnd)) {
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .padding(4.dp)
                    .focusRequester(gearFocus),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = settingsLabel,
                    tint = c.secondaryText,
                    // The hedera mark's anchor: the gear GLYPH's bottom edge, not the 48dp touch target's.
                    modifier = Modifier
                        .size(22.dp)
                        .onGloballyPositioned {
                            gearBottomInRoot = it.positionInRoot().y + it.size.height
                            // The icon's parent layout is the IconButton's circle, so this is the
                            // button's visible bottom edge, read rather than derived from its sizes.
                            it.parentLayoutCoordinates?.let { button ->
                                gearButtonBottomInRoot = button.positionInRoot().y + button.size.height
                            }
                        },
                )
            }
        }

        // Confirm before clearing the Recents list (QA #5). The list is a convenience index, not
        // document data — no Essential-Safeguard implications — but the guard prevents an accidental
        // wipe. Token-coloured to match the app's other confirm dialogs (Safeguard 4).
        if (showClearConfirm) {
            AlertDialog(
                onDismissRequest = { showClearConfirm = false },
                containerColor = c.secondarySurface,
                titleContentColor = c.primaryText,
                textContentColor = c.secondaryText,
                title = { Text(stringResource(R.string.welcome_clear_recents_title)) },
                text = { Text(stringResource(R.string.welcome_clear_recents_message)) },
                confirmButton = {
                    TextButton(onClick = {
                        showClearConfirm = false
                        onClearRecents()
                    }) {
                        Text(stringResource(R.string.welcome_clear_recents_confirm), color = c.accent)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearConfirm = false }) {
                        Text(stringResource(R.string.welcome_clear_recents_cancel), color = c.secondaryText)
                    }
                },
            )
        }
    }
}

/**
 * M-177: "Enjoying PilcrowMD?" — a card in the page, never a dialog. Both buttons hide it for good.
 * Colours from the token layer only (Safeguard 4).
 */
/**
 * The restore skipped the last file because it did not open cleanly last time. Plain secondary text:
 * nothing has failed just now. Nothing is drawn, and nothing takes room, when [message] is null.
 */
@Composable
private fun NotReopenedNote(message: String?) {
    if (message == null) return
    Spacer(Modifier.height(16.dp))
    Text(
        text = message,
        color = mdColors().secondaryText,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun RatingCard(onNotNow: () -> Unit, onRate: () -> Unit) {
    val c = mdColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.secondarySurface)
            .border(1.dp, c.toolbarBorder, RoundedCornerShape(16.dp))
            .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                imageVector = Icons.Outlined.StarOutline,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.padding(top = 2.dp).size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.welcome_rating_title),
                    color = c.primaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(text = stringResource(R.string.store_rating_ask), color = c.secondaryText, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onNotNow) {
                Text(
                    stringResource(R.string.welcome_rating_not_now),
                    color = c.secondaryText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = onRate,
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
            ) {
                Text(
                    stringResource(R.string.welcome_rating_rate),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** The slot of the welcome prompt: the rating card, with its gap above. */
@Composable
private fun PromptSlot(showRatingCard: Boolean, onRatingNotNow: () -> Unit, onRatingRate: () -> Unit) {
    if (!showRatingCard) return
    Spacer(Modifier.height(20.dp))
    RatingCard(onNotNow = onRatingNotNow, onRate = onRatingRate)
}

/** The subtitles under the wordmark. One shows per app start. */
private val TAGLINES = listOf(
    R.string.welcome_tagline,
    R.string.welcome_tagline_2,
    R.string.welcome_tagline_3,
    R.string.welcome_tagline_4,
    R.string.welcome_tagline_5,
)

/** This app start's subtitle: drawn once per process, so it stays put while the app is open. */
val launchTagline: Int by lazy { Random.nextInt(TAGLINES.size) }

/** The welcome actions, in reading order: Annotations, Open, Vaults, New, two by two. */
private const val ACTION_COUNT = 4

/** The space between the action squares, and the clearance kept under the block. */
private val ACTION_GAP = 12.dp

/** Between the brand and the squares, under it or beside it. */
private val BRAND_TO_ACTIONS = 44.dp

/** The largest square side: phones up to about 430dp wide fill their content width; wider screens center the grid. */
private val MAX_SQUARE = 180.dp

/** The smallest square side: an icon over a label at the default font size. Below it the page scrolls. */
private val MIN_SQUARE = 88.dp

/**
 * [brand] and the four [actions] as equal squares, two by two: the grid under [brand], or beside it
 * where that gives the larger square (a wide, short viewport such as landscape). Each square is as
 * large as its area's width allows, up to [MAX_SQUARE], but no larger than fits the viewport between
 * [floor] (the lead gap's floor) and [ACTION_GAP] of clearance under the last row, so the whole block
 * stays on screen without the wordmark rising past the floor. Where that is under [MIN_SQUARE], the
 * squares keep [MIN_SQUARE] and the page scrolls; a square whose content needs more grows taller.
 *
 * No orientation or screen-size threshold: the arrangement and the size follow from the measured
 * width, [viewportHeight], [floor] and [brand]'s height. [viewportHeight] is passed in for the reason
 * [YieldingTopGap] gives: this sits in a vertical scroll.
 *
 * TalkBack reads [brand] first, then the squares row by row, in both arrangements.
 */
@Composable
private fun BrandAndActions(
    viewportHeight: Dp,
    floor: Dp,
    brand: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    // [brand] at the full width, measured for the stacked arrangement's height only: never placed or read.
    val probe: @Composable () -> Unit = { Box(Modifier.clearAndSetSemantics {}) { brand() } }
    val shown: @Composable () -> Unit = {
        Box(
            Modifier.semantics {
                isTraversalGroup = true
                traversalIndex = -1f
            },
        ) { brand() }
    }
    Layout(
        contents = listOf(probe, shown, actions),
        modifier = Modifier.semantics { isTraversalGroup = true },
    ) { (probeM, brandM, actionsM), constraints ->
        check(actionsM.size == ACTION_COUNT) { "expected $ACTION_COUNT actions, got ${actionsM.size}" }
        val width = constraints.maxWidth
        val gap = ACTION_GAP.roundToPx()
        val spacing = BRAND_TO_ACTIONS.roundToPx()
        val maxSide = MAX_SQUARE.roundToPx()
        val height = viewportHeight.roundToPx() - floor.roundToPx() - gap
        val probeHeight = probeM.single().measure(Constraints(maxWidth = width)).height
        val stackedSide = squareSide(width, height - probeHeight - spacing, gap).coerceAtMost(maxSide)
        val brandWidth = (width - spacing) / 2
        val gridArea = width - brandWidth - spacing
        val besideSide = squareSide(gridArea, height, gap).coerceAtMost(maxSide)
        val beside = besideSide > stackedSide
        val side = maxOf(if (beside) besideSide else stackedSide, MIN_SQUARE.roundToPx())
            .coerceAtMost(((if (beside) gridArea else width) - gap) / 2)
        val brandPlaceable = brandM.single().measure(Constraints(maxWidth = if (beside) brandWidth else width))
        val squares = actionsM.map { it.measure(Constraints(minWidth = side, maxWidth = side, minHeight = side)) }
        val firstRow = maxOf(squares[0].height, squares[1].height)
        val gridWidth = 2 * side + gap
        val gridHeight = firstRow + gap + maxOf(squares[2].height, squares[3].height)
        val blockHeight = if (beside) {
            maxOf(brandPlaceable.height, gridHeight)
        } else {
            brandPlaceable.height + spacing + gridHeight
        }
        val gridLeft = if (beside) brandWidth + spacing + (gridArea - gridWidth) / 2 else (width - gridWidth) / 2
        val gridTop = if (beside) (blockHeight - gridHeight) / 2 else brandPlaceable.height + spacing
        layout(width, blockHeight + gap) {
            if (beside) {
                brandPlaceable.placeRelative(0, (blockHeight - brandPlaceable.height) / 2)
            } else {
                brandPlaceable.placeRelative((width - brandPlaceable.width) / 2, 0)
            }
            squares.forEachIndexed { i, square ->
                square.placeRelative(
                    gridLeft + (i % 2) * (side + gap),
                    gridTop + (i / 2) * (firstRow + gap),
                )
            }
        }
    }
}

/** The Open square: the filtered picker on a tap, every file on a long press or from its corner menu. */
@Composable
private fun OpenSquare(
    enabled: Boolean,
    onOpenFile: () -> Unit,
    onOpenAnyFile: () -> Unit,
    hint: (@Composable () -> Unit)?,
) {
    ActionSquare(
        icon = Icons.Outlined.FileOpen,
        label = stringResource(R.string.welcome_open),
        enabled = enabled,
        fill = ActionFill.CREAM,
        onClick = onOpenFile,
        // The picker unfiltered: some providers report .md as a generic binary,
        // which the tap's filter greys out. Read-only until allowed, like any open.
        hold = HoldVariant(
            label = stringResource(R.string.welcome_browse_all),
            icon = Icons.AutoMirrored.Outlined.InsertDriveFile,
            spokenLabel = stringResource(R.string.welcome_browse_description),
            onClick = onOpenAnyFile,
        ),
        hint = hint,
        // The tap and the long press again, named, for whoever does not guess the hold.
        menu = CornerMenu(
            spokenLabel = stringResource(R.string.welcome_open_more_description),
            items = listOf(
                CornerMenuItem(
                    label = stringResource(R.string.welcome_open_markdown),
                    icon = Icons.Outlined.FileOpen,
                    onClick = onOpenFile,
                ),
                CornerMenuItem(
                    label = stringResource(R.string.welcome_open_any_file),
                    icon = Icons.AutoMirrored.Outlined.InsertDriveFile,
                    onClick = onOpenAnyFile,
                ),
            ),
        ),
    )
}

/** The New square: a blank document; "From template" on a long press and in a corner menu once ready. */
@Composable
private fun NewSquare(enabled: Boolean, onCreateFile: () -> Unit, onCreateFromTemplate: () -> Unit) {
    ActionSquare(
        icon = Icons.AutoMirrored.Outlined.NoteAdd,
        label = stringResource(R.string.welcome_new),
        enabled = enabled,
        onClick = onCreateFile,
        hold = if (NEW_FROM_TEMPLATE_READY) {
            HoldVariant(
                label = stringResource(R.string.welcome_from_template),
                icon = Icons.Outlined.FileCopy,
                spokenLabel = stringResource(R.string.welcome_from_template_description),
                onClick = onCreateFromTemplate,
            )
        } else {
            null
        },
        menu = if (NEW_FROM_TEMPLATE_READY) {
            CornerMenu(
                spokenLabel = stringResource(R.string.welcome_new_more_description),
                items = listOf(
                    CornerMenuItem(
                        label = stringResource(R.string.welcome_new_file),
                        icon = Icons.AutoMirrored.Outlined.NoteAdd,
                        onClick = onCreateFile,
                    ),
                    CornerMenuItem(
                        label = stringResource(R.string.welcome_from_template),
                        icon = Icons.Outlined.FileCopy,
                        onClick = onCreateFromTemplate,
                    ),
                ),
            )
        } else {
            null
        },
    )
}

/** The largest square side with two squares per row across [width] and two rows within [height]. */
private fun squareSide(width: Int, height: Int, gap: Int): Int = minOf(width - gap, height - gap) / 2

/** How a welcome action is drawn: an outline, or filled in cream (Open) or in the accent (Vaults). */
private enum class ActionFill { OUTLINE, CREAM, ACCENT }

/**
 * One welcome action: an icon over a short label, one button, drawn as [fill] says. Disabled while
 * a restore runs (M-115), and then dimmed (M-117): the outlined ones with alpha, the filled ones with
 * OPAQUE colours, the dimmed colour pre-mixed with the screen background. A filled one can sit over
 * the hedera watermark, where a translucent fill let the watermark show through as a dark band. Flat
 * while disabled, as a disabled button is.
 *
 * [spokenName], when set, is what TalkBack reads instead of [label], for a label too short to be clear.
 * [hint], when set, is a [HintPopup] shown under the square. [hold], when set, is a second action on a
 * long press: while the press is held, the label and icon cross-fade into [hold]'s ([rememberHoldMorph]).
 * [menu], when set, puts a [MenuCorner] over the square's top-end corner; TalkBack reads it after the square.
 */
@Composable
@Suppress("LongParameterList") // A leaf composable: its look, its label and its action.
private fun ActionSquare(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    fill: ActionFill = ActionFill.OUTLINE,
    spokenName: String? = null,
    hint: (@Composable () -> Unit)? = null,
    hold: HoldVariant? = null,
    menu: CornerMenu? = null,
) {
    val interactions = remember { MutableInteractionSource() }
    val morph = rememberHoldMorph(interactions, active = enabled && hold != null)
    // Read in the draw and semantics phases only: the morph's frames do not recompose the square.
    val progress = { morph.floatValue }
    val c = mdColors()
    val shape = RoundedCornerShape(16.dp)
    val colors = when (fill) {
        ActionFill.OUTLINE -> null
        ActionFill.CREAM -> c.creamButton to c.onCreamButton
        ActionFill.ACCENT -> c.accent to c.onAccent
    }
    val content = colors?.second?.dimmedOverWhen(!enabled, c.primaryBackground) ?: c.primaryText
    val look = if (colors != null) {
        Modifier
            .shadow(if (enabled) 12.dp else 0.dp, shape, clip = false)
            .clip(shape)
            .background(colors.first.dimmedOverWhen(!enabled, c.primaryBackground))
    } else {
        Modifier.dimmedWhen(!enabled).clip(shape).border(1.dp, c.border, shape)
    }
    Box(propagateMinConstraints = true, modifier = Modifier.semantics { isTraversalGroup = true }) {
        SquareFace(look, interactions, enabled, onClick, morph, hold, spokenName) {
            // Drawn under the square by the screen's hint host: it takes no room here.
            hint?.invoke()
            SquareIcon(icon, hold?.icon, content, progress)
            Spacer(Modifier.height(10.dp))
            val style = LocalTextStyle.current.merge(
                TextStyle(
                    color = content,
                    fontWeight = if (colors != null) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                ),
            )
            SquareLabel(label, hold?.label, style, silent = spokenName != null, progress)
        }
        if (menu != null) {
            Box(Modifier.matchParentSize()) {
                // An outlined square dims with alpha (see above), and so does its corner.
                MenuCorner(
                    menu = menu,
                    enabled = enabled,
                    tint = content,
                    modifier = Modifier.align(Alignment.TopEnd).dimmedWhen(!enabled && colors == null),
                )
            }
        }
    }
}

/** A square's button: [look], its tap and, with [hold], its long press, around [content]. */
@OptIn(ExperimentalFoundationApi::class) // combinedClickable, for the long press
@Composable
@Suppress("LongParameterList") // The square's state, passed down from ActionSquare.
private fun SquareFace(
    look: Modifier,
    interactions: MutableInteractionSource,
    enabled: Boolean,
    onClick: () -> Unit,
    morph: MutableFloatState,
    hold: HoldVariant?,
    spokenName: String?,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = look
            .combinedClickable(
                interactionSource = interactions,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onLongClick = hold?.let { h ->
                    {
                        // The hold label from the moment its action runs until the release, whatever the frame timing.
                        morph.floatValue = 1f
                        h.onClick()
                    }
                },
                onLongClickLabel = hold?.spokenLabel,
                onClick = onClick,
            )
            .then(if (spokenName != null) Modifier.semantics { contentDescription = spokenName } else Modifier)
            .padding(8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

/** One item of a [CornerMenu]: its label, its icon and what it runs. */
private class CornerMenuItem(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** A square's corner menu. [spokenLabel] names the corner button for TalkBack and titles the popup. */
private class CornerMenu(val spokenLabel: String, val items: List<CornerMenuItem>)

/** The corner button's touch target: the minimum, whatever the square's size (88 to 180dp). */
private val CORNER_TARGET = 48.dp

/** The corner glyph's distance from the square's top and end edges: the square's own padding. */
private val CORNER_GLYPH_INSET = 8.dp

private val CORNER_GLYPH = 20.dp

/** Room around the glyph for its round ripple. */
private val CORNER_RIPPLE_PAD = 6.dp

/**
 * A square's split-button corner: a small ▾ that opens [menu] under it, tinted [tint]. The touch target
 * is [CORNER_TARGET] at the top-end corner; the glyph sits in that corner, clear of the square's icon
 * even at the smallest square. Under a 124dp square the target reaches over the icon's end side (at
 * 88dp, 18 of its 28dp), where a tap opens the menu rather than the square's action: kept, a smaller
 * target being worse. Laid over the square, so a touch here never reaches the square's tap, ripple or
 * hold morph; a long press here is a tap.
 */
@Composable
private fun MenuCorner(menu: CornerMenu, enabled: Boolean, tint: Color, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    // A load starting closes the menu for good, rather than hiding it until the load ends.
    LaunchedEffect(enabled) { if (!enabled) expanded = false }
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(CORNER_TARGET)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button) {
                expanded = true
            }
            .semantics { contentDescription = menu.spokenLabel },
        contentAlignment = Alignment.TopEnd,
    ) {
        Icon(
            imageVector = Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(CORNER_GLYPH_INSET - CORNER_RIPPLE_PAD)
                .clip(CircleShape)
                .indication(interactions, LocalIndication.current)
                .padding(CORNER_RIPPLE_PAD)
                .size(CORNER_GLYPH),
        )
        // Styled as the toolbar's ⋮ menu (M-308: the popup window is named, not "Pop-Up Window").
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.semantics { paneTitle = menu.spokenLabel },
        ) {
            PopupWindowTitle(menu.spokenLabel)
            menu.items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.label) },
                    leadingIcon = { Icon(item.icon, contentDescription = null) },
                    onClick = {
                        expanded = false
                        item.onClick()
                    },
                )
            }
        }
    }
}

/** A square's icon, cross-faded into [holdIcon] by [progress] when there is one. */
@Composable
private fun SquareIcon(icon: ImageVector, holdIcon: ImageVector?, tint: Color, progress: () -> Float) {
    Box(contentAlignment = Alignment.Center) {
        val iconModifier = Modifier.size(28.dp)
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = if (holdIcon != null) iconModifier.graphicsLayer { alpha = 1f - progress() } else iconModifier,
        )
        if (holdIcon != null) {
            Icon(
                holdIcon,
                contentDescription = null,
                tint = tint,
                modifier = iconModifier.graphicsLayer { alpha = progress() },
            )
        }
    }
}

/**
 * A square's label, cross-faded into [holdLabel] by [progress] when there is one. [silent]: TalkBack
 * reads the square's spoken name instead.
 *
 * One line, shrunk to the square's width where it does not fit (a long word at a large OS font): a
 * label never breaks mid-word. Sized in dp for the reason the wordmark gives. Both labels are always
 * laid out, one over the other, so the box keeps the larger and the square never changes size.
 */
@Composable
private fun SquareLabel(label: String, holdLabel: String?, style: TextStyle, silent: Boolean, progress: () -> Float) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = if (holdLabel != null) Modifier.semantics { holdMorphProgress = progress() } else Modifier,
    ) {
        val maxWidth = constraints.maxWidth
        val density = LocalDensity.current
        fun fitted(text: String): TextStyle {
            val natural = measurer.measure(text, style, softWrap = false, maxLines = 1).size.width
            if (natural == 0 || natural <= maxWidth) return style
            val size = with(density) {
                (style.fontSize.toDp() * (maxWidth.toFloat() / natural) * WORDMARK_FIT_SLACK).toSp()
            }
            return style.copy(fontSize = size)
        }
        Text(
            text = label,
            style = fitted(label),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .testTag(WELCOME_ACTION_LABEL_TEST_TAG)
                .then(if (silent) Modifier.clearAndSetSemantics {} else Modifier)
                .then(if (holdLabel != null) Modifier.graphicsLayer { alpha = 1f - progress() } else Modifier),
        )
        if (holdLabel != null) {
            // Seen, never read: TalkBack offers it as the long-press action's name instead.
            Text(
                text = holdLabel,
                style = fitted(holdLabel),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .testTag(WELCOME_HOLD_LABEL_TEST_TAG)
                    .clearAndSetSemantics {}
                    .graphicsLayer { alpha = progress() },
            )
        }
    }
}

/** A square's long-press action: its label and icon, shown while held, its TalkBack name, and what it runs. */
private class HoldVariant(val label: String, val icon: ImageVector?, val spokenLabel: String, val onClick: () -> Unit)

/**
 * How far a held square has turned into its [HoldVariant], 0 to 1, from [interactions]. Inside the
 * screen's scroll the clickable reports a press only once it outlasts a tap, so a quick tap never
 * moves this. From that press the value rises linearly to 1 at the long-press timeout. A release or
 * a cancel (finger off, scroll, the picker taking the window) puts it back to 0 at once. With
 * animations off (a system setting) it stays 0 until the long press sets it to 1, so the label never
 * names the long-press action while a release would still run the tap. Stays 0 while not [active].
 */
@Composable
private fun rememberHoldMorph(interactions: InteractionSource, active: Boolean): MutableFloatState {
    val morph = remember { mutableFloatStateOf(0f) }
    val spanMillis = LocalViewConfiguration.current.longPressTimeoutMillis - ViewConfiguration.getTapTimeout()
    LaunchedEffect(interactions, active, spanMillis) {
        morph.floatValue = 0f
        if (!active) return@LaunchedEffect
        var run: Job? = null
        interactions.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    run?.cancel()
                    run = launch { morph.riseOver(spanMillis) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    run?.cancel()
                    morph.floatValue = 0f
                }
            }
        }
    }
    return morph
}

/**
 * Raises this from 0 to 1 over [spanMillis] of frame time; not at all when animations are off. Never
 * lowers it: a 1 set meanwhile (the long press) stays and ends the rise.
 */
private suspend fun MutableFloatState.riseOver(spanMillis: Long) {
    if (spanMillis <= 0 || !ValueAnimator.areAnimatorsEnabled()) return
    val start = withFrameMillis { it }
    while (floatValue < 1f) {
        val now = withFrameMillis { it }
        floatValue = maxOf(floatValue, ((now - start).toFloat() / spanMillis).coerceIn(0f, 1f))
    }
}

/** The Recent header, its Clear action and one [RecentRow] per file; nothing when [recentFiles] is empty. */
@Composable
private fun RecentsSection(
    recentFiles: List<RecentFileUi>,
    onOpenRecent: (Uri) -> Unit = {},
    onRemoveRecent: (Uri) -> Unit = {},
    isLoading: Boolean = false,
    onClear: () -> Unit = {},
) {
    if (recentFiles.isEmpty()) return
    val c = mdColors()
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(28.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.welcome_recent_header),
                color = c.secondaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(R.string.welcome_recent_clear),
                color = c.accent,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button) { onClear() }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        recentFiles.forEach { r ->
            RecentRow(r, onOpenRecent, onRemoveRecent, isLoading)
        }
    }
}

@Composable
internal fun RecentRow(
    r: RecentFileUi,
    onOpenRecent: (Uri) -> Unit,
    onRemoveRecent: (Uri) -> Unit,
    isLoading: Boolean = false,
) {
    val c = mdColors()
    val nameColor = if (r.available) {
        c.primaryText
    } else {
        c.secondaryText.copy(alpha = 0.5f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = r.available && !isLoading, role = Role.Button) { onOpenRecent(r.uri) }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Description,
            contentDescription = null,
            tint = if (r.available) {
                c.secondaryText
            } else {
                c.secondaryText.copy(
                    alpha = 0.4f,
                )
            },
            modifier = Modifier.size(18.dp).dimmedWhen(isLoading),
        )
        Spacer(Modifier.width(12.dp))
        // The remove button to the right stays undimmed: it still works during a load.
        Column(modifier = Modifier.weight(1f).dimmedWhen(isLoading)) {
            // M-221: a name that does not fit keeps its last 8 characters, shortened in the middle.
            FileNameText(name = r.displayName, color = nameColor, fontSize = 15.sp)
            Text(
                text = if (r.available) {
                    relativeTime(r.lastOpened)
                } else {
                    stringResource(R.string.welcome_recent_unavailable, relativeTime(r.lastOpened))
                },
                color = c.secondaryText.copy(alpha = 0.6f),
                fontSize = 12.sp,
            )
        }
        val removeLabel = stringResource(R.string.welcome_recent_remove_description)
        Tooltip(removeLabel) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = removeLabel,
                tint = c.secondaryText.copy(alpha = 0.5f),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button) { onRemoveRecent(r.uri) }
                    .padding(4.dp)
                    .size(16.dp),
            )
        }
    }
}

/**
 * M-117: an action the load gate has switched off must LOOK switched off. `clickable(enabled = false)`
 * removes the click and the ripple and nothing else, so without this a disabled action rendered
 * exactly like an enabled one. The opacity is a theme token; every colour stays a token.
 *
 * Translucent by design, which is right for a control with no fill of its own (an outline, text, an
 * icon): whatever is behind it, the scrolling hedera watermark included, already shows through it when it
 * is enabled, so dimming cannot reveal anything new. A FILLED control is different: dimming turns
 * its opaque fill translucent. The Open square is the one such control, and uses
 * [dimmedOverWhen] instead.
 */
private fun Modifier.dimmedWhen(disabled: Boolean): Modifier = if (disabled) alpha(DISABLED_ACTION_ALPHA) else this

/**
 * When [disabled], the colour [dimmedWhen] would produce over [background], as an OPAQUE colour: the
 * same token opacity, pre-mixed. For a control drawn over something other than the plain background,
 * where a translucent fill would let that something show through.
 */
private fun Color.dimmedOverWhen(disabled: Boolean, background: Color): Color =
    if (disabled) copy(alpha = DISABLED_ACTION_ALPHA).compositeOver(background) else this

private fun relativeTime(ts: Long): String =
    DateUtils.getRelativeTimeSpanString(ts, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
