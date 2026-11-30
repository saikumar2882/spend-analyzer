package com.alpha.spendtracker.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.alpha.spendtracker.data.Spend
import com.alpha.spendtracker.ui.theme.Radius
import com.alpha.spendtracker.ui.theme.rememberReduceMotion

/*
 * "Open a log to edit it": the tapped/swiped row grows into the edit screen (a container transform built
 * on a Compose shared-bounds transition) and shrinks back into the row on the way out.
 *
 * How the pieces fit:
 *  - MainContainer wraps its screen-switch AnimatedContent in a SharedTransitionLayout and provides a
 *    [SpendMorphScope] to every screen ([SpendEditMorphProvider]). The bounds animation is a deferred
 *    animation on that same seekable Transition, so the predictive-back gesture scrubs it like the slide.
 *  - A row call site wraps its edit action in [morphingEdit] (arms the morph for that uuid) and tags its
 *    container with [spendRowMorph]. Only rows whose own gesture opened the editor arm it; edits started
 *    elsewhere (the calendar day sheet, the tablet detail pane, the FAB) leave [SpendEditMorphState.active]
 *    null and keep the ordinary slide.
 *  - The key is (uuid, origin screen), and only the one armed row carries a modifier, so the same log on two
 *    screens (Dashboard's recent list and History) never pairs up on an ordinary tab switch.
 *  - Nothing matches (row deleted, scrolled away, month collapsed, filter changed): sharedBounds simply finds
 *    no partner and the screens cross-fade. No crash path.
 *  - Off entirely when the user has animations turned off, and a no-op without the locals (tests, previews).
 */

/** The shared key: one log, on the screen the editor was opened from. */
data class SpendMorphKey(val uuid: String, val origin: Any)

/** A list's scroll position, so the origin screen comes back where it was and the row is there to shrink into. */
data class SpendListPosition(val index: Int, val offset: Int)

/**
 * Which log (if any) the edit screen morphs to and from. Hoisted in MainContainer, next to `editingSpend`.
 */
@Stable
class SpendEditMorphState internal constructor() {
    internal var reduceMotion: Boolean = false

    // Set by the row's own edit action, then consumed by [onEditorOpened] in the same click.
    private var armed: Pair<String, SpendListPosition?>? = null

    /** The morph of the edit screen open now (or just closed — kept so the close can pair up). */
    var active: SpendMorphKey? by mutableStateOf(null)
        private set

    // The origin list's position when the editor opened. AnimatedContent drops a screen's state when it
    // leaves, so without this the list came back at the top and the row was usually not there to shrink into.
    private var pendingRestore: SpendListPosition? = null

    internal fun arm(uuid: String, position: SpendListPosition?) {
        armed = uuid to position
    }

    /**
     * Called by every path that opens the edit screen, with the log being edited (null for a new one) and the
     * screen it was opened from. Morphs only when that log's own row armed it just now.
     */
    fun onEditorOpened(editing: Spend?, origin: Any) {
        val arm = armed
        armed = null
        if (!reduceMotion && editing != null && arm != null && arm.first == editing.uuid) {
            active = SpendMorphKey(editing.uuid, origin)
            pendingRestore = arm.second
        } else {
            active = null
            pendingRestore = null
        }
    }

    /** True when switching [initial] -> [target] is the open or close of the active morph. */
    fun morphsBetween(initial: Any, target: Any, editor: Any): Boolean {
        val key = active ?: return false
        if (reduceMotion) return false
        return (initial == key.origin && target == editor) || (initial == editor && target == key.origin)
    }

    /**
     * Called whenever the screen switch settles. Once it settles anywhere but the editor, the origin list has
     * been restored (or abandoned), so later visits to that screen start at the top as before. A cancelled
     * predictive-back gesture settles back on the editor and keeps the position for the real back.
     */
    fun onScreenSettled(onEditor: Boolean) {
        if (!onEditor) pendingRestore = null
    }

    internal fun restoreFor(screen: Any): SpendListPosition? =
        pendingRestore?.takeIf { active?.origin == screen }
}

@Composable
fun rememberSpendEditMorphState(): SpendEditMorphState {
    val reduceMotion = rememberReduceMotion()
    return remember { SpendEditMorphState() }.also { it.reduceMotion = reduceMotion }
}

/** What a screen inside the shared transition needs to tag a row. */
class SpendMorphScope internal constructor(
    internal val state: SpendEditMorphState,
    internal val sharedScope: SharedTransitionScope,
    internal val animatedScope: AnimatedVisibilityScope,
    internal val screen: Any,
) {
    // The screen's main list, registered by [rememberSpendMorphListState], read when a row arms.
    internal var listState: LazyListState? = null
}

val LocalSpendMorphScope = staticCompositionLocalOf<SpendMorphScope?> { null }

/** Provides the morph scope to one screen of the screen-switch AnimatedContent. */
@Composable
fun SpendEditMorphProvider(
    state: SpendEditMorphState,
    sharedScope: SharedTransitionScope,
    animatedScope: AnimatedVisibilityScope,
    screen: Any,
    content: @Composable () -> Unit,
) {
    val scope = remember(state, sharedScope, animatedScope, screen) {
        SpendMorphScope(state, sharedScope, animatedScope, screen)
    }
    CompositionLocalProvider(LocalSpendMorphScope provides scope, content = content)
}

/** The screen switch for the open/close pair: a cross-fade, so a sideways slide doesn't fight the growing row. */
fun spendMorphContentTransform(): ContentTransform = ContentTransform(
    targetContentEnter = fadeIn(tween(MORPH_FADE_MS)),
    initialContentExit = fadeOut(tween(MORPH_FADE_MS)),
    sizeTransform = SizeTransform(clip = false),
)

/**
 * [onEdit], but arming the morph first so this row grows into the editor. Use it for actions the row itself
 * performs (tap, swipe) — not for buttons elsewhere that happen to edit the same log.
 */
@Composable
fun morphingEdit(uuid: String, onEdit: () -> Unit): () -> Unit {
    val scope = LocalSpendMorphScope.current ?: return onEdit
    return {
        val list = scope.listState
        scope.state.arm(uuid, list?.let { SpendListPosition(it.firstVisibleItemIndex, it.firstVisibleItemScrollOffset) })
        onEdit()
    }
}

/**
 * A [LazyListState] for a screen whose rows morph: on the way back from the editor it starts where the list
 * was when the editor opened (otherwise as `rememberLazyListState()`).
 */
@Composable
fun rememberSpendMorphListState(): LazyListState {
    val scope = LocalSpendMorphScope.current
    val restore = remember { scope?.state?.restoreFor(scope.screen) }
    val listState = rememberLazyListState(restore?.index ?: 0, restore?.offset ?: 0)
    if (scope != null) {
        DisposableEffect(scope, listState) {
            scope.listState = listState
            onDispose { if (scope.listState === listState) scope.listState = null }
        }
    }
    return listState
}

/** Tags a log row's container (outermost, outside any swipe offset) as the small end of the morph. */
@Suppress("ComposableModifierFactory", "ModifierFactoryExtensionFunction")
@Composable
fun Modifier.spendRowMorph(uuid: String): Modifier {
    val scope = LocalSpendMorphScope.current ?: return this
    val key = scope.state.active
    if (key == null || key.uuid != uuid || key.origin != scope.screen) return this
    return with(scope.sharedScope) {
        this@spendRowMorph.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = scope.animatedScope,
            // The row hands over quickly on the way out and settles in last on the way back.
            enter = fadeIn(tween(durationMillis = 180, delayMillis = MORPH_BOUNDS_MS - 180)),
            exit = fadeOut(tween(durationMillis = 100)),
            boundsTransform = MorphBoundsTransform,
            resizeMode = MorphResizeMode,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(Radius.md)),
        )
    }
}

/** Tags the edit screen's root as the large end of the morph; a no-op unless a row armed it. */
@Suppress("ComposableModifierFactory", "ModifierFactoryExtensionFunction")
@Composable
fun Modifier.spendEditorMorph(): Modifier {
    val scope = LocalSpendMorphScope.current ?: return this
    val key = scope.state.active ?: return this
    // Row corners while small, square once it fills the screen; driven by the same (seekable) transition.
    val corner = scope.animatedScope.transition.animateDp(
        transitionSpec = { tween(MORPH_BOUNDS_MS, easing = FastOutSlowInEasing) },
        label = "spend-editor-corner",
    ) { if (it == EnterExitState.Visible) 0.dp else Radius.md }
    val shape = remember(corner) { AnimatedCornerShape(corner) }
    return with(scope.sharedScope) {
        this@spendEditorMorph.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = scope.animatedScope,
            enter = fadeIn(tween(durationMillis = 220, delayMillis = 60)),
            // Stays readable while it shrinks, fading only as it reaches the row.
            exit = fadeOut(tween(durationMillis = 180, delayMillis = MORPH_BOUNDS_MS - 220)),
            boundsTransform = MorphBoundsTransform,
            resizeMode = MorphResizeMode,
            // Above the row it grows out of.
            zIndexInOverlay = 1f,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

private const val MORPH_BOUNDS_MS = 350
private const val MORPH_FADE_MS = 250

private val MorphBoundsTransform = BoundsTransform { _, _ ->
    tween(MORPH_BOUNDS_MS, easing = FastOutSlowInEasing)
}

// Scale, not remeasure: each side keeps its own settled layout and is scaled to the animated width and
// clipped to its height, top-aligned. The editor (a Scaffold with a list and text fields) is never relaid
// out at row height on every frame, and since the row and the screen are about the same width there is
// almost no visible scaling — it reads as the editor being revealed from the row downwards.
private val MorphResizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopCenter)

/** A rounded rectangle whose radius is read at draw time, so animating it never recomposes. */
private class AnimatedCornerShape(private val radius: State<Dp>) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        RoundedCornerShape(radius.value).createOutline(size, layoutDirection, density)
}
