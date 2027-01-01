package runee.`fun`.keyboard.ime

import android.content.Context
import android.graphics.Rect as AndroidRect
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets as AndroidWindowInsets
import android.view.WindowManager
import androidx.annotation.DrawableRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.wrapContentWidth
import runee.`fun`.keyboard.KeyboardApp
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.data.AiTextAction
import runee.`fun`.keyboard.data.TotpGenerator
import runee.`fun`.keyboard.model.ClipboardItem
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.ui.theme.DarkBackground
import runee.`fun`.keyboard.ui.theme.DarkKeyboardKey
import runee.`fun`.keyboard.ui.theme.DarkKeyboardKeyPressed
import runee.`fun`.keyboard.ui.theme.DarkOnPrimary
import runee.`fun`.keyboard.ui.theme.DarkOutline
import runee.`fun`.keyboard.ui.theme.DarkPrimary
import runee.`fun`.keyboard.ui.theme.DarkSurface
import runee.`fun`.keyboard.ui.theme.DarkText
import runee.`fun`.keyboard.ui.theme.DarkTextSecondary
import runee.`fun`.keyboard.ui.theme.GeistFamily
import runee.`fun`.keyboard.ui.theme.GeistMonoFamily
import runee.`fun`.keyboard.ui.theme.LightBackground
import runee.`fun`.keyboard.ui.theme.LightKeyboardBoard
import runee.`fun`.keyboard.ui.theme.LightKeyboardChip
import runee.`fun`.keyboard.ui.theme.LightKeyboardKeyPressed
import runee.`fun`.keyboard.ui.theme.LightKeyboardOutline
import runee.`fun`.keyboard.ui.theme.LightOnPrimary
import runee.`fun`.keyboard.ui.theme.LightPrimary
import runee.`fun`.keyboard.ui.theme.LightSurfaceVariant
import runee.`fun`.keyboard.ui.theme.LightText
import runee.`fun`.keyboard.ui.theme.LightTextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

internal object KeyboardVisualDefaults {
    const val KEY_CANCEL_MOVE_RADIUS_DP = 112f
    const val LETTER_FONT_SIZE_SP = 30f
    const val LETTER_FONT_SIZE_FLOATING_SP = 23f
    const val SYMBOL_FONT_SIZE_SP = 26f
    const val SYMBOL_FONT_SIZE_FLOATING_SP = 20f
}

/** Efek getar ringan saat tombol keyboard disentuh (lebih halus dari KEYBOARD_TAP, tanpa izin VIBRATE). */
internal fun performLightKeyHaptic(view: View) {
    runCatching {
        view.performHapticFeedback(
            HapticFeedbackConstants.CLOCK_TICK,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        )
    }
}

/** Efek getar sangat halus untuk tiap langkah geser kursor trackpad spasi. */
internal fun performTrackpadStepHaptic(view: View) {
    runCatching {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            HapticFeedbackConstants.TEXT_HANDLE_MOVE
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(code, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
    }
}

internal data class KeyBoundsEntry(
    val id: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/**
 * Memilih tombol yang mengandung titik sentuh, atau tombol terdekat jika sentuhan jatuh di celah
 * maupun area tepi baris (tanpa celah mati, mengikuti perilaku KeyDetector HeliBoard).
 */
internal fun findNearestKeySlotId(x: Float, y: Float, entries: List<KeyBoundsEntry>): String? {
    var bestId: String? = null
    var bestDistSq = Float.MAX_VALUE
    for (entry in entries) {
        if (x >= entry.left && x <= entry.right && y >= entry.top && y <= entry.bottom) {
            return entry.id
        }
        val clampedX = x.coerceIn(entry.left, entry.right)
        val clampedY = y.coerceIn(entry.top, entry.bottom)
        val dx = x - clampedX
        val dy = y - clampedY
        val distSq = dx * dx + dy * dy
        if (distSq < bestDistSq) {
            bestDistSq = distSq
            bestId = entry.id
        }
    }
    return bestId
}

private class KeySlot(
    val id: String,
    var onTap: () -> Unit,
    var isBackspaceRepeat: Boolean = false,
    var isTapReorderFlushable: Boolean = false,
    var coords: LayoutCoordinates? = null
)

/**
 * Pelacak sentuh multi-jari yang mengunci tiap jari ke tombol saat DOWN tanpa celah mati
 * dan menjaga urutan ketikan cepat dua jempol tetap utuh.
 */
private class KeyPointersTracker(
    private val scope: CoroutineScope,
    private val cancelMoveRadiusPx: Float,
    private val onKeyPressHaptic: () -> Unit = {},
) {
    private class ActivePointer(
        val id: PointerId,
        val slot: KeySlot,
        val downPosInGrid: Offset,
        var job: Job? = null,
        var repeated: Boolean = false,
        var committed: Boolean = false,
        var cancelled: Boolean = false
    )

    var gridCoords: LayoutCoordinates? = null
    var ignoreDownAboveY: Float = 0f
    var redirectShiftToA: Boolean = false
    private val slots = LinkedHashMap<String, KeySlot>(48)
    private val activePointers = LinkedHashMap<PointerId, ActivePointer>(8)
    val pressedCounts = mutableStateMapOf<String, Int>()

    fun registerSlot(slot: KeySlot) {
        slots[slot.id] = slot
    }

    fun unregisterSlot(slotId: String) {
        slots.remove(slotId)
        val iter = activePointers.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            val ap = entry.value
            if (ap.slot.id == slotId) {
                ap.job?.cancel()
                iter.remove()
            }
        }
        pressedCounts.remove(slotId)
    }

    fun hasPointer(id: PointerId): Boolean = activePointers.containsKey(id)

    fun shouldIgnoreDown(posInGrid: Offset): Boolean =
        ignoreDownAboveY > 0f && posInGrid.y < ignoreDownAboveY

    fun findSlotAt(posInGrid: Offset, gCoords: LayoutCoordinates): KeySlot? {
        if (!gCoords.isAttached) return null
        val entries = ArrayList<KeyBoundsEntry>(slots.size)
        for (slot in slots.values) {
            val kCoords = slot.coords ?: continue
            if (!kCoords.isAttached) continue
            val topLeft = try {
                gCoords.localPositionOf(kCoords, Offset.Zero)
            } catch (_: IllegalArgumentException) {
                continue
            }
            entries.add(
                KeyBoundsEntry(
                    id = slot.id,
                    left = topLeft.x,
                    top = topLeft.y,
                    right = topLeft.x + kCoords.size.width.toFloat(),
                    bottom = topLeft.y + kCoords.size.height.toFloat(),
                )
            )
        }
        val rawSlotId = findNearestKeySlotId(posInGrid.x, posInGrid.y, entries) ?: return null
        val slotId = if (redirectShiftToA && rawSlotId == "qwerty_shift" && slots.containsKey("qwerty_a")) {
            "qwerty_a"
        } else {
            rawSlotId
        }
        return slots[slotId]
    }

    private fun incrementPressed(slotId: String) {
        pressedCounts[slotId] = (pressedCounts[slotId] ?: 0) + 1
    }

    private fun decrementPressed(slotId: String) {
        val cur = pressedCounts[slotId] ?: 0
        if (cur <= 1) {
            pressedCounts.remove(slotId)
        } else {
            pressedCounts[slotId] = cur - 1
        }
    }

    fun handleDown(id: PointerId, posInGrid: Offset, slot: KeySlot) {
        if (activePointers.containsKey(id)) {
            cancelPointer(id)
        }
        val ap = ActivePointer(id = id, slot = slot, downPosInGrid = posInGrid)
        activePointers[id] = ap
        incrementPressed(slot.id)
        onKeyPressHaptic()

        if (slot.isBackspaceRepeat) {
            ap.job = scope.launch {
                delay(380L)
                if (!activePointers.containsKey(id) || ap.cancelled) return@launch
                ap.repeated = true
                while (activePointers.containsKey(id) && !ap.cancelled) {
                    onKeyPressHaptic()
                    ap.slot.onTap()
                    delay(60L)
                }
            }
        }
    }

    fun handleMove(id: PointerId, posInGrid: Offset) {
        val ap = activePointers[id] ?: return
        if (ap.cancelled) return
        if ((posInGrid - ap.downPosInGrid).getDistance() > cancelMoveRadiusPx) {
            ap.cancelled = true
            ap.job?.cancel()
            decrementPressed(ap.slot.id)
        }
    }

    fun handleUp(id: PointerId) {
        val target = activePointers[id]
        var toFlush: ArrayList<ActivePointer>? = null
        if (activePointers.size > 1 && target != null && !target.cancelled && !target.committed) {
            for (ap in activePointers.values) {
                if (ap.id == id) break
                if (ap.slot.isTapReorderFlushable && !ap.committed && !ap.cancelled) {
                    val list = toFlush ?: ArrayList<ActivePointer>(2).also { toFlush = it }
                    list.add(ap)
                }
            }
        }
        if (toFlush != null) {
            for (earlier in toFlush!!) {
                earlier.committed = true
                earlier.job?.cancel()
                earlier.slot.onTap()
            }
        }

        val ap = activePointers.remove(id) ?: return
        ap.job?.cancel()
        if (!ap.cancelled) {
            decrementPressed(ap.slot.id)
            if (!ap.committed) {
                when {
                    ap.slot.isBackspaceRepeat -> {
                        if (!ap.repeated) {
                                    ap.slot.onTap()
                        }
                    }
                    else -> ap.slot.onTap()
                }
            }
        }
    }

    fun cancelPointer(id: PointerId) {
        val ap = activePointers.remove(id) ?: return
        ap.job?.cancel()
        if (!ap.cancelled) {
            decrementPressed(ap.slot.id)
        }
    }

    fun cancelAll() {
        val keys = activePointers.keys.toList()
        for (id in keys) {
            cancelPointer(id)
        }
    }
}

@Composable
private fun rememberKeyPointersTracker(): KeyPointersTracker {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val view = LocalView.current
    val currentView by rememberUpdatedState(view)
    val cancelMoveRadiusPx = with(density) { KeyboardVisualDefaults.KEY_CANCEL_MOVE_RADIUS_DP.dp.toPx() }
    val tracker = remember(scope, cancelMoveRadiusPx) {
        KeyPointersTracker(
            scope = scope,
            cancelMoveRadiusPx = cancelMoveRadiusPx,
            onKeyPressHaptic = { performLightKeyHaptic(currentView) },
        )
    }
    DisposableEffect(tracker) {
        onDispose { tracker.cancelAll() }
    }
    return tracker
}

private fun Modifier.keyPointersSurface(tracker: KeyPointersTracker): Modifier =
    this
        .onGloballyPositioned { tracker.gridCoords = it }
        .pointerInput(tracker) {
            awaitPointerEventScope {
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val gCoords = tracker.gridCoords ?: continue
                        if (!gCoords.isAttached) continue
                        for (change in event.changes) {
                            if (change.changedToDown()) {
                                if (tracker.shouldIgnoreDown(change.position)) continue
                                val hitSlot = tracker.findSlotAt(change.position, gCoords)
                                if (hitSlot != null) {
                                    change.consume()
                                    tracker.handleDown(change.id, change.position, hitSlot)
                                }
                            } else if (change.changedToUpIgnoreConsumed()) {
                                if (tracker.hasPointer(change.id)) {
                                    change.consume()
                                    tracker.handleUp(change.id)
                                }
                            } else if (change.pressed && tracker.hasPointer(change.id)) {
                                change.consume()
                                tracker.handleMove(change.id, change.position)
                            }
                        }
                    }
                } finally {
                    tracker.cancelAll()
                }
            }
        }

@Composable
private fun rememberRegisteredKeySlot(
    tracker: KeyPointersTracker?,
    slotId: String,
    onTap: () -> Unit,
    isBackspaceRepeat: Boolean = false,
    isTapReorderFlushable: Boolean = false,
): KeySlot? {
    if (tracker == null) return null
    val slot = remember(tracker, slotId) { KeySlot(id = slotId, onTap = onTap) }
    SideEffect {
        slot.onTap = onTap
        slot.isBackspaceRepeat = isBackspaceRepeat
        slot.isTapReorderFlushable = isTapReorderFlushable
    }
    DisposableEffect(tracker, slotId) {
        tracker.registerSlot(slot)
        onDispose {
            tracker.unregisterSlot(slotId)
        }
    }
    return slot
}

@Immutable
private data class KeyboardPalette(
    val boardBg: Color,
    val stripBg: Color,
    val keyBg: Color,
    val keyPressedBg: Color,
    val accentBg: Color,
    val accentContent: Color,
    val keyText: Color,
    val keyHintText: Color,
    val borderColor: Color,
    val chipBg: Color,
    val chipHighlightBg: Color,
    val scrim: Color
)

// Palet IME eksplisit dari token tema (06-ui.md §2 + pengecualian keyboard di
// Color.kt), sama dengan acuan preview ImePreviews. KeyboardView tidak berada di
// dalam KeyboardTheme, jadi token Light*/Dark* dipilih lewat isSystemInDarkTheme().
// Aksen aktif/terpilih netral primary/onPrimary; tanpa warna aksen.
private fun defaultKeyboardPalette(darkTheme: Boolean): KeyboardPalette = if (darkTheme) {
    KeyboardPalette(
        boardBg = DarkBackground,
        stripBg = DarkSurface,
        keyBg = DarkKeyboardKey,
        keyPressedBg = DarkKeyboardKeyPressed,
        accentBg = DarkPrimary,
        accentContent = DarkOnPrimary,
        keyText = DarkText,
        keyHintText = DarkTextSecondary,
        borderColor = DarkOutline,
        chipBg = DarkKeyboardKey,
        chipHighlightBg = DarkKeyboardKeyPressed,
        scrim = DarkBackground.copy(alpha = 0.42f)
    )
} else {
    KeyboardPalette(
        boardBg = LightKeyboardBoard,
        stripBg = LightKeyboardBoard,
        keyBg = LightBackground,
        keyPressedBg = LightKeyboardKeyPressed,
        accentBg = LightPrimary,
        accentContent = LightOnPrimary,
        keyText = LightText,
        keyHintText = LightTextSecondary,
        borderColor = LightKeyboardOutline,
        chipBg = LightSurfaceVariant,
        chipHighlightBg = LightKeyboardChip,
        scrim = LightPrimary.copy(alpha = 0.18f)
    )
}

@Immutable
data class ImeSystemBarInsets(
    val leftPx: Int = 0,
    val topPx: Int = 0,
    val rightPx: Int = 0,
    val bottomPx: Int = 0
)

internal fun mergeSystemBarInsets(a: ImeSystemBarInsets, b: ImeSystemBarInsets): ImeSystemBarInsets =
    ImeSystemBarInsets(
        leftPx = maxOf(a.leftPx, b.leftPx),
        topPx = maxOf(a.topPx, b.topPx),
        rightPx = maxOf(a.rightPx, b.rightPx),
        bottomPx = maxOf(a.bottomPx, b.bottomPx)
    )

internal fun readFallbackSystemBarInsets(context: Context, view: View?): ImeSystemBarInsets {
    var result = ImeSystemBarInsets()
    if (view != null) {
        val compat = ViewCompat.getRootWindowInsets(view)
        if (compat != null) {
            val mask = WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
            val ins = compat.getInsetsIgnoringVisibility(mask)
            result = mergeSystemBarInsets(result, ImeSystemBarInsets(ins.left, ins.top, ins.right, ins.bottom))
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching {
            val wm = context.getSystemService(WindowManager::class.java)
            val ins = wm?.currentWindowMetrics?.windowInsets?.getInsetsIgnoringVisibility(
                AndroidWindowInsets.Type.navigationBars() or AndroidWindowInsets.Type.displayCutout()
            )
            if (ins != null) {
                result = mergeSystemBarInsets(result, ImeSystemBarInsets(ins.left, ins.top, ins.right, ins.bottom))
            }
        }
    }
    return result
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyboardView(
    controller: KeyboardController,
    settings: KeyboardSettings,
    personalEntries: List<PersonalDictionaryEntry>,
    clipboardItems: List<ClipboardItem>,
    onPasteClipboard: (String) -> Unit,
    onPasteClipboardItem: ((ClipboardItem) -> Unit)? = null,
    onMoveClipboardItemToSnip: (ClipboardItem) -> Unit = {},
    onRequestCtrlPaste: (() -> Unit)? = null,
    onCopySelectionToClipboard: (String) -> Unit,
    onShowInputMethodPicker: () -> Unit = {},
    onToggleFloatingMode: () -> Unit = {},
    onSaveFloatingPosition: (Float, Float) -> Unit = { _, _ -> },
    onFloatingBoundsChanged: (AndroidRect) -> Unit = {},
    onAiActionTap: (AiTextAction) -> Unit = {},
    onAiCancelTap: () -> Unit = {},
    applySystemBarInsets: Boolean = false,
    isImeFloatingOverlay: Boolean = false,
    minimumSystemBarInsets: ImeSystemBarInsets = ImeSystemBarInsets(),
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val palette = remember(isDark) { defaultKeyboardPalette(isDark) }
    val keyFontFamily = GeistFamily
    val chipFontFamily = GeistFamily
    val keyFontStyle = FontStyle.Normal
    val isFloating = settings.floatingModeEnabled
    val context = LocalContext.current
    val localView = LocalView.current
    val configuration = LocalConfiguration.current
    val fallbackSystemBarInsets = remember(applySystemBarInsets, context, localView, configuration, minimumSystemBarInsets) {
        if (applySystemBarInsets) {
            mergeSystemBarInsets(minimumSystemBarInsets, readFallbackSystemBarInsets(context, localView))
        } else {
            ImeSystemBarInsets()
        }
    }

    val currentSettings by rememberUpdatedState(settings)
    val currentPersonalEntries by rememberUpdatedState(personalEntries)
    val currentClipboardItems by rememberUpdatedState(clipboardItems)
    val currentOnToggleFloatingMode by rememberUpdatedState(onToggleFloatingMode)
    val currentOnSaveFloatingPosition by rememberUpdatedState(onSaveFloatingPosition)
    val currentOnFloatingBoundsChanged by rememberUpdatedState(onFloatingBoundsChanged)
    val currentOnPasteClipboard by rememberUpdatedState(onPasteClipboard)
    val currentOnPasteClipboardItem by rememberUpdatedState(onPasteClipboardItem)
    val currentOnMoveClipboardItemToSnip by rememberUpdatedState(onMoveClipboardItemToSnip)
    val currentOnRequestCtrlPaste by rememberUpdatedState(onRequestCtrlPaste)
    val onToggleFloatingModeStable = remember {
        { currentOnToggleFloatingMode() }
    }
    val onPasteClipboardItemStable = remember {
        { item: ClipboardItem ->
            val itemHandler = currentOnPasteClipboardItem
            if (itemHandler != null) {
                itemHandler(item)
            } else {
                currentOnPasteClipboard(item.preview)
            }
        }
    }
    val onMoveClipboardItemToSnipStable = remember {
        { item: ClipboardItem ->
            currentOnMoveClipboardItemToSnip(item)
        }
    }
    val onRequestCtrlPasteStable = remember(controller) {
        {
            val reqPaste = currentOnRequestCtrlPaste
            if (reqPaste != null) {
                reqPaste()
            } else {
                val latestPreview = currentClipboardItems.firstOrNull()?.preview.orEmpty()
                controller.onCtrlPaste(latestPreview, currentSettings, currentPersonalEntries)
            }
        }
    }

    LaunchedEffect(isFloating) {
        if (!isFloating) {
            currentOnFloatingBoundsChanged(AndroidRect())
        }
    }

    // Kode A2F berganti tiap 30 detik: selama pintasan A2F aktif, hitung ulang tepat di batas periode.
    LaunchedEffect(controller.isA2fActive) {
        while (controller.isA2fActive) {
            delay(TotpGenerator.millisUntilNextPeriod() + 50L)
            controller.refreshA2fCode()
        }
    }

    val density = LocalDensity.current

    val totalHeightDp = remember(settings.heightPreset) {
        KeyboardLayoutMetrics.totalHeightDp(settings.heightEnum.keyHeightDp).dp
    }

    @Composable
    fun KeyboardInnerContent(innerModifier: Modifier = Modifier) {
        var periodPopupDimActive by remember { mutableStateOf(false) }
        val scrimColor = palette.scrim
        Box(
            modifier = innerModifier.focusProperties { canFocus = false }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Top Strip: Left = Suggestions / blank, Right = Fixed-position & fixed-size Utility Toolbar
                Box(modifier = Modifier.fillMaxWidth()) {
                    TopUtilityAndSuggestionBar(
                        controller = controller,
                        palette = palette,
                        settings = settings,
                        personalEntries = personalEntries,
                        chipFontFamily = chipFontFamily,
                        keyFontStyle = keyFontStyle,
                        isFloating = isFloating,
                        onToggleFloatingMode = onToggleFloatingModeStable,
                        onAiActionTap = onAiActionTap,
                        onAiCancelTap = onAiCancelTap
                    )
                    if (periodPopupDimActive) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(scrimColor)
                        )
                    }
                }

                KeyboardBodyContent(
                    controller = controller,
                    settings = settings,
                    personalEntries = personalEntries,
                    clipboardItems = clipboardItems,
                    palette = palette,
                    scrimColor = scrimColor,
                    keyFontFamily = keyFontFamily,
                    keyFontStyle = keyFontStyle,
                    totalHeightDp = totalHeightDp,
                    isFloating = isFloating,
                    onPeriodPopupVisibilityChanged = { visible -> periodPopupDimActive = visible },
                    onPasteClipboardItem = onPasteClipboardItemStable,
                    onMoveClipboardItemToSnip = onMoveClipboardItemToSnipStable,
                    onRequestCtrlPaste = onRequestCtrlPasteStable,
                    onCopySelectionToClipboard = onCopySelectionToClipboard,
                    onShowInputMethodPicker = onShowInputMethodPicker,
                )
            }
        }
    }

    if (!isFloating) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            color = palette.boardBg
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (applySystemBarInsets) {
                            Modifier.windowInsetsPadding(
                                WindowInsets.navigationBars
                                    .union(WindowInsets.navigationBarsIgnoringVisibility)
                                    .union(WindowInsets.displayCutout)
                                    .union(
                                        WindowInsets(
                                            left = fallbackSystemBarInsets.leftPx,
                                            top = fallbackSystemBarInsets.topPx,
                                            right = fallbackSystemBarInsets.rightPx,
                                            bottom = fallbackSystemBarInsets.bottomPx
                                        )
                                    )
                                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
                KeyboardInnerContent(innerModifier = Modifier.fillMaxWidth())
            }
        }
    } else {
        // Mode Mengambang: lebar tetap 70% dari lebar vertikal (portrait) Android, tidak dapat diubah ukuran,
        // posisi dapat digeser bebas dan diingat dari terakhir kali.
        val metrics = context.resources.displayMetrics
        val rawFloatingWidthDp = with(density) {
            KeyboardLayoutMetrics.floatingWidthPx(metrics.widthPixels, metrics.heightPixels).toDp()
        }
        val overlayRootModifier = if (isImeFloatingOverlay) {
            val fullScreenHeightDp = with(density) { metrics.heightPixels.toDp() }
            modifier
                .fillMaxWidth()
                .height(fullScreenHeightDp)
                .windowInsetsPadding(
                    WindowInsets.systemBars
                        .union(WindowInsets.systemBarsIgnoringVisibility)
                        .union(WindowInsets.displayCutout)
                        .union(
                            WindowInsets(
                                left = fallbackSystemBarInsets.leftPx,
                                top = fallbackSystemBarInsets.topPx,
                                right = fallbackSystemBarInsets.rightPx,
                                bottom = fallbackSystemBarInsets.bottomPx
                            )
                        )
                )
        } else {
            modifier.fillMaxSize()
        }

        Box(modifier = overlayRootModifier) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val floatingWidthDp = rawFloatingWidthDp.coerceAtMost(maxWidth)
            val containerWidthPx = constraints.maxWidth.toFloat()
            val containerHeightPx = constraints.maxHeight.toFloat()
            var cardWidthPx by remember { mutableFloatStateOf(with(density) { floatingWidthDp.toPx() }) }
            var cardHeightPx by remember { mutableFloatStateOf(with(density) { (totalHeightDp + 28.dp).toPx() }) }

            var isDraggingFloating by remember { mutableStateOf(false) }
            var dragOffsetX by remember { mutableFloatStateOf(0f) }
            var dragOffsetY by remember { mutableFloatStateOf(0f) }
            var pendingNormX by remember { mutableStateOf<Float?>(null) }
            var pendingNormY by remember { mutableStateOf<Float?>(null) }

            LaunchedEffect(settings.floatingPosX, settings.floatingPosY) {
                pendingNormX = null
                pendingNormY = null
            }

            val maxX = (containerWidthPx - cardWidthPx).coerceAtLeast(0f)
            val maxY = (containerHeightPx - cardHeightPx).coerceAtLeast(0f)
            val currentMaxX by rememberUpdatedState(maxX)
            val currentMaxY by rememberUpdatedState(maxY)

            val activeNormX = (pendingNormX ?: settings.floatingPosX).coerceIn(0f, 1f)
            val activeNormY = (pendingNormY ?: settings.floatingPosY).coerceIn(0f, 1f)
            val displayX = if (isDraggingFloating) {
                dragOffsetX.coerceIn(0f, maxX)
            } else {
                activeNormX * maxX
            }
            val displayY = if (isDraggingFloating) {
                dragOffsetY.coerceIn(0f, maxY)
            } else {
                activeNormY * maxY
            }

            Surface(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = displayX.roundToInt(),
                            y = displayY.roundToInt()
                        )
                    }
                    .width(floatingWidthDp)
                    .wrapContentHeight()
                    .onSizeChanged { size ->
                        cardWidthPx = size.width.toFloat()
                        cardHeightPx = size.height.toFloat()
                    }
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInWindow()
                        currentOnFloatingBoundsChanged(
                            AndroidRect(
                                b.left.roundToInt(),
                                b.top.roundToInt(),
                                b.right.roundToInt(),
                                b.bottom.roundToInt()
                            )
                        )
                    }
                    .testTag("floating_keyboard_container"),
                shape = RoundedCornerShape(24.dp),
                color = palette.boardBg,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, palette.borderColor)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    KeyboardInnerContent(innerModifier = Modifier.fillMaxWidth())

                    // Drag handle bar (fixed position-drag only, strictly NO resize handle)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .background(palette.stripBg)
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = {
                                        isDraggingFloating = true
                                        val startNormX = (pendingNormX ?: currentSettings.floatingPosX).coerceIn(0f, 1f)
                                        val startNormY = (pendingNormY ?: currentSettings.floatingPosY).coerceIn(0f, 1f)
                                        dragOffsetX = startNormX * currentMaxX
                                        dragOffsetY = startNormY * currentMaxY
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetX = (dragOffsetX + dragAmount.x).coerceIn(0f, currentMaxX)
                                        dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(0f, currentMaxY)
                                    },
                                    onDragEnd = {
                                        val normX = if (currentMaxX > 0f) {
                                            (dragOffsetX / currentMaxX).coerceIn(0f, 1f)
                                        } else {
                                            currentSettings.floatingPosX
                                        }
                                        val normY = if (currentMaxY > 0f) {
                                            (dragOffsetY / currentMaxY).coerceIn(0f, 1f)
                                        } else {
                                            currentSettings.floatingPosY
                                        }
                                        pendingNormX = normX
                                        pendingNormY = normY
                                        isDraggingFloating = false
                                        currentOnSaveFloatingPosition(normX, normY)
                                    },
                                    onDragCancel = {
                                        val normX = if (currentMaxX > 0f) {
                                            (dragOffsetX / currentMaxX).coerceIn(0f, 1f)
                                        } else {
                                            currentSettings.floatingPosX
                                        }
                                        val normY = if (currentMaxY > 0f) {
                                            (dragOffsetY / currentMaxY).coerceIn(0f, 1f)
                                        } else {
                                            currentSettings.floatingPosY
                                        }
                                        pendingNormX = normX
                                        pendingNormY = normY
                                        isDraggingFloating = false
                                        currentOnSaveFloatingPosition(normX, normY)
                                    }
                                )
                            }
                            .semantics { contentDescription = KeyboardApp.getString(R.string.cd_drag_floating) }
                            .testTag("floating_drag_handle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(palette.keyHintText.copy(alpha = 0.55f))
                            )
                            Icon(
                                painter = painterResource(R.drawable.ic_ph_dots_six_vertical),
                                contentDescription = null,
                                tint = palette.keyHintText.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun KeyboardBodyContent(
    controller: KeyboardController,
    settings: KeyboardSettings,
    personalEntries: List<PersonalDictionaryEntry>,
    clipboardItems: List<ClipboardItem>,
    palette: KeyboardPalette,
    scrimColor: Color,
    keyFontFamily: FontFamily,
    keyFontStyle: FontStyle,
    totalHeightDp: Dp,
    isFloating: Boolean,
    onPeriodPopupVisibilityChanged: (Boolean) -> Unit,
    onPasteClipboardItem: (ClipboardItem) -> Unit,
    onMoveClipboardItemToSnip: (ClipboardItem) -> Unit,
    onRequestCtrlPaste: () -> Unit,
    onCopySelectionToClipboard: (String) -> Unit,
    onShowInputMethodPicker: () -> Unit,
) {
    val bodyHeightDp = totalHeightDp - KeyboardLayoutMetrics.TOP_BAR_HEIGHT_DP.dp
    // Tinggi badan dikunci tepat satu nilai dp untuk QWERTY, simbol, dan papan klip agar
    // peralihan ?123 tidak mengubah tinggi jendela IME 1-2 px pada kepadatan layar pecahan
    // (yang memicu resize visualViewport Chrome/AI Studio dan menggeser kursor ke ujung teks).
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(bodyHeightDp)
            .testTag("keyboard_body_container")
    ) {
        when (controller.utilityPanel) {
            UtilityPanel.CLIPBOARD -> {
                ClipboardPanel(
                    palette = palette,
                    items = clipboardItems,
                    enabled = settings.clipboardHistoryEnabled,
                    height = bodyHeightDp,
                    onPasteItem = { item ->
                        onPasteClipboardItem(item)
                        controller.closeUtilityPanel()
                    },
                    onMoveItemToSnip = onMoveClipboardItemToSnip
                )
            }
            UtilityPanel.NONE -> {
                KeyboardGridContainer(
                    bodyHeightDp = bodyHeightDp,
                    controller = controller,
                    settings = settings,
                    personalEntries = personalEntries,
                    palette = palette,
                    scrimColor = scrimColor,
                    keyFontFamily = keyFontFamily,
                    keyFontStyle = keyFontStyle,
                    isFloating = isFloating,
                    onPeriodPopupVisibilityChanged = onPeriodPopupVisibilityChanged,
                    onCopySelectionToClipboard = onCopySelectionToClipboard,
                    onRequestCtrlPaste = onRequestCtrlPaste,
                    onShowInputMethodPicker = onShowInputMethodPicker,
                )
            }
        }
    }
}

@Composable
private fun TopUtilityAndSuggestionBar(
    controller: KeyboardController,
    palette: KeyboardPalette,
    settings: KeyboardSettings,
    personalEntries: List<PersonalDictionaryEntry>,
    chipFontFamily: FontFamily,
    keyFontStyle: FontStyle,
    isFloating: Boolean,
    onToggleFloatingMode: () -> Unit,
    onAiActionTap: (AiTextAction) -> Unit = {},
    onAiCancelTap: () -> Unit = {}
) {
    val barHeight = if (isFloating) 40.dp else 44.dp
    val hPadding = if (isFloating) 4.dp else 6.dp
    val btnSize = if (isFloating) 28.dp else 34.dp
    val iconSize = if (isFloating) 15.dp else 18.dp
    val statusMsg = controller.clipboardStatusMessage
    val dividerColor = palette.borderColor
    val columnDividerColor = palette.keyText.copy(alpha = 0.16f)
    val localView = LocalView.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(barHeight)
            .background(palette.stripBg)
            .drawBehind {
                val strokePx = 0.5.dp.toPx()
                val halfStroke = strokePx / 2f
                drawLine(
                    color = dividerColor,
                    start = Offset(0f, halfStroke),
                    end = Offset(size.width, halfStroke),
                    strokeWidth = strokePx
                )
                drawLine(
                    color = dividerColor,
                    start = Offset(0f, size.height - halfStroke),
                    end = Offset(size.width, size.height - halfStroke),
                    strokeWidth = strokePx
                )
            }
            .padding(horizontal = hPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isFloating) 4.dp else 6.dp)
    ) {
        // Left side: Suggestion area (copied text stays in Clipboard panel only; never replaces suggestions)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .testTag("suggestion_strip_slot"),
            contentAlignment = Alignment.CenterStart
        ) {
            when {
                !statusMsg.isNullOrBlank() -> {
                    Text(
                        text = statusMsg,
                        fontFamily = GeistFamily,
                        color = palette.accentBg,
                        fontSize = if (isFloating) 11.sp else 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 6.dp)
                            .testTag("clipboard_status_banner")
                    )
                }
                controller.utilityPanel == UtilityPanel.NONE && controller.aiLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("ai_loading_bar"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(2f)
                                .fillMaxHeight()
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = stringResource(R.string.ai_status_processing),
                                fontFamily = GeistFamily,
                                color = palette.keyHintText,
                                fontSize = if (isFloating) 11.sp else 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        SuggestionColumnDivider(color = columnDividerColor, tag = "ai_loading_divider")
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .focusProperties { canFocus = false }
                                .clickable {
                                    performLightKeyHaptic(localView)
                                    onAiCancelTap()
                                }
                                .testTag("ai_cancel_chip"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.ai_action_cancel),
                                fontFamily = GeistFamily,
                                color = palette.accentBg,
                                fontSize = if (isFloating) 11.5.sp else 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
                controller.utilityPanel == UtilityPanel.NONE && controller.aiUndoOriginalText != null -> {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .focusProperties { canFocus = false }
                            .clickable {
                                performLightKeyHaptic(localView)
                                controller.onAiUndoTap()
                            }
                            .testTag("ai_undo_chip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ph_arrow_counter_clockwise),
                            contentDescription = stringResource(R.string.ai_action_undo),
                            tint = palette.accentBg,
                            modifier = Modifier.size(if (isFloating) 14.dp else 16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.ai_action_undo),
                            fontFamily = GeistFamily,
                            color = palette.accentBg,
                            fontSize = if (isFloating) 12.sp else 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                controller.utilityPanel == UtilityPanel.NONE && controller.canShowAiActions(settings) -> {
                    val items = listOf(
                        AiTextAction.FIX to Pair(stringResource(R.string.ai_action_fix), "ai_action_fix"),
                        AiTextAction.TRANSLATE to Pair(stringResource(R.string.ai_action_translate), "ai_action_translate"),
                        AiTextAction.FORMAL to Pair(stringResource(R.string.ai_action_formal), "ai_action_formal"),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("ai_actions_bar"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items.forEachIndexed { idx, (action, labelAndTag) ->
                            if (idx > 0) {
                                SuggestionColumnDivider(color = columnDividerColor, tag = "ai_divider_$idx")
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .focusProperties { canFocus = false }
                                    .clickable {
                                        performLightKeyHaptic(localView)
                                        onAiActionTap(action)
                                    }
                                    .testTag(labelAndTag.second),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = labelAndTag.first,
                                    fontFamily = GeistFamily,
                                    color = palette.accentBg,
                                    fontSize = if (isFloating) 11.5.sp else 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                controller.utilityPanel == UtilityPanel.NONE && controller.isA2fActive -> {
                    A2fChipsRow(
                        chips = controller.a2fChips,
                        dividerColor = columnDividerColor,
                        palette = palette,
                        isFloating = isFloating,
                        onVisiblePagesChanged = controller::onA2fPagesVisible,
                        onTap = { chip ->
                            controller.onA2fChipTap(chip, personalEntries)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                controller.utilityPanel == UtilityPanel.NONE && controller.folderSuggestions.isNotEmpty() -> {
                    FolderWordsRow(
                        words = controller.folderSuggestions,
                        dividerColor = columnDividerColor,
                        palette = palette,
                        fontFamily = chipFontFamily,
                        fontStyle = keyFontStyle,
                        isFloating = isFloating,
                        onTap = { word ->
                            controller.onFolderWordTap(word, settings, personalEntries)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                controller.utilityPanel == UtilityPanel.NONE -> {
                    SuggestionChipsRow(
                        suggestions = controller.suggestions,
                        primaryAutoCorrect = controller.primaryAutoCorrect,
                        dividerColor = columnDividerColor,
                        palette = palette,
                        fontFamily = chipFontFamily,
                        fontStyle = keyFontStyle,
                        isFloating = isFloating,
                        onTap = { word ->
                            controller.onSuggestionTap(word, settings, personalEntries)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                else -> {
                    Spacer(Modifier.fillMaxSize())
                }
            }
        }

        // Pemisah tipis seragam antara kolom saran dan toolbar ikon kanan.
        SuggestionColumnDivider(color = columnDividerColor, tag = "suggestion_toolbar_divider")

        // Right side: Fixed-position, fixed-size utility toolbar (never shifts or wraps)
        FixedToolbarIconRow(
            controller = controller,
            palette = palette,
            floatingModeEnabled = settings.floatingModeEnabled,
            btnSize = btnSize,
            iconSize = iconSize,
            onToggleFloatingMode = onToggleFloatingMode,
            modifier = Modifier
                .wrapContentWidth()
                .testTag("ime_fixed_toolbar")
        )
    }
}

@Composable
private fun FixedToolbarIconRow(
    controller: KeyboardController,
    palette: KeyboardPalette,
    floatingModeEnabled: Boolean,
    btnSize: Dp,
    iconSize: Dp,
    onToggleFloatingMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UtilityIconButton(
            icon = R.drawable.ic_ph_clipboard_text,
            contentDesc = stringResource(R.string.cd_clipboard),
            active = controller.utilityPanel == UtilityPanel.CLIPBOARD,
            palette = palette,
            buttonSize = btnSize,
            iconSize = iconSize,
            modifier = Modifier.testTag("ime_clipboard_button"),
            onClick = {
                controller.toggleUtilityPanel(UtilityPanel.CLIPBOARD)
            }
        )
        UtilityIconButton(
            icon = R.drawable.ic_ph_gear,
            contentDesc = stringResource(R.string.cd_settings),
            active = false,
            palette = palette,
            buttonSize = btnSize,
            iconSize = iconSize,
            modifier = Modifier.testTag("ime_settings_button"),
            onClick = {
                controller.onOpenSettings()
            }
        )
        UtilityIconButton(
            icon = R.drawable.ic_ph_picture_in_picture,
            contentDesc = stringResource(R.string.cd_floating_mode),
            active = floatingModeEnabled,
            palette = palette,
            buttonSize = btnSize,
            iconSize = iconSize,
            modifier = Modifier.testTag("ime_floating_mode_toggle"),
            onClick = {
                onToggleFloatingMode()
            }
        )
    }
}

@Composable
private fun UtilityIconButton(
    @DrawableRes icon: Int,
    contentDesc: String,
    active: Boolean,
    palette: KeyboardPalette,
    buttonSize: Dp = 34.dp,
    iconSize: Dp = 18.dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val view = LocalView.current
    Box(
        modifier = modifier
            .size(buttonSize)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) palette.chipHighlightBg else Color.Transparent)
            // Tombol utilitas tidak menerima fokus (Enter/panah keyboard fisik) dan tidak punya ripple.
            .focusProperties { canFocus = false }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    performLightKeyHaptic(view)
                    onClick()
                }
            )
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDesc,
            tint = if (active) palette.accentBg else palette.keyText.copy(alpha = 0.85f),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun SuggestionColumnDivider(
    color: Color,
    tag: String
) {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight(0.54f)
            .background(color)
            .testTag(tag)
    )
}

@Composable
private fun SuggestionChipCell(
    word: String,
    isHighlighted: Boolean,
    palette: KeyboardPalette,
    fontFamily: FontFamily,
    fontStyle: FontStyle,
    isFloating: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .testTag("suggestion_chip")
            .focusProperties { canFocus = false }
            .clickable(onClick = onTap)
            .padding(horizontal = if (isFloating) 1.5.dp else 2.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        SuggestionChipLabel(
            text = word,
            color = if (isHighlighted) palette.accentBg else palette.keyText,
            fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Medium,
            fontFamily = fontFamily,
            fontStyle = fontStyle,
            isFloating = isFloating,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun SuggestionChipsRow(
    suggestions: List<String>,
    primaryAutoCorrect: String?,
    dividerColor: Color,
    palette: KeyboardPalette,
    fontFamily: FontFamily,
    fontStyle: FontStyle,
    isFloating: Boolean,
    onTap: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current

    if (suggestions.size <= SUGGESTION_COLUMNS_PER_PAGE) {
        // Tiga kotak saran penuh lebar bilah tanpa celah tambahan di sekitar pembatas.
        Row(
            modifier = modifier.fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            (0 until SUGGESTION_COLUMNS_PER_PAGE).forEach { index ->
                if (index > 0) {
                    SuggestionColumnDivider(
                        color = dividerColor,
                        tag = "suggestion_divider_${index}"
                    )
                }
                val word = suggestions.getOrNull(index)
                if (word == null) {
                    Spacer(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    return@forEach
                }
                SuggestionChipCell(
                    word = word,
                    isHighlighted = primaryAutoCorrect != null && word == primaryAutoCorrect,
                    palette = palette,
                    fontFamily = fontFamily,
                    fontStyle = fontStyle,
                    isFloating = isFloating,
                    onTap = {
                        performLightKeyHaptic(view)
                        onTap(word)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }
    } else {
        // Lebih dari 3 saran dapat digeser per kelompok 3 kolom agar semua saran tampil.
        ThreeColumnSuggestionPager(
            itemCount = suggestions.size,
            contentKey = suggestions,
            dividerColor = dividerColor,
            hintColor = palette.keyHintText,
            modifier = modifier,
            dividerTagPrefix = "suggestion_divider_"
        ) { index ->
            val word = suggestions[index]
            SuggestionChipCell(
                word = word,
                isHighlighted = primaryAutoCorrect != null && word == primaryAutoCorrect,
                palette = palette,
                fontFamily = fontFamily,
                fontStyle = fontStyle,
                isFloating = isFloating,
                onTap = {
                    performLightKeyHaptic(view)
                    onTap(word)
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Label teks kolom saran adaptif hingga 3 baris (~40 karakter detail):
 * - Menyesuaikan batas karakter per baris mengikuti lebar kolom aktual (sempit/melayang vs lebar/lanskap).
 * - Teks singkat tampil 1 baris dengan huruf lebih tegas; teks sedang dibagi 2 baris seimbang;
 *   teks panjang hingga ~42 karakter tampil utuh dalam 3 baris; teks lebih panjang lagi menampilkan
 *   bagian awal di baris 1–2 serta "…" + ekor di baris 3 agar entri serupa tetap mudah dibedakan.
 * - Mengukur lebar dan tinggi aktual setiap baris dengan TextMeasurer agar huruf lebar/emoji/skala font
 *   sistem tetap pas tanpa terpotong.
 */
@Composable
private fun SuggestionChipLabel(
    text: String,
    color: Color,
    fontWeight: FontWeight,
    fontFamily: FontFamily,
    fontStyle: FontStyle,
    isFloating: Boolean,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val singleLineMax = suggestionSingleLineMaxChars(maxWidth.value, isFloating)
        val multiLineMaxPerLine = suggestionMaxCharsPerLine(maxWidth.value, isFloating)
        val rawLines = remember(text, singleLineMax, multiLineMaxPerLine) {
            suggestionChipLines(
                text = text,
                maxCharsPerLine = multiLineMaxPerLine,
                singleLineMaxChars = singleLineMax
            )
        }
        val maxLineCodePoints = remember(rawLines) {
            rawLines.maxOfOrNull { it.codePointCount(0, it.length) } ?: 0
        }
        val baseFontSp = remember(rawLines, isFloating) { suggestionChipBaseFontSp(rawLines, isFloating) }
        val minFontSp = when {
            rawLines.size >= SUGGESTION_LABEL_MAX_LINES -> if (isFloating) 6.6f else 7.2f
            else -> if (isFloating) 7.5f else 8.2f
        }
        val lineHeightDelta = when {
            rawLines.size >= SUGGESTION_LABEL_MAX_LINES -> 0.8f
            rawLines.size == 2 -> 1.2f
            else -> 1.0f
        }
        val compactTracking = when {
            rawLines.size >= SUGGESTION_LABEL_MAX_LINES && maxLineCodePoints > 10 -> (-0.25f).sp
            rawLines.size > 1 && maxLineCodePoints > 10 -> (-0.2f).sp
            else -> TextUnit.Unspecified
        }
        val availableWidthPx = constraints.maxWidth
        val availableHeightPx = constraints.maxHeight
        val line1Weight = if (rawLines.size > 1) FontWeight.SemiBold else fontWeight
        val secondaryWeight = if (rawLines.size > 1) FontWeight.Normal else fontWeight

        fun lineSpFor(sp: Float, lineIndex: Int, totalLines: Int): Float {
            if (lineIndex == 0 || totalLines <= 1) return sp
            val scale = if (totalLines >= SUGGESTION_LABEL_MAX_LINES) 0.96f else 0.94f
            return (sp * scale).coerceAtLeast(minFontSp)
        }

        fun lineWeight(lineIndex: Int): FontWeight = if (lineIndex == 0) line1Weight else secondaryWeight

        val baseStyle = remember(fontFamily, fontStyle, compactTracking) {
            suggestionChipTextStyle().copy(
                fontFamily = fontFamily,
                fontStyle = fontStyle,
                letterSpacing = compactTracking
            )
        }

        val (fittedFontSp, displayLines) = remember(
            rawLines,
            baseFontSp,
            minFontSp,
            lineHeightDelta,
            availableWidthPx,
            availableHeightPx,
            baseStyle,
            line1Weight,
            secondaryWeight,
            density.density,
            density.fontScale
        ) {
            if (availableWidthPx <= 0) {
                baseFontSp to rawLines
            } else {
                fun lineFitsWidth(line: String, sp: Float, weight: FontWeight): Boolean {
                    if (line.isEmpty()) return true
                    return textMeasurer.measure(
                        text = line,
                        style = baseStyle.copy(fontSize = sp.sp, fontWeight = weight),
                        maxLines = 1,
                        softWrap = false
                    ).size.width <= availableWidthPx
                }

                fun totalHeightFits(sp: Float): Boolean {
                    if (availableHeightPx <= 0 || rawLines.size <= 1) return true
                    val estimatedPx = with(density) { ((sp + lineHeightDelta) * rawLines.size).sp.toPx() }
                    return estimatedPx <= availableHeightPx
                }

                var spSize = baseFontSp
                var steps = 0
                while (steps < 14 && spSize > minFontSp) {
                    val allWidthsFit = rawLines.indices.all { idx ->
                        lineFitsWidth(rawLines[idx], lineSpFor(spSize, idx, rawLines.size), lineWeight(idx))
                    }
                    if (allWidthsFit && totalHeightFits(spSize)) break
                    spSize = (spSize - 0.4f).coerceAtLeast(minFontSp)
                    steps++
                }

                // Jika baris terakhir masih melebihi lebar kolom di ukuran huruf minimum,
                // pangkas dari kiri ("…" + ekor) agar minimal 3 karakter terakhir tetap tampil utuh.
                val adjustedLines = if (rawLines.size > 1) {
                    val lastIdx = rawLines.lastIndex
                    val lastSp = lineSpFor(spSize, lastIdx, rawLines.size)
                    val safeLastLine = trimLeftPreservingTail(
                        line = rawLines[lastIdx],
                        minTailChars = SUGGESTION_MIN_VISIBLE_TAIL_CHARS
                    ) { candidate ->
                        lineFitsWidth(candidate, lastSp, lineWeight(lastIdx))
                    }
                    rawLines.dropLast(1) + safeLastLine
                } else {
                    rawLines
                }
                spSize to adjustedLines
            }
        }

        val lineHeightSp = (fittedFontSp + lineHeightDelta).sp
        if (displayLines.size > 1) {
            val annotated = remember(
                displayLines,
                fittedFontSp,
                minFontSp,
                line1Weight,
                secondaryWeight,
                compactTracking
            ) {
                buildAnnotatedString {
                    displayLines.forEachIndexed { idx, line ->
                        if (idx > 0) append("\n")
                        withStyle(
                            SpanStyle(
                                fontSize = lineSpFor(fittedFontSp, idx, displayLines.size).sp,
                                fontWeight = lineWeight(idx),
                                letterSpacing = compactTracking
                            )
                        ) {
                            append(line)
                        }
                    }
                }
            }
            Text(
                text = annotated,
                color = color,
                fontFamily = fontFamily,
                fontStyle = fontStyle,
                lineHeight = lineHeightSp,
                style = suggestionChipTextStyle(),
                textAlign = TextAlign.Center,
                maxLines = SUGGESTION_LABEL_MAX_LINES,
                softWrap = true,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Text(
                text = displayLines[0],
                color = color,
                fontSize = fittedFontSp.sp,
                fontWeight = fontWeight,
                fontFamily = fontFamily,
                fontStyle = fontStyle,
                lineHeight = lineHeightSp,
                style = suggestionChipTextStyle(),
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal const val SUGGESTION_SINGLE_LINE_MIN_CHARS = 8
internal const val SUGGESTION_SINGLE_LINE_DEFAULT_CHARS = 10
internal const val SUGGESTION_SINGLE_LINE_MAX_CHARS = 16
internal const val SUGGESTION_LABEL_MIN_CHARS_PER_LINE = 11
internal const val SUGGESTION_LABEL_DEFAULT_CHARS_PER_LINE = 14
internal const val SUGGESTION_LABEL_MAX_CHARS_PER_LINE = 18
internal const val SUGGESTION_LABEL_MAX_LINES = 3
internal const val SUGGESTION_MIN_VISIBLE_TAIL_CHARS = 3

/**
 * Batas karakter untuk tampilan 1 baris (teks singkat, huruf besar & tegas seperti Gboard).
 */
internal fun suggestionSingleLineMaxChars(columnWidthDp: Float, isFloating: Boolean): Int {
    val estimatedCharDp = if (isFloating) 6.4f else 7.2f
    return (columnWidthDp / estimatedCharDp).toInt()
        .coerceIn(SUGGESTION_SINGLE_LINE_MIN_CHARS, SUGGESTION_SINGLE_LINE_MAX_CHARS)
}

/**
 * Jumlah karakter maksimal per baris untuk tampilan detail hingga 3 baris:
 * kolom potret standar memuat hingga 14 karakter/baris (~40–42 karakter penuh di 3 baris),
 * kolom melayang sempit tetap ringkas (11–12), dan lanskap memanfaatkan ruang lebih lebar.
 */
internal fun suggestionMaxCharsPerLine(columnWidthDp: Float, isFloating: Boolean): Int {
    val estimatedCharDp = if (isFloating) 4.9f else 5.1f
    return (columnWidthDp / estimatedCharDp).toInt()
        .coerceIn(SUGGESTION_LABEL_MIN_CHARS_PER_LINE, SUGGESTION_LABEL_MAX_CHARS_PER_LINE)
}

/**
 * Ukuran huruf awal (sp) adaptif: teks singkat tampil lebih besar dan tegas,
 * teks detail 2 baris sedang, dan teks detail 3 baris lebih ringkas agar mampu menampilkan
 * kurang lebih 40 karakter secara utuh dalam tinggi bilah saran.
 */
internal fun suggestionChipBaseFontSp(lines: List<String>, isFloating: Boolean): Float {
    val maxLineLen = lines.maxOfOrNull { it.codePointCount(0, it.length) } ?: 0
    return when {
        lines.size <= 1 -> when {
            maxLineLen <= 6 -> if (isFloating) 12.0f else 14.0f
            maxLineLen <= 8 -> if (isFloating) 11.2f else 13.0f
            else -> if (isFloating) 10.5f else 12.0f
        }
        lines.size == 2 -> when {
            maxLineLen <= 8 -> if (isFloating) 10.4f else 11.8f
            maxLineLen <= 11 -> if (isFloating) 9.6f else 11.0f
            else -> if (isFloating) 8.8f else 10.2f
        }
        else -> when {
            maxLineLen <= 10 -> if (isFloating) 8.6f else 9.8f
            maxLineLen <= 13 -> if (isFloating) 8.2f else 9.3f
            else -> if (isFloating) 7.8f else 8.8f
        }
    }
}

/**
 * Jika baris ekor masih melebihi lebar kolom di ukuran huruf minimum, pangkas dari kiri
 * (setelah "…") agar minimal [minTailChars] karakter terakhir (baku 3) selalu tampak untuk
 * membedakan entri panjang yang awalannya mirip.
 */
internal fun trimLeftPreservingTail(
    line: String,
    minTailChars: Int = SUGGESTION_MIN_VISIBLE_TAIL_CHARS,
    fits: (String) -> Boolean
): String {
    if (line.isEmpty() || fits(line)) return line
    val rawTail = if (line.startsWith("…")) line.dropCodePoints(1) else line
    val total = rawTail.codePointCount(0, rawTail.length)
    val floorCount = minTailChars.coerceAtMost(total).coerceAtLeast(1)
    var keep = total - 1
    while (keep >= floorCount) {
        val candidate = "…" + rawTail.takeLastCodePoints(keep)
        if (fits(candidate)) return candidate
        keep--
    }
    return "…" + rawTail.takeLastCodePoints(floorCount)
}

/** Membagi teks sepanjang <= 2 x [lineLimit] menjadi 2 baris seimbang pada spasi/pemisah alami. */
private fun splitIntoTwoLines(text: String, lineLimit: Int): List<String> {
    val length = text.codePointCount(0, text.length)
    if (length <= 1) return listOf(text)

    // Prioritas 1: pisah di spasi terdekat dari tengah jika kedua sisi muat <= lineLimit.
    val mid = length / 2.0
    var bestSpaceIdx = -1
    var bestSpaceDist = Double.MAX_VALUE
    var cpIndex = 0
    var utf16 = 0
    while (utf16 < text.length) {
        val cp = text.codePointAt(utf16)
        if (Character.isWhitespace(cp)) {
            val leftLen = cpIndex
            val rightLen = length - cpIndex - 1
            if (leftLen in 1..lineLimit && rightLen in 1..lineLimit) {
                val dist = abs(leftLen - mid)
                if (dist < bestSpaceDist) {
                    bestSpaceDist = dist
                    bestSpaceIdx = cpIndex
                }
            }
        }
        utf16 += Character.charCount(cp)
        cpIndex++
    }
    if (bestSpaceIdx > 0) {
        val line1 = text.takeCodePoints(bestSpaceIdx).trimEnd()
        val line2 = text.dropCodePoints(bestSpaceIdx + 1).trimStart()
        if (line1.isNotEmpty() && line2.isNotEmpty()) {
            return listOf(line1, line2)
        }
    }

    val minSplit = (length - lineLimit).coerceAtLeast(1)
    val maxSplit = lineLimit.coerceAtMost(length - 1)
    // Prioritas 2: pemisah alami token (@, /, . di awal baris 2; -, _, : di akhir baris 1).
    var bestSepSplit = -1
    var bestSepScore = Double.MAX_VALUE
    cpIndex = 0
    utf16 = 0
    while (utf16 < text.length) {
        val cp = text.codePointAt(utf16)
        val candidateSplit = when (cp) {
            '@'.code, '/'.code, '.'.code -> cpIndex
            '-'.code, '_'.code, ':'.code -> cpIndex + 1
            else -> -1
        }
        if (candidateSplit in minSplit..maxSplit && candidateSplit in 1 until length) {
            val priorityPenalty = when (cp) {
                '@'.code, '/'.code -> 0.0
                '.'.code -> 0.75
                else -> 1.25
            }
            val score = abs(candidateSplit - mid) + priorityPenalty
            if (score < bestSepScore) {
                bestSepScore = score
                bestSepSplit = candidateSplit
            }
        }
        utf16 += Character.charCount(cp)
        cpIndex++
    }
    val splitAt = if (bestSepSplit in minSplit..maxSplit) bestSepSplit else (length + 1) / 2
    val line1 = text.takeCodePoints(splitAt).trimEnd()
    val line2 = text.dropCodePoints(splitAt).trimStart()
    if (line1.isNotEmpty() && line2.isNotEmpty()) {
        return listOf(line1, line2)
    }
    return listOf(text.takeCodePoints(splitAt), text.dropCodePoints(splitAt))
}

/** Membagi teks sepanjang (2 x [lineLimit] + 1)..(3 x [lineLimit]) menjadi 3 baris seimbang. */
private fun splitIntoThreeLines(text: String, lineLimit: Int): List<String> {
    val length = text.codePointCount(0, text.length)
    val twoLineLimit = lineLimit * 2

    // Prioritas 1: dua spasi yang membagi teks menjadi 3 baris utuh masing-masing <= lineLimit.
    val spaceIndices = ArrayList<Int>()
    var cpIndex = 0
    var utf16 = 0
    while (utf16 < text.length) {
        val cp = text.codePointAt(utf16)
        if (Character.isWhitespace(cp)) spaceIndices.add(cpIndex)
        utf16 += Character.charCount(cp)
        cpIndex++
    }
    if (spaceIndices.size >= 2) {
        val target = (length - 2) / 3.0
        var bestTriple: List<String>? = null
        var bestScore = Double.MAX_VALUE
        for (i in 0 until spaceIndices.size - 1) {
            val s1 = spaceIndices[i]
            if (s1 !in 1..lineLimit) continue
            for (j in i + 1 until spaceIndices.size) {
                val s2 = spaceIndices[j]
                val len2 = s2 - s1 - 1
                val len3 = length - s2 - 1
                if (len2 !in 1..lineLimit || len3 !in 1..lineLimit) continue
                val l1 = text.takeCodePoints(s1).trimEnd()
                val l2 = text.dropCodePoints(s1 + 1).takeCodePoints(len2).trim()
                val l3 = text.dropCodePoints(s2 + 1).trimStart()
                if (l1.isEmpty() || l2.isEmpty() || l3.isEmpty()) continue
                val c1 = l1.codePointCount(0, l1.length)
                val c2 = l2.codePointCount(0, l2.length)
                val c3 = l3.codePointCount(0, l3.length)
                if (c1 > lineLimit || c2 > lineLimit || c3 > lineLimit) continue
                val score = abs(c1 - target) + abs(c2 - target) + abs(c3 - target)
                if (score < bestScore) {
                    bestScore = score
                    bestTriple = listOf(l1, l2, l3)
                }
            }
        }
        if (bestTriple != null) return bestTriple
    }

    // Prioritas 2: pilih pemisah pertama terbaik (spasi, lalu @ / ., lalu - _ :) untuk baris 1,
    // lalu bagi sisanya menjadi 2 baris memakai splitIntoTwoLines.
    val minFirst = (length - twoLineLimit).coerceAtLeast(1)
    val maxFirst = lineLimit.coerceAtMost(length - 2)
    val targetFirst = length / 3.0
    var bestSplitIdx = -1
    var bestConsumeSep = false
    var bestFirstScore = Double.MAX_VALUE
    cpIndex = 0
    utf16 = 0
    while (utf16 < text.length) {
        val cp = text.codePointAt(utf16)
        if (Character.isWhitespace(cp)) {
            val leftLen = cpIndex
            val restLen = length - cpIndex - 1
            if (leftLen in 1..lineLimit && restLen in 2..twoLineLimit) {
                val score = abs(leftLen - targetFirst)
                if (score < bestFirstScore) {
                    bestFirstScore = score
                    bestSplitIdx = cpIndex
                    bestConsumeSep = true
                }
            }
        } else {
            val candidateSplit = when (cp) {
                '@'.code, '/'.code, '.'.code -> cpIndex
                '-'.code, '_'.code, ':'.code -> cpIndex + 1
                else -> -1
            }
            if (candidateSplit in minFirst..maxFirst && candidateSplit in 1 until length - 1) {
                val penalty = when (cp) {
                    '@'.code, '/'.code -> 0.25
                    '.'.code -> 0.75
                    else -> 1.25
                }
                val score = abs(candidateSplit - targetFirst) + penalty
                if (score < bestFirstScore) {
                    bestFirstScore = score
                    bestSplitIdx = candidateSplit
                    bestConsumeSep = false
                }
            }
        }
        utf16 += Character.charCount(cp)
        cpIndex++
    }
    if (bestSplitIdx > 0) {
        val line1 = text.takeCodePoints(bestSplitIdx).trimEnd()
        val rest = text.dropCodePoints(if (bestConsumeSep) bestSplitIdx + 1 else bestSplitIdx).trimStart()
        val restLen = rest.codePointCount(0, rest.length)
        if (line1.isNotEmpty() && restLen > 0) {
            if (restLen <= lineLimit) return listOf(line1, rest)
            if (restLen <= twoLineLimit) return listOf(line1) + splitIntoTwoLines(rest, lineLimit)
        }
    }

    // Prioritas 3: pembagian 3 baris seimbang (mis. deret karakter tanpa pemisah).
    val firstLen = (length + 2) / 3
    val line1 = text.takeCodePoints(firstLen).trimEnd().ifEmpty { text.takeCodePoints(firstLen) }
    val rest = text.dropCodePoints(firstLen).trimStart().ifEmpty { text.dropCodePoints(firstLen) }
    val restLen = rest.codePointCount(0, rest.length)
    if (restLen <= lineLimit) return listOf(line1, rest)
    return listOf(line1) + splitIntoTwoLines(rest, lineLimit)
}

/**
 * Baris teks kolom saran detail hingga 3 baris (~40–42 karakter penuh pada kolom standar):
 * - Karakter sedikit (<= [singleLineMaxChars], baku 10): tampil 1 baris utuh berhuruf tegas.
 * - Karakter sedang (11..2 x [maxCharsPerLine], baku 11..28 karakter): tampil 2 baris penuh
 *   seimbang; mengutamakan spasi lalu pemisah alami (@, /, ., -, _, :).
 * - Karakter panjang (29..3 x [maxCharsPerLine], baku 29..42 karakter): tampil 3 baris penuh
 *   tanpa pemotongan sehingga entri hingga ~40 karakter tampil detail utuh.
 * - Karakter sangat panjang (> 3 x [maxCharsPerLine], baku > 42 karakter): baris 1 & 2 memuat
 *   bagian awal sepanjang 2 x [maxCharsPerLine], baris 3 = "…" + ekor sepanjang ([maxCharsPerLine] - 1)
 *   agar ~40 karakter detail tetap tampil sekaligus membedakan akhiran entri serupa.
 * Panjang dihitung per code point agar emoji dan pasangan surrogate tidak terbelah.
 * Hanya tampilan: pintasan tap dan teks sisipan tetap teks penuh.
 */
internal fun suggestionChipLines(
    text: String,
    maxCharsPerLine: Int = SUGGESTION_LABEL_DEFAULT_CHARS_PER_LINE,
    singleLineMaxChars: Int = minOf(SUGGESTION_SINGLE_LINE_DEFAULT_CHARS, maxCharsPerLine)
): List<String> {
    val lineLimit = maxCharsPerLine.coerceAtLeast(4)
    val oneLineLimit = singleLineMaxChars.coerceIn(4, lineLimit)
    val length = text.codePointCount(0, text.length)
    if (length <= oneLineLimit) return listOf(text)

    val twoLineLimit = lineLimit * 2
    if (length <= twoLineLimit) {
        return splitIntoTwoLines(text, lineLimit)
    }

    val threeLineLimit = lineLimit * SUGGESTION_LABEL_MAX_LINES
    if (length <= threeLineLimit) {
        return splitIntoThreeLines(text, lineLimit)
    }

    // Karakter sangat panjang (> 42 baku): kepala detail di baris 1 & 2 + "…" dan ekor di baris 3
    // sehingga kurang lebih 40 karakter detail tetap terlihat dan akhiran entri selalu terbedakan.
    val rawHead1 = text.takeCodePoints(lineLimit)
    val line1 = rawHead1.trimEnd().ifEmpty { rawHead1 }
    val afterHead1 = text.dropCodePoints(lineLimit).trimStart().ifEmpty { text.dropCodePoints(lineLimit) }
    val rawHead2 = afterHead1.takeCodePoints(lineLimit)
    val line2 = rawHead2.trimEnd().ifEmpty { rawHead2 }
    val tailCount = (lineLimit - 1).coerceAtLeast(SUGGESTION_MIN_VISIBLE_TAIL_CHARS)
    val last = text.takeLastCodePoints(tailCount).trimStart().ifEmpty { text.takeLastCodePoints(tailCount) }
    return listOf(line1, line2, "…" + last)
}

/** [n] code point terakhir. Aman untuk pasangan surrogate. */
internal fun String.takeLastCodePoints(n: Int): String {
    if (n <= 0) return ""
    val count = codePointCount(0, length)
    if (n >= count) return this
    return substring(offsetByCodePoints(length, -n))
}

/** [n] code point pertama. Aman untuk pasangan surrogate. */
internal fun String.takeCodePoints(n: Int): String {
    if (n <= 0) return ""
    val count = codePointCount(0, length)
    if (n >= count) return this
    return substring(0, offsetByCodePoints(0, n))
}

/** Sisa string setelah [n] code point pertama. Aman untuk pasangan surrogate. */
internal fun String.dropCodePoints(n: Int): String {
    if (n <= 0) return this
    val count = codePointCount(0, length)
    if (n >= count) return ""
    return substring(offsetByCodePoints(0, n))
}

/** Teks kolom saran dirapatkan: spasi font atas dan bawah dibuang agar huruf dekat tepi chip. */
internal fun suggestionChipTextStyle(): TextStyle = TextStyle(
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.Both
    )
)

private const val SUGGESTION_COLUMNS_PER_PAGE = KeyboardController.A2F_PAGE_SIZE

/** Satu halaman memenuhi lebar bilah: satu geseran berpindah satu kelompok tiga kolom. */
@Composable
internal fun ThreeColumnSuggestionPager(
    itemCount: Int,
    contentKey: List<String>,
    dividerColor: Color,
    modifier: Modifier = Modifier,
    dividerTagPrefix: String = "paged_suggestion_divider_",
    hintColor: Color = dividerColor,
    onVisiblePagesChanged: ((activePage: Int, preloadPage: Int?) -> Unit)? = null,
    item: @Composable (Int) -> Unit
) {
    val columns = SUGGESTION_COLUMNS_PER_PAGE
    val pagerState = rememberPagerState(pageCount = { (itemCount + columns - 1) / columns })
    val currentOnVisiblePagesChanged by rememberUpdatedState(onVisiblePagesChanged)
    val currentItemCount by rememberUpdatedState(itemCount)
    LaunchedEffect(pagerState, contentKey, onVisiblePagesChanged != null) {
        if (pagerState.currentPage != 0 || pagerState.currentPageOffsetFraction != 0f) {
            pagerState.scrollToPage(0)
        }
        if (currentOnVisiblePagesChanged != null) {
            snapshotFlow {
                val total = currentItemCount
                if (total <= 0) return@snapshotFlow null
                val maxPage = ((total - 1) / columns).coerceAtLeast(0)
                val settled = pagerState.settledPage.coerceIn(0, maxPage)
                val cur = pagerState.currentPage.coerceIn(0, maxPage)
                val offset = pagerState.currentPageOffsetFraction
                // Hanya preload halaman sebelah saat mulai menggeser nyata dari halaman yang sudah menetap.
                // Mencegah transisi lintas 50% (cur != settled) atau jitter tipis memicu dekripsi 2 halaman ke depan.
                val preload = when {
                    pagerState.isScrollInProgress && cur == settled && offset > 0.08f -> (cur + 1).coerceIn(0, maxPage)
                    pagerState.isScrollInProgress && cur == settled && offset < -0.08f -> (cur - 1).coerceIn(0, maxPage)
                    else -> null
                }
                Pair(cur, preload?.takeIf { it != cur })
            }
                .distinctUntilChanged()
                .collect { pages ->
                    pages ?: return@collect
                    currentOnVisiblePagesChanged?.invoke(pages.first, pages.second)
                }
        }
    }
    val snap = PagerDefaults.flingBehavior(state = pagerState, snapPositionalThreshold = 0.25f)
    val distanceOnlySnap = remember(snap) {
        object : TargetedFlingBehavior {
            override suspend fun ScrollScope.performFling(
                initialVelocity: Float,
                onRemainingDistanceUpdated: (Float) -> Unit
            ): Float = with(snap) {
                // Posisi jari saja menentukan halaman tujuan, bukan kecepatan pelepasannya.
                performFling(0f, onRemainingDistanceUpdated)
            }
        }
    }
    val pageCount = (itemCount + columns - 1) / columns
    Box(modifier = modifier.fillMaxHeight()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize().focusProperties { canFocus = false }.testTag("paged_suggestions"),
            flingBehavior = distanceOnlySnap
        ) { page ->
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                repeat(columns) { column ->
                    if (column > 0) {
                        SuggestionColumnDivider(color = dividerColor, tag = "${dividerTagPrefix}$column")
                    }
                    val index = page * columns + column
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        if (index < itemCount) item(index)
                    }
                }
            }
        }
        if (pageCount > 1) {
            SuggestionPagerEdgeHint(
                hasPrevPage = pagerState.currentPage > 0,
                hasNextPage = pagerState.currentPage < pageCount - 1,
                tint = hintColor,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

/**
 * Petunjuk geser yang jelas terlihat namun tetap halus di tepi bilah saran saat
 * jumlah item lebih dari 3 (> 1 halaman), tanpa mengganggu sentuhan maupun tinggi bilah.
 */
@Composable
private fun SuggestionPagerEdgeHint(
    hasPrevPage: Boolean,
    hasNextPage: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "suggestion_pager_hint") // teks-teknis
    val nudgeDp by transition.animateFloat(
        initialValue = 0f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "nudge_dp" // teks-teknis
    )
    val hintAlpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hint_alpha" // teks-teknis
    )
    Box(modifier = modifier.focusProperties { canFocus = false }) {
        if (hasPrevPage) {
            PagerEdgeChevron(
                pointsRight = false,
                color = tint.copy(alpha = hintAlpha),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 2.dp)
                    .offset(x = (-nudgeDp).dp)
                    .testTag("suggestion_pager_hint_prev")
            )
        }
        if (hasNextPage) {
            PagerEdgeChevron(
                pointsRight = true,
                color = tint.copy(alpha = hintAlpha),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 2.dp)
                    .offset(x = nudgeDp.dp)
                    .testTag("suggestion_pager_hint_next")
            )
        }
    }
}

@Composable
private fun PagerEdgeChevron(
    pointsRight: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .size(width = 10.dp, height = 14.dp)
            .focusProperties { canFocus = false }
    ) {
        val strokeWidth = 1.8.dp.toPx()
        val padX = size.width * 0.22f
        val padY = size.height * 0.18f
        val midY = size.height * 0.5f
        val path = Path().apply {
            if (pointsRight) {
                moveTo(padX, padY)
                lineTo(size.width - padX, midY)
                lineTo(padX, size.height - padY)
            } else {
                moveTo(size.width - padX, padY)
                lineTo(padX, midY)
                lineTo(size.width - padX, size.height - padY)
            }
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun FolderWordsRow(
    words: List<String>,
    dividerColor: Color,
    palette: KeyboardPalette,
    fontFamily: FontFamily,
    fontStyle: FontStyle,
    isFloating: Boolean,
    onTap: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current

    ThreeColumnSuggestionPager(words.size, words, dividerColor, modifier, hintColor = palette.keyHintText) { index ->
        val word = words[index]
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("folder_word_chip")
                .focusProperties { canFocus = false }
                .clickable {
                    performLightKeyHaptic(view)
                    onTap(word)
                }
                .padding(horizontal = if (isFloating) 1.5.dp else 2.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center
        ) {
            SuggestionChipLabel(
                text = word,
                color = palette.keyText,
                fontWeight = FontWeight.Medium,
                fontFamily = fontFamily,
                fontStyle = fontStyle,
                isFloating = isFloating,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** Satu kolom per akun A2F, kode dan email masing-masing bisa disentuh. */
@Composable
private fun A2fChipsRow(
    chips: List<A2fChip>,
    dividerColor: Color,
    palette: KeyboardPalette,
    isFloating: Boolean,
    onVisiblePagesChanged: (Int, Int?) -> Unit,
    onTap: (A2fChip) -> Unit,
    modifier: Modifier = Modifier
) {
    // Perubahan kode tiap 30 detik tidak mereset halaman yang sedang dibuka.
    // Seluruh kolom bisa disentuh; yang ditempel selalu kode, bukan email.
    val view = LocalView.current
    ThreeColumnSuggestionPager(
        itemCount = chips.size,
        contentKey = chips.map { it.entryId },
        dividerColor = dividerColor,
        modifier = modifier,
        hintColor = palette.keyHintText,
        onVisiblePagesChanged = onVisiblePagesChanged
    ) { index ->
        val chip = chips[index]
        val isLoadedCode = chip.code.isNotEmpty() && chip.code != KeyboardController.A2F_UNAVAILABLE_CODE
        val displayCode = chip.code.ifEmpty { "••••••" }
        val codeColor = if (isLoadedCode) palette.accentBg else palette.keyText.copy(alpha = 0.45f)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("a2f_chip")
                .focusProperties { canFocus = false }
                .clickable {
                    performLightKeyHaptic(view)
                    onTap(chip)
                }
                .padding(horizontal = if (isFloating) 2.dp else 4.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = displayCode,
                color = codeColor,
                fontSize = if (isFloating) 11.5.sp else 12.5.sp,
                lineHeight = if (isFloating) 12.5.sp else 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = GeistMonoFamily,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            val a2fEmailLabel = chip.email.ifEmpty { chip.shortEmail }
            if (a2fEmailLabel.isNotEmpty()) {
                Text(
                    text = a2fEmailLabel,
                    fontFamily = GeistFamily,
                    color = palette.keyText,
                    fontSize = if (isFloating) 7.5.sp else 8.2.sp,
                    lineHeight = if (isFloating) 8.3.sp else 9.0.sp,
                    style = suggestionChipTextStyle(),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private val QWERTY_ROW_1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
private val QWERTY_ROW_2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
private val QWERTY_ROW_3 = listOf("z", "x", "c", "v", "b", "n", "m")

// 3 halaman simbol (tiap halaman 10 + 10 + 7 = 27 tombol; total 81 entri unik).
// Baris 3 diapit tombol tetap kiri (=\<) dan tombol tetap kanan (⌫) sejajar QWERTY.
internal data class SymbolLongPressAction(
    val text: String,
    val cursorBack: Int = 0
)

// Aksi tekan-lama: daftar bernomor (1. – 9., 0.) dan pasangan simbol otomatis dengan kursor di tengah.
internal val SYMBOL_LONG_PRESS_ACTIONS: Map<String, SymbolLongPressAction> = mapOf(
    "1" to SymbolLongPressAction("1. "),
    "2" to SymbolLongPressAction("2. "),
    "3" to SymbolLongPressAction("3. "),
    "4" to SymbolLongPressAction("4. "),
    "5" to SymbolLongPressAction("5. "),
    "6" to SymbolLongPressAction("6. "),
    "7" to SymbolLongPressAction("7. "),
    "8" to SymbolLongPressAction("8. "),
    "9" to SymbolLongPressAction("9. "),
    "0" to SymbolLongPressAction("0. "),
    "(" to SymbolLongPressAction("()", cursorBack = 1),
    "[" to SymbolLongPressAction("[]", cursorBack = 1),
    "{" to SymbolLongPressAction("{}", cursorBack = 1),
    "<" to SymbolLongPressAction("<>", cursorBack = 1),
    "\"" to SymbolLongPressAction("\"\"", cursorBack = 1),
    "'" to SymbolLongPressAction("''", cursorBack = 1),
    "`" to SymbolLongPressAction("``", cursorBack = 1),
    "$" to SymbolLongPressAction("\${}", cursorBack = 1),
    "/" to SymbolLongPressAction("/**/", cursorBack = 2),
)

// Token tombol alat CLI di Hal 3 agar terpisah jelas dari karakter teks dan memiliki label ringkas.
internal val SYMBOL_TOOL_TOKENS: Map<String, String> = mapOf(
    "Esc" to "Esc",
    "Tab" to "Tab",
    "CMD_DOWN" to "↓",
    "CMD_UP" to "↑",
    "Home" to "Home",
    "End" to "End",
    "Del" to "Del",
)

// Hal 1: angka & tanda baca; Hal 2: Dev/Cmd; Hal 3: mata uang, matematika dasar & utilitas.
// Semua halaman 10 + 10 + 7 = 27 tombol (total 81 unik). Baris 3 diapit tombol tetap kiri (=\<) dan kanan (⌫).
internal val SYMBOLS_PAGES: List<List<List<String>>> = listOf(
    // Halaman 1: Angka & Tanda Baca Harian (koma, emoji & pasangan cepat tersedia lewat tahan '.')
    listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"),
        listOf("*", "\"", "'", ":", ";", "!", "?")
    ),
    // Halaman 2: Dev / Cmd & Operator Universal (tahan ` [ { < -> pasangan kursor tengah)
    listOf(
        listOf("Esc", "Tab", "CMD_DOWN", "CMD_UP", "Home", "End", "Del", "~", "`", "^"),
        listOf("%", "=", "|", "\\", "[", "]", "{", "}", "<", ">"),
        listOf("&&", "||", "==", "!=", "=>", "->", "//")
    ),
    // Halaman 3: Mata Uang, Tipografi, Matematika Dasar, Pecahan, Pangkat & Ceklist
    listOf(
        listOf("Rp", "€", "£", "¥", "°", "•", "…", "—", "–", "→"),
        listOf("×", "÷", "√", "π", "±", "≠", "≤", "≥", "∞", "✓"),
        listOf("✕", "½", "¼", "¾", "¹", "²", "³")
    )
)

@Composable
private fun KeyboardGridContainer(
    bodyHeightDp: Dp,
    controller: KeyboardController,
    settings: KeyboardSettings,
    personalEntries: List<PersonalDictionaryEntry>,
    palette: KeyboardPalette,
    scrimColor: Color,
    keyFontFamily: FontFamily,
    keyFontStyle: FontStyle,
    isFloating: Boolean,
    onPeriodPopupVisibilityChanged: (Boolean) -> Unit,
    onCopySelectionToClipboard: (String) -> Unit,
    onRequestCtrlPaste: () -> Unit,
    onShowInputMethodPicker: () -> Unit,
) {
    val keyHeight = settings.heightEnum.keyHeightDp.dp
    val bottomRowHeight = KeyboardLayoutMetrics.bottomRowHeightDp(settings.heightEnum.keyHeightDp).dp
    val gridPadH = if (isFloating) 3.dp else 4.dp
    val vPadHalf = KeyboardLayoutMetrics.GRID_VERTICAL_PADDING_DP.dp / 2
    val rowGapDp = KeyboardLayoutMetrics.GRID_ROW_GAP_DP.dp
    val density = LocalDensity.current
    val pointerTracker = rememberKeyPointersTracker()
    val defaultTopAreaBottomPx = with(density) { (bodyHeightDp - bottomRowHeight - vPadHalf - rowGapDp).toPx() }
    var topAreaBottomInGridPx by remember(defaultTopAreaBottomPx) {
        mutableFloatStateOf(defaultTopAreaBottomPx)
    }
    val inSymbols = controller.currentPage == KeyboardPage.SYMBOLS_1
    val ctrlArmed = controller.ctrlState != CtrlState.OFF
    val currentInSymbols by rememberUpdatedState(inSymbols)

    val periodPopupGrid = DEFAULT_PERIOD_POPUP_GRID
    var periodPopupVisible by remember { mutableStateOf(false) }
    var periodPopupSelectedCell by remember {
        mutableStateOf<Pair<Int, Int>?>(
            PERIOD_POPUP_COMMA_ROW to PERIOD_POPUP_COMMA_COL
        )
    }
    var periodPopupBoundsRoot by remember { mutableStateOf<ComposeRect?>(null) }

    SideEffect {
        pointerTracker.ignoreDownAboveY = if (inSymbols) topAreaBottomInGridPx else 0f
        pointerTracker.redirectShiftToA = ctrlArmed
    }

    DisposableEffect(Unit) {
        onDispose { onPeriodPopupVisibilityChanged(false) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Baris navigasi bawah (?123, Ctrl, Spasi, ., Enter) tetap terpasang saat beralih QWERTY <-> simbol
        // mengikuti pola kanvas tetap HeliBoard, sehingga tidak ada pembongkaran node atau perubahan tinggi IME.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .keyPointersSurface(pointerTracker)
                .padding(horizontal = gridPadH, vertical = vPadHalf),
            verticalArrangement = Arrangement.spacedBy(rowGapDp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onGloballyPositioned { coords ->
                        val gCoords = pointerTracker.gridCoords
                        if (gCoords != null && gCoords.isAttached && coords.isAttached) {
                            val topLeft = runCatching { gCoords.localPositionOf(coords, Offset.Zero) }.getOrNull()
                            if (topLeft != null) {
                                val bottom = topLeft.y + coords.size.height.toFloat()
                                topAreaBottomInGridPx = bottom
                                if (currentInSymbols) {
                                    pointerTracker.ignoreDownAboveY = bottom
                                }
                            }
                        }
                    }
            ) {
                when (controller.currentPage) {
                    KeyboardPage.QWERTY -> {
                        QwertyLetterRows(
                            keyHeight = keyHeight,
                            controller = controller,
                            settings = settings,
                            personalEntries = personalEntries,
                            palette = palette,
                            keyFontFamily = keyFontFamily,
                            keyFontStyle = keyFontStyle,
                            isFloating = isFloating,
                            pointerTracker = pointerTracker,
                            onCopySelectionToClipboard = onCopySelectionToClipboard,
                            onRequestCtrlPaste = onRequestCtrlPaste,
                        )
                    }
                    KeyboardPage.SYMBOLS_1 -> {
                        SymbolsPagerPanel(
                            keyHeight = keyHeight,
                            controller = controller,
                            settings = settings,
                            personalEntries = personalEntries,
                            palette = palette,
                            keyFontFamily = keyFontFamily,
                            keyFontStyle = keyFontStyle,
                            isFloating = isFloating,
                            onCopySelectionToClipboard = onCopySelectionToClipboard,
                            onRequestCtrlPaste = onRequestCtrlPaste,
                        )
                    }
                }
            }

            // Row 4: ?123 | Ctrl | Spacebar (80%, trimmed left) | . | Enter (tinggi baris bawah ala Gboard)
            BottomNavigationRow(
                keyHeight = bottomRowHeight,
                controller = controller,
                settings = settings,
                personalEntries = personalEntries,
                palette = palette,
                keyFontFamily = keyFontFamily,
                keyFontStyle = keyFontStyle,
                isFloating = isFloating,
                pointerTracker = pointerTracker,
                onShowInputMethodPicker = onShowInputMethodPicker,
                periodPopupGrid = periodPopupGrid,
                periodPopupBoundsRootProvider = { periodPopupBoundsRoot },
                onPeriodPopupOpen = {
                    periodPopupSelectedCell = PERIOD_POPUP_COMMA_ROW to PERIOD_POPUP_COMMA_COL
                    periodPopupVisible = true
                    onPeriodPopupVisibilityChanged(true)
                },
                onPeriodPopupHoverChanged = { cell ->
                    periodPopupSelectedCell = cell
                },
                onPeriodPopupDismiss = {
                    periodPopupVisible = false
                    periodPopupBoundsRoot = null
                    onPeriodPopupVisibilityChanged(false)
                },
                onPeriodPopupCommit = { sym ->
                    if (sym == "()" || sym == "\"\"" || sym == "<>") {
                        controller.onSymbolAutoInsert(sym, cursorBack = 1)
                    } else {
                        controller.onCharacterTap(
                            rawChar = sym,
                            settings = settings,
                            personalEntries = personalEntries,
                            onCopyResult = onCopySelectionToClipboard,
                            onPasteRequest = onRequestCtrlPaste
                        )
                    }
                },
            )
        }

        if (periodPopupVisible) {
            // Lapisan redup di belakang kartu popup seperti Gboard (tanpa menyentuh fokus/pointer).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor)
            )
            // Geometri popup ringkas 2x6 menempel di sisi kanan atas tombol titik (mencakup baris 2 & 3).
            val popupStartDp = if (isFloating) (maxWidth * 0.22f) else (maxWidth * 0.36f)
            val popupEndDp = if (isFloating) 6.dp else 16.dp
            val popupBottomInset = bottomRowHeight + rowGapDp + vPadHalf
            val maxPopupHeight = (bodyHeightDp - popupBottomInset - 2.dp).coerceAtLeast(keyHeight * 1.6f)
            val popupHeight = (keyHeight * 2 + rowGapDp).coerceAtMost(maxPopupHeight)

            PeriodLongPressPopupOverlay(
                grid = periodPopupGrid,
                selectedCell = periodPopupSelectedCell,
                palette = palette,
                keyFontFamily = keyFontFamily,
                keyFontStyle = keyFontStyle,
                isFloating = isFloating,
                onGridBoundsChanged = { bounds -> periodPopupBoundsRoot = bounds },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = popupStartDp, end = popupEndDp, bottom = popupBottomInset)
                    .fillMaxWidth()
                    .height(popupHeight)
            )
        }
    }
}

@Composable
private fun QwertyLetterRows(
    keyHeight: Dp,
    controller: KeyboardController,
    settings: KeyboardSettings,
    personalEntries: List<PersonalDictionaryEntry>,
    palette: KeyboardPalette,
    keyFontFamily: FontFamily,
    keyFontStyle: FontStyle,
    isFloating: Boolean,
    pointerTracker: KeyPointersTracker,
    onCopySelectionToClipboard: (String) -> Unit,
    onRequestCtrlPaste: () -> Unit,
) {
    val rowGap = if (isFloating) 2.5.dp else 4.dp
    val row2PadH = if (isFloating) 9.dp else 14.dp
    val keyFontSize = if (isFloating) {
        KeyboardVisualDefaults.LETTER_FONT_SIZE_FLOATING_SP.sp
    } else {
        KeyboardVisualDefaults.LETTER_FONT_SIZE_SP.sp
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(KeyboardLayoutMetrics.GRID_ROW_GAP_DP.dp)
    ) {
        // Row 1: q..p
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(rowGap)
        ) {
            QWERTY_ROW_1.forEach { ch ->
                val display = if (controller.shiftState != ShiftState.OFF) ch.uppercase() else ch
                CharKey(
                    label = display,
                    height = keyHeight,
                    palette = palette,
                    fontFamily = keyFontFamily,
                    fontStyle = keyFontStyle,
                    fontSize = keyFontSize,
                    pointerTracker = pointerTracker,
                    slotId = "qwerty_$ch",
                    onTap = {
                        controller.onCharacterTap(
                            rawChar = ch,
                            settings = settings,
                            personalEntries = personalEntries,
                            onCopyResult = onCopySelectionToClipboard,
                            onPasteRequest = onRequestCtrlPaste
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }

        // Row 2: a..l
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = row2PadH),
            horizontalArrangement = Arrangement.spacedBy(rowGap)
        ) {
            QWERTY_ROW_2.forEach { ch ->
                val display = if (controller.shiftState != ShiftState.OFF) ch.uppercase() else ch
                CharKey(
                    label = display,
                    height = keyHeight,
                    palette = palette,
                    fontFamily = keyFontFamily,
                    fontStyle = keyFontStyle,
                    fontSize = keyFontSize,
                    pointerTracker = pointerTracker,
                    slotId = "qwerty_$ch",
                    onTap = {
                        controller.onCharacterTap(
                            rawChar = ch,
                            settings = settings,
                            personalEntries = personalEntries,
                            onCopyResult = onCopySelectionToClipboard,
                            onPasteRequest = onRequestCtrlPaste
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }

        // Row 3: Shift (1.45f) + z..m (1.0f each) + Backspace (1.45f, total=9.90f)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(rowGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SpecialActionKey(
                height = keyHeight,
                palette = palette,
                highlighted = controller.shiftState != ShiftState.OFF,
                contentDescription = stringResource(R.string.key_shift),
                pointerTracker = pointerTracker,
                slotId = "qwerty_shift",
                onTap = {
                    controller.onShiftTap()
                },
                modifier = Modifier
                    .weight(1.45f)
                    .fillMaxHeight()
                    .testTag("key_shift")
            ) {
                Icon(
                    painter = painterResource(
                        when (controller.shiftState) {
                            ShiftState.CAPS_LOCK -> R.drawable.ic_ph_arrow_fat_up_fill
                            ShiftState.SHIFTED -> R.drawable.ic_ph_arrow_fat_up
                            ShiftState.OFF -> R.drawable.ic_ph_caret_up
                        }
                    ),
                    contentDescription = stringResource(R.string.key_shift),
                    tint = if (controller.shiftState != ShiftState.OFF) palette.accentBg else palette.keyText,
                    modifier = Modifier.size(if (isFloating) 20.dp else 24.dp)
                )
            }

            QWERTY_ROW_3.forEach { ch ->
                val display = if (controller.shiftState != ShiftState.OFF) ch.uppercase() else ch
                CharKey(
                    label = display,
                    height = keyHeight,
                    palette = palette,
                    fontFamily = keyFontFamily,
                    fontStyle = keyFontStyle,
                    fontSize = keyFontSize,
                    pointerTracker = pointerTracker,
                    slotId = "qwerty_$ch",
                    onTap = {
                        controller.onCharacterTap(
                            rawChar = ch,
                            settings = settings,
                            personalEntries = personalEntries,
                            onCopyResult = onCopySelectionToClipboard,
                            onPasteRequest = onRequestCtrlPaste
                        )
                    },
                    modifier = Modifier
                        .weight(1.0f)
                        .fillMaxHeight()
                )
            }

            BackspaceKey(
                height = keyHeight,
                palette = palette,
                isFloating = isFloating,
                pointerTracker = pointerTracker,
                slotId = "qwerty_backspace",
                onDelete = {
                    controller.onBackspaceTap(settings, personalEntries)
                },
                modifier = Modifier
                    .weight(1.45f)
                    .fillMaxHeight()
            )
        }
    }
}

@Composable
private fun SymbolsPagerPanel(
    keyHeight: Dp,
    controller: KeyboardController,
    settings: KeyboardSettings,
    personalEntries: List<PersonalDictionaryEntry>,
    palette: KeyboardPalette,
    keyFontFamily: FontFamily,
    keyFontStyle: FontStyle,
    isFloating: Boolean,
    onCopySelectionToClipboard: (String) -> Unit,
    onRequestCtrlPaste: () -> Unit,
) {
    val rowGapDp = KeyboardLayoutMetrics.GRID_ROW_GAP_DP.dp
    val colGap = if (isFloating) 2.5.dp else 4.dp
    val baseFontSize = if (isFloating) {
        KeyboardVisualDefaults.SYMBOL_FONT_SIZE_FLOATING_SP.sp
    } else {
        KeyboardVisualDefaults.SYMBOL_FONT_SIZE_SP.sp
    }
    var pageIndex by remember { mutableStateOf(0) }
    val pageRows = SYMBOLS_PAGES[pageIndex.coerceIn(0, SYMBOLS_PAGES.lastIndex)]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("symbols_panel"),
        verticalArrangement = Arrangement.spacedBy(rowGapDp)
    ) {
        pageRows.forEachIndexed { rowIdx, rowSymbols ->
            val isRow3 = rowIdx == 2
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(colGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isRow3) {
                    // Bobot 1.45f sama persis dengan ShiftKey di QwertyLetterRows baris 3.
                    SymbolPageSwitchKey(
                        currentPage = pageIndex,
                        totalPages = SYMBOLS_PAGES.size,
                        palette = palette,
                        fontFamily = keyFontFamily,
                        isFloating = isFloating,
                        onCycle = {
                            pageIndex = (pageIndex + 1) % SYMBOLS_PAGES.size
                        },
                        modifier = Modifier
                            .weight(1.45f)
                            .fillMaxHeight()
                    )
                }
                rowSymbols.forEach { sym ->
                    val displayLabel = SYMBOL_TOOL_TOKENS[sym] ?: sym
                    val isToolKey = sym in SYMBOL_TOOL_TOKENS
                    val isMultiChar = displayLabel.length > 1
                    val symFontSize = when {
                        isToolKey && displayLabel.length >= 4 -> if (isFloating) 10.sp else 11.5.sp
                        isToolKey && displayLabel.length >= 2 -> if (isFloating) 11.sp else 13.sp
                        isMultiChar -> if (isFloating) 12.sp else 14.5.sp
                        else -> baseFontSize
                    }
                    val longPressAction = SYMBOL_LONG_PRESS_ACTIONS[sym]
                    val tagSuffix = when (sym) {
                        "CMD_DOWN" -> "cmd_down"
                        "CMD_UP" -> "cmd_up"
                        else -> sym
                    }
                    SymbolPagerKey(
                        label = displayLabel,
                        testTag = "key_$tagSuffix",
                        palette = palette,
                        fontFamily = keyFontFamily,
                        fontStyle = keyFontStyle,
                        fontSize = symFontSize,
                        isToolKey = isToolKey,
                        hasLongPressHint = longPressAction != null,
                        onTap = {
                            when (sym) {
                                "Esc" -> controller.onSpecialKeyTap(KeyEvent.KEYCODE_ESCAPE)
                                "Tab" -> controller.onSpecialKeyTap(KeyEvent.KEYCODE_TAB)
                                "CMD_DOWN" -> controller.onSpecialKeyTap(KeyEvent.KEYCODE_DPAD_DOWN)
                                "CMD_UP" -> controller.onSpecialKeyTap(KeyEvent.KEYCODE_DPAD_UP)
                                "Home" -> controller.onSpecialKeyTap(KeyEvent.KEYCODE_MOVE_HOME)
                                "End" -> controller.onSpecialKeyTap(KeyEvent.KEYCODE_MOVE_END)
                                "Del" -> controller.onForwardDeleteTap()
                                else -> controller.onCharacterTap(
                                    rawChar = sym,
                                    settings = settings,
                                    personalEntries = personalEntries,
                                    onCopyResult = onCopySelectionToClipboard,
                                    onPasteRequest = onRequestCtrlPaste
                                )
                            }
                        },
                        onLongPress = longPressAction?.let { action ->
                            {
                                controller.onSymbolAutoInsert(action.text, action.cursorBack)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                if (isRow3) {
                    // Bobot 1.45f sama persis dengan BackspaceKey di QwertyLetterRows baris 3.
                    BackspaceKey(
                        height = keyHeight,
                        palette = palette,
                        isFloating = isFloating,
                        pointerTracker = null,
                        onDelete = {
                            controller.onBackspaceTap(settings, personalEntries)
                        },
                        modifier = Modifier
                            .weight(1.45f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.chipHighlightBg)
                    )
                }
            }
        }
    }
}

@Composable
private fun SymbolPageSwitchKey(
    currentPage: Int,
    totalPages: Int,
    palette: KeyboardPalette,
    fontFamily: FontFamily,
    isFloating: Boolean,
    onCycle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pressedState = remember { mutableStateOf(false) }
    val currentPalette by rememberUpdatedState(palette)
    val currentOnCycle by rememberUpdatedState(onCycle)
    val currentView by rememberUpdatedState(LocalView.current)
    val density = LocalDensity.current
    val cancelMoveRadiusPx = with(density) { KeyboardVisualDefaults.KEY_CANCEL_MOVE_RADIUS_DP.dp.toPx() }
    val cornerRadiusPx = with(density) { 8.dp.toPx() }
    val shape = remember { RoundedCornerShape(8.dp) }
    val contentDesc = stringResource(R.string.key_symbol_page_switch, currentPage + 1, totalPages)

    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                drawRoundRect(
                    color = if (pressedState.value) currentPalette.keyPressedBg else currentPalette.chipHighlightBg,
                    cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                )
            }
            .pointerInput(cancelMoveRadiusPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressedState.value = true
                    performLightKeyHaptic(currentView)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                            if (!change.pressed) {
                                change.consume()
                                currentOnCycle()
                                return@awaitEachGesture
                            }
                            if ((change.position - down.position).getDistance() > cancelMoveRadiusPx) {
                                return@awaitEachGesture
                            }
                        }
                    } finally {
                        pressedState.value = false
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = contentDesc
                onClick {
                    performLightKeyHaptic(currentView)
                    currentOnCycle()
                    true
                }
            }
            .testTag("symbol_page_switch"),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "=\\<", // teks-teknis
                color = palette.keyText,
                fontSize = if (isFloating) 11.sp else 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = fontFamily,
                lineHeight = if (isFloating) 12.sp else 14.sp,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "${currentPage + 1}/$totalPages", // teks-teknis
                color = palette.keyHintText,
                fontSize = if (isFloating) 8.5.sp else 9.5.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = fontFamily,
                lineHeight = if (isFloating) 9.sp else 10.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun SymbolPagerKey(
    label: String,
    testTag: String,
    palette: KeyboardPalette,
    fontFamily: FontFamily,
    fontStyle: FontStyle,
    fontSize: TextUnit,
    isToolKey: Boolean = false,
    hasLongPressHint: Boolean = false,
    onTap: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val currentView by rememberUpdatedState(view)
    val currentPalette by rememberUpdatedState(palette)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val pressedState = remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val shape = remember { RoundedCornerShape(8.dp) }
    val cornerRadiusPx = with(density) { 8.dp.toPx() }

    // Memakai pointerInput + semantics tanpa Modifier.clickable (yang menyisipkan FocusableNode),
    // mengikuti perilaku tombol QWERTY agar ketukan simbol tidak menyentuh fokus editor host.
    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                val idleBg = if (isToolKey) currentPalette.chipHighlightBg else Color.Transparent
                drawRoundRect(
                    color = if (pressedState.value) currentPalette.keyPressedBg else idleBg,
                    cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressedState.value = true
                        try {
                            tryAwaitRelease()
                        } finally {
                            pressedState.value = false
                        }
                    },
                    onLongPress = if (onLongPress != null) {
                        {
                            performLightKeyHaptic(currentView)
                            currentOnLongPress?.invoke()
                        }
                    } else null,
                    onTap = {
                        performLightKeyHaptic(currentView)
                        currentOnTap()
                    }
                )
            }
            .semantics(mergeDescendants = true) {
                onClick {
                    performLightKeyHaptic(currentView)
                    currentOnTap()
                    true
                }
                if (onLongPress != null) {
                    onLongClick {
                        performLightKeyHaptic(currentView)
                        currentOnLongPress?.invoke()
                        true
                    }
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = palette.keyText,
            fontSize = fontSize,
            fontWeight = FontWeight.Medium,
            fontFamily = fontFamily,
            fontStyle = fontStyle,
            maxLines = 1,
            softWrap = false
        )
        if (hasLongPressHint) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 4.dp)
                    .size(3.5.dp)
                    .clip(CircleShape)
                    .background(palette.keyHintText.copy(alpha = 0.55f))
            )
        }
    }
}

@Composable
private fun BottomNavigationRow(
    keyHeight: Dp,
    controller: KeyboardController,
    settings: KeyboardSettings,
    personalEntries: List<PersonalDictionaryEntry>,
    palette: KeyboardPalette,
    keyFontFamily: FontFamily,
    keyFontStyle: FontStyle,
    isFloating: Boolean,
    pointerTracker: KeyPointersTracker,
    onShowInputMethodPicker: () -> Unit,
    periodPopupGrid: List<List<String>>,
    periodPopupBoundsRootProvider: () -> ComposeRect?,
    onPeriodPopupOpen: () -> Unit,
    onPeriodPopupHoverChanged: (Pair<Int, Int>?) -> Unit,
    onPeriodPopupDismiss: () -> Unit,
    onPeriodPopupCommit: (String) -> Unit,
) {
    val rowGap = if (isFloating) 2.5.dp else 4.dp
    val keyFontSize = if (isFloating) {
        KeyboardVisualDefaults.LETTER_FONT_SIZE_FLOATING_SP.sp
    } else {
        KeyboardVisualDefaults.LETTER_FONT_SIZE_SP.sp
    }
    val inSymbols = controller.currentPage == KeyboardPage.SYMBOLS_1
    val symbolsLabel = if (inSymbols) "ABC" else "?123"
    val symbolsButtonDesc = if (inSymbols) {
        stringResource(R.string.cd_back_to_letters)
    } else {
        stringResource(R.string.cd_symbols)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(rowGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Perlebar spasi dengan memangkas semua tombol lain sekitar 10%:
        // Symbols 1.738 -> 1.5642 (-0.1738), Ctrl 1.3185 -> 1.18665 (-0.13185),
        // Titik 1.3185 -> 1.18665 (-0.13185), Enter 1.6 -> 1.44 (-0.16); Total=9.85f, Space=4.4725f
        SpecialActionKey(
            height = keyHeight,
            palette = palette,
            highlighted = inSymbols,
            contentDescription = symbolsButtonDesc,
            pointerTracker = pointerTracker,
            slotId = "bottom_symbols",
            onTap = { controller.onSymbolsButtonTap() },
            modifier = Modifier
                .weight(1.5642f)
                .testTag("key_symbols")
        ) {
            Text(
                text = symbolsLabel,
                color = palette.keyText,
                fontSize = if (isFloating) 12.5.sp else 15.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = keyFontFamily,
                fontStyle = keyFontStyle,
                maxLines = 1
            )
        }

        CtrlKey(
            ctrlState = controller.ctrlState,
            height = keyHeight,
            palette = palette,
            isFloating = isFloating,
            pointerTracker = pointerTracker,
            slotId = "bottom_ctrl",
            onTap = {
                controller.onCtrlTap()
            },
            modifier = Modifier.weight(1.18665f)
        )

        // Enlarged Spacebar trackpad key
        SpacebarTrackpadKey(
            height = keyHeight,
            palette = palette,
            pointerTracker = pointerTracker,
            slotId = "bottom_space",
            onTap = {
                controller.onSpaceTap(settings, personalEntries)
            },
            onLongPress = {
                onShowInputMethodPicker()
            },
            onMoveCursorStep = { step ->
                controller.onSpacebarTrackpadStep(step)
            },
            modifier = Modifier.weight(4.4725f)
        )

        // Period key on bottom row, same width as Ctrl; long-press opens compact 2x6 popup
        PeriodPopupKey(
            height = keyHeight,
            palette = palette,
            fontFamily = keyFontFamily,
            fontStyle = keyFontStyle,
            fontSize = keyFontSize,
            pointerTracker = pointerTracker,
            slotId = "bottom_period",
            popupGrid = periodPopupGrid,
            popupBoundsRootProvider = periodPopupBoundsRootProvider,
            onTap = {
                controller.onCharacterTap(".", settings, personalEntries)
            },
            onPopupOpen = onPeriodPopupOpen,
            onPopupHoverChanged = onPeriodPopupHoverChanged,
            onPopupDismiss = onPeriodPopupDismiss,
            onPopupCommit = onPeriodPopupCommit,
            modifier = Modifier.weight(1.18665f)
        )

        SpecialActionKey(
            height = keyHeight,
            palette = palette,
            highlighted = true,
            useAccentFill = true,
            contentDescription = controller.enterActionType.label,
            pointerTracker = pointerTracker,
            slotId = "bottom_enter",
            onTap = {
                controller.onEnterTap(settings, personalEntries)
            },
            modifier = Modifier
                .weight(1.44f)
                .testTag("key_enter")
        ) {
            if (controller.enterActionType == EnterActionType.ENTER) {
                Icon(
                    painter = painterResource(R.drawable.ic_ph_arrow_elbow_down_left),
                    contentDescription = stringResource(R.string.cd_enter),
                    tint = palette.accentBg,
                    modifier = Modifier.size(if (isFloating) 20.dp else 24.dp)
                )
            } else {
                Text(
                    text = controller.enterActionType.label,
                    fontFamily = GeistFamily,
                    color = palette.accentBg,
                    fontSize = if (isFloating) 11.sp else 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CtrlKey(
    ctrlState: CtrlState,
    height: Dp,
    palette: KeyboardPalette,
    isFloating: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    pointerTracker: KeyPointersTracker? = null,
    slotId: String = "ctrl"
) {
    val shape = remember { RoundedCornerShape(8.dp) }
    val density = LocalDensity.current
    val cornerRadiusPx = with(density) { 8.dp.toPx() }
    val currentPalette by rememberUpdatedState(palette)
    val currentCtrlState by rememberUpdatedState(ctrlState)
    val currentOnTap by rememberUpdatedState(onTap)
    val slot = rememberRegisteredKeySlot(
        tracker = pointerTracker,
        slotId = slotId,
        onTap = onTap
    )
    val contentColor = when (ctrlState) {
        CtrlState.OFF -> palette.keyText
        CtrlState.ARMED -> palette.accentBg
    }
    val statusDesc = when (ctrlState) {
        CtrlState.OFF -> stringResource(R.string.ctrl_off)
        CtrlState.ARMED -> stringResource(R.string.ctrl_armed)
    }

    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .drawBehind {
                val isPressed = (pointerTracker?.pressedCounts?.get(slotId) ?: 0) > 0
                val fill = when {
                    isPressed && currentCtrlState == CtrlState.OFF -> currentPalette.keyPressedBg
                    currentCtrlState == CtrlState.ARMED -> currentPalette.chipHighlightBg
                    else -> Color.Transparent
                }
                drawRoundRect(
                    color = fill,
                    cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                )
            }
            .onGloballyPositioned { coords ->
                slot?.coords = coords
            }
            .then(
                if (pointerTracker == null) {
                    Modifier.clickable(onClick = onTap)
                } else {
                    Modifier
                }
            )
            .semantics(mergeDescendants = true) {
                contentDescription = statusDesc
                onClick {
                    currentOnTap()
                    true
                }
            }
            .testTag("key_ctrl"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.key_ctrl),
            fontFamily = GeistFamily,
            color = contentColor,
            fontSize = if (isFloating) 12.5.sp else 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * Menentukan sel (baris, kolom) pada kotak popup tekan lama tombol titik dari posisi jari (koordinat root).
 * Mengembalikan null bila jari digeser keluar melebihi [slideAllowancePx] (membatalkan pilihan, mengikuti
 * `PopupKeysKeyboardView` pada HeliBoard).
 */
internal const val PERIOD_POPUP_ROWS = 2
internal const val PERIOD_POPUP_COLS = 6
internal const val PERIOD_POPUP_COMMA_ROW = 1
internal const val PERIOD_POPUP_COMMA_COL = 4

internal val DEFAULT_PERIOD_POPUP_GRID: List<List<String>> = listOf(
    listOf("😀", "😂", "😊", "😭", "👍", "👎"),
    listOf("()", "\"\"", "<>", "!", ",", "?")
)

private fun isEmojiSymbol(symbol: String): Boolean {
    var i = 0
    while (i < symbol.length) {
        val cp = symbol.codePointAt(i)
        val type = Character.getType(cp)
        if (type == Character.OTHER_SYMBOL.toInt() || cp in 0x1F000..0x1FAFF || cp == 0xFE0F) {
            return true
        }
        i += Character.charCount(cp)
    }
    return false
}

internal fun resolvePeriodPopupCell(
    pointerRoot: Offset,
    popupBoundsRoot: ComposeRect?,
    rows: Int = PERIOD_POPUP_ROWS,
    cols: Int = PERIOD_POPUP_COLS,
    slideAllowancePx: Float = 0f,
    bottomSlideAllowancePx: Float = slideAllowancePx,
): Pair<Int, Int>? {
    val rect = popupBoundsRoot
        ?: return PERIOD_POPUP_COMMA_ROW to PERIOD_POPUP_COMMA_COL
    if (rect.width <= 0f || rect.height <= 0f) {
        return PERIOD_POPUP_COMMA_ROW to PERIOD_POPUP_COMMA_COL
    }
    if (
        pointerRoot.x < rect.left - slideAllowancePx ||
        pointerRoot.x > rect.right + slideAllowancePx ||
        pointerRoot.y < rect.top - slideAllowancePx ||
        pointerRoot.y > rect.bottom + bottomSlideAllowancePx
    ) {
        return null
    }
    val relX = ((pointerRoot.x - rect.left) / rect.width).coerceIn(0f, 0.9999f)
    val relY = ((pointerRoot.y - rect.top) / rect.height).coerceIn(0f, 0.9999f)
    val col = (relX * cols).toInt().coerceIn(0, cols - 1)
    val row = (relY * rows).toInt().coerceIn(0, rows - 1)
    return row to col
}

@Composable
private fun PeriodLongPressPopupOverlay(
    grid: List<List<String>>,
    selectedCell: Pair<Int, Int>?,
    palette: KeyboardPalette,
    keyFontFamily: FontFamily,
    keyFontStyle: FontStyle,
    isFloating: Boolean,
    onGridBoundsChanged: (ComposeRect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val popupShape = remember { RoundedCornerShape(24.dp) }
    val symFontSize = if (isFloating) 15.sp else 20.sp

    // Overlay dirender langsung di dalam keyboard_body_container (tanpa PopupWindow/FocusableNode)
    // agar tinggi jendela IME tetap 0 px dan fokus editor web (Chrome/AI Studio) tidak tersentuh.
    Surface(
        modifier = modifier
            .focusProperties { canFocus = false }
            .testTag("period_longpress_popup"),
        shape = popupShape,
        color = palette.stripBg,
        border = BorderStroke(1.dp, palette.borderColor),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isFloating) 6.dp else 10.dp, vertical = if (isFloating) 4.dp else 6.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        onGridBoundsChanged(coords.boundsInRoot())
                    }
                }
        ) {
            grid.forEachIndexed { rowIdx, rowSymbols ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowSymbols.forEachIndexed { colIdx, sym ->
                        val isSelected = selectedCell?.first == rowIdx && selectedCell.second == colIdx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .semantics(mergeDescendants = true) {
                                    contentDescription = sym
                                }
                                .testTag("period_popup_cell_${rowIdx}_${colIdx}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(2.dp)
                                    .aspectRatio(1f)
                                    .clip(CircleShape)
                                    .then(
                                        if (isSelected) {
                                            Modifier.background(palette.accentBg)
                                        } else {
                                            Modifier
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                val isEmoji = isEmojiSymbol(sym)
                                val cellFontSize = if (!isEmoji && sym.length > 1) {
                                    if (isFloating) 12.5.sp else 15.5.sp
                                } else {
                                    symFontSize
                                }
                                Text(
                                    text = sym,
                                    color = if (isSelected) palette.accentContent else palette.keyText,
                                    fontSize = cellFontSize,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = if (isEmoji) FontFamily.Default else keyFontFamily,
                                    fontStyle = if (isEmoji) FontStyle.Normal else keyFontStyle,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodPopupKey(
    height: Dp,
    palette: KeyboardPalette,
    fontFamily: FontFamily = GeistFamily,
    fontStyle: FontStyle = FontStyle.Normal,
    fontSize: TextUnit = KeyboardVisualDefaults.LETTER_FONT_SIZE_SP.sp,
    pointerTracker: KeyPointersTracker? = null,
    slotId: String = "bottom_period",
    popupGrid: List<List<String>>,
    popupBoundsRootProvider: () -> ComposeRect?,
    onTap: () -> Unit,
    onPopupOpen: () -> Unit,
    onPopupHoverChanged: (Pair<Int, Int>?) -> Unit,
    onPopupDismiss: () -> Unit,
    onPopupCommit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val currentView by rememberUpdatedState(view)
    val currentPalette by rememberUpdatedState(palette)
    val currentPopupGrid by rememberUpdatedState(popupGrid)
    val currentPopupBoundsProvider by rememberUpdatedState(popupBoundsRootProvider)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnPopupOpen by rememberUpdatedState(onPopupOpen)
    val currentOnPopupHoverChanged by rememberUpdatedState(onPopupHoverChanged)
    val currentOnPopupDismiss by rememberUpdatedState(onPopupDismiss)
    val currentOnPopupCommit by rememberUpdatedState(onPopupCommit)
    val pressedState = remember { mutableStateOf(false) }
    var keyCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val slot = rememberRegisteredKeySlot(
        tracker = pointerTracker,
        slotId = slotId,
        onTap = onTap,
        isTapReorderFlushable = true,
    )

    val density = LocalDensity.current
    val shape = remember { RoundedCornerShape(8.dp) }
    val cornerRadiusPx = with(density) { 8.dp.toPx() }
    val slideStartSlopPx = with(density) { 6.dp.toPx() }
    val slideAllowancePx = with(density) { 64.dp.toPx() }
    val bottomSlideAllowancePx = maxOf(slideAllowancePx, with(density) { (height * 1.85f).toPx() })

    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .drawBehind {
                val isPressed = pressedState.value || ((pointerTracker?.pressedCounts?.get(slotId) ?: 0) > 0)
                drawRoundRect(
                    color = if (isPressed) currentPalette.keyPressedBg else Color.Transparent,
                    cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                )
            }
            .onGloballyPositioned { coords ->
                keyCoords = coords
                slot?.coords = coords
            }
            .pointerInput(slideAllowancePx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressedState.value = true
                    performLightKeyHaptic(currentView)
                    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                    var popupOpened = false
                    var selectedCell: Pair<Int, Int>? =
                        PERIOD_POPUP_COMMA_ROW to PERIOD_POPUP_COMMA_COL
                    var hasSlid = false

                    try {
                        val beforeLongPress = withTimeoutOrNull(longPressTimeout) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: return@withTimeoutOrNull "ENDED"
                                if (!change.pressed) {
                                    change.consume()
                                    currentOnTap()
                                    return@withTimeoutOrNull "ENDED"
                                }
                            }
                            "ENDED"
                        }
                        if (beforeLongPress == "ENDED") {
                            return@awaitEachGesture
                        }

                        // Tekan lama terpicu: buka popup ringkas 2x6 dengan koma (1, 4) terpilih awal.
                        popupOpened = true
                        selectedCell = PERIOD_POPUP_COMMA_ROW to PERIOD_POPUP_COMMA_COL
                        currentOnPopupOpen()
                        performLightKeyHaptic(currentView)

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (!hasSlid && (dx * dx + dy * dy) >= slideStartSlopPx * slideStartSlopPx) {
                                hasSlid = true
                            }
                            if (hasSlid) {
                                val coords = keyCoords
                                val bounds = currentPopupBoundsProvider()
                                if (coords != null && coords.isAttached && bounds != null) {
                                    val pointerRoot = coords.localToRoot(change.position)
                                    val nextCell = resolvePeriodPopupCell(
                                        pointerRoot = pointerRoot,
                                        popupBoundsRoot = bounds,
                                        slideAllowancePx = slideAllowancePx,
                                        bottomSlideAllowancePx = bottomSlideAllowancePx
                                    )
                                    if (nextCell != selectedCell) {
                                        selectedCell = nextCell
                                        currentOnPopupHoverChanged(nextCell)
                                        if (nextCell != null) {
                                            performTrackpadStepHaptic(currentView)
                                        }
                                    }
                                }
                            }
                            change.consume()
                            if (!change.pressed) {
                                val chosen = selectedCell
                                val grid = currentPopupGrid
                                val sym = chosen?.let { (r, c) -> grid.getOrNull(r)?.getOrNull(c) }
                                currentOnPopupDismiss()
                                popupOpened = false
                                if (!sym.isNullOrEmpty()) {
                                    currentOnPopupCommit(sym)
                                }
                                break
                            }
                        }
                    } finally {
                        pressedState.value = false
                        if (popupOpened) {
                            currentOnPopupDismiss()
                        }
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                onClick {
                    currentOnTap()
                    true
                }
            }
            .testTag("key_."),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = ".",
            color = palette.keyText,
            fontSize = fontSize,
            fontWeight = FontWeight.Medium,
            fontFamily = fontFamily,
            fontStyle = fontStyle,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun CharKey(
    label: String,
    height: Dp,
    palette: KeyboardPalette,
    fontFamily: FontFamily = GeistFamily,
    fontStyle: FontStyle = FontStyle.Normal,
    fontSize: TextUnit = KeyboardVisualDefaults.LETTER_FONT_SIZE_SP.sp,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    pointerTracker: KeyPointersTracker? = null,
    slotId: String = "char_$label"
) {
    val currentPalette by rememberUpdatedState(palette)
    val currentOnTap by rememberUpdatedState(onTap)
    val slot = rememberRegisteredKeySlot(
        tracker = pointerTracker,
        slotId = slotId,
        onTap = onTap,
        isTapReorderFlushable = true,
    )

    val density = LocalDensity.current
    val shape = remember { RoundedCornerShape(8.dp) }
    val cornerRadiusPx = with(density) { 8.dp.toPx() }

    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .drawBehind {
                // Draw-phase read prevents full-key recomposition on every press/release
                val isPressed = (pointerTracker?.pressedCounts?.get(slotId) ?: 0) > 0
                drawRoundRect(
                    color = if (isPressed) currentPalette.keyPressedBg else Color.Transparent,
                    cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                )
            }
            .onGloballyPositioned { coords ->
                slot?.coords = coords
            }
            .then(
                if (pointerTracker == null) {
                    Modifier.clickable(onClick = onTap)
                } else {
                    Modifier
                }
            )
            .semantics(mergeDescendants = true) {
                onClick {
                    currentOnTap()
                    true
                }
            }
            .testTag("key_$label"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = palette.keyText,
            fontSize = fontSize,
            fontWeight = FontWeight.Medium,
            fontFamily = fontFamily,
            fontStyle = fontStyle,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun SpecialActionKey(
    height: Dp,
    palette: KeyboardPalette,
    highlighted: Boolean,
    useAccentFill: Boolean = false,
    contentDescription: String,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    pointerTracker: KeyPointersTracker? = null,
    slotId: String = "action_$contentDescription",
    content: @Composable () -> Unit
) {
    val currentOnTap by rememberUpdatedState(onTap)
    val currentPalette by rememberUpdatedState(palette)
    val currentHighlighted by rememberUpdatedState(highlighted)
    val currentAccentFill by rememberUpdatedState(useAccentFill)
    val slot = rememberRegisteredKeySlot(
        tracker = pointerTracker,
        slotId = slotId,
        onTap = onTap
    )
    val density = LocalDensity.current
    val cornerRadiusPx = with(density) { 8.dp.toPx() }
    val shape = remember { RoundedCornerShape(8.dp) }

    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .drawBehind {
                val isPressed = (pointerTracker?.pressedCounts?.get(slotId) ?: 0) > 0
                // Tanpa kotak permanen: diam transparan, ditekan sesaat, aktif tonal tipis.
                // Enter (currentAccentFill) dibedakan tinta aksen pada kontennya, bukan isi kotak.
                val bg = when {
                    isPressed -> currentPalette.keyPressedBg
                    currentHighlighted && !currentAccentFill -> currentPalette.chipHighlightBg
                    else -> Color.Transparent
                }
                drawRoundRect(
                    color = bg,
                    cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                )
            }
            .onGloballyPositioned { coords ->
                slot?.coords = coords
            }
            .then(
                if (pointerTracker == null) {
                    Modifier.clickable(onClick = onTap)
                } else {
                    Modifier
                }
            )
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
                onClick {
                    currentOnTap()
                    true
                }
            },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun BackspaceKey(
    height: Dp,
    palette: KeyboardPalette,
    isFloating: Boolean = false,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    pointerTracker: KeyPointersTracker? = null,
    slotId: String = "backspace"
) {
    val pressedState = remember { mutableStateOf(false) }
    val currentPalette by rememberUpdatedState(palette)
    val currentOnDelete by rememberUpdatedState(onDelete)
    val currentView by rememberUpdatedState(LocalView.current)
    val slot = rememberRegisteredKeySlot(
        tracker = pointerTracker,
        slotId = slotId,
        onTap = onDelete,
        isBackspaceRepeat = true
    )

    val density = LocalDensity.current
    val cancelMoveRadiusPx = with(density) { KeyboardVisualDefaults.KEY_CANCEL_MOVE_RADIUS_DP.dp.toPx() }
    val cornerRadiusPx = with(density) { 8.dp.toPx() }
    val shape = remember { RoundedCornerShape(8.dp) }

    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .drawBehind {
                val isPressed = if (pointerTracker != null) {
                    (pointerTracker.pressedCounts[slotId] ?: 0) > 0
                } else {
                    pressedState.value
                }
                drawRoundRect(
                    color = if (isPressed) currentPalette.keyPressedBg else Color.Transparent,
                    cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                )
            }
            .onGloballyPositioned { coords ->
                slot?.coords = coords
            }
            .then(
                if (pointerTracker == null) {
                    Modifier.pointerInput(cancelMoveRadiusPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            pressedState.value = true
                            performLightKeyHaptic(currentView)
                            val initialDelayMs = 380L
                            val repeatIntervalMs = 60L

                            try {
                                val firstOutcome = withTimeoutOrNull(initialDelayMs) {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                                        if (!change.pressed) {
                                            change.consume()
                                            return@withTimeoutOrNull "TAP"
                                        }
                                        if ((change.position - down.position).getDistance() > cancelMoveRadiusPx) {
                                            return@withTimeoutOrNull "CANCEL"
                                        }
                                    }
                                    "CANCEL"
                                }

                                if (firstOutcome == "TAP") {
                                    currentOnDelete()
                                    return@awaitEachGesture
                                }
                                if (firstOutcome == "CANCEL") {
                                    return@awaitEachGesture
                                }

                                while (true) {
                                    performLightKeyHaptic(currentView)
                                    currentOnDelete()

                                    val repeatOutcome = withTimeoutOrNull(repeatIntervalMs) {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                                            if (!change.pressed) {
                                                change.consume()
                                                return@withTimeoutOrNull "STOP"
                                            }
                                            if ((change.position - down.position).getDistance() > cancelMoveRadiusPx) {
                                                return@withTimeoutOrNull "STOP"
                                            }
                                        }
                                        "STOP"
                                    }
                                    if (repeatOutcome == "STOP") break
                                }
                            } finally {
                                pressedState.value = false
                            }
                        }
                    }
                } else {
                    Modifier
                }
            )
            .semantics(mergeDescendants = true) {
                contentDescription = KeyboardApp.getString(R.string.cd_delete)
                onClick {
                    performLightKeyHaptic(currentView)
                    currentOnDelete()
                    true
                }
            }
            .testTag("key_backspace"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ph_backspace),
            contentDescription = stringResource(R.string.cd_delete),
            tint = palette.keyText,
            modifier = Modifier.size(if (isFloating) 20.dp else 24.dp)
        )
    }
}

@Composable
private fun SpacebarTrackpadKey(
    height: Dp,
    palette: KeyboardPalette,
    onTap: () -> Unit,
    onLongPress: () -> Unit = {},
    onMoveCursorStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
    pointerTracker: KeyPointersTracker? = null,
    slotId: String = "bottom_space"
) {
    val view = LocalView.current
    val currentView by rememberUpdatedState(view)
    val pressedState = remember { mutableStateOf(false) }
    val currentPalette by rememberUpdatedState(palette)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentOnMoveCursorStep by rememberUpdatedState(onMoveCursorStep)
    val slot = rememberRegisteredKeySlot(
        tracker = pointerTracker,
        slotId = slotId,
        onTap = onTap,
        isTapReorderFlushable = true
    )
    val density = LocalDensity.current
    val dragStartSlopPx = with(density) { 12.dp.toPx() }
    val stepPx = with(density) { 10.dp.toPx() }
    val cornerRadiusPx = with(density) { 8.dp.toPx() }
    val shape = remember { RoundedCornerShape(8.dp) }

    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .drawBehind {
                val isPressed = pressedState.value || ((pointerTracker?.pressedCounts?.get(slotId) ?: 0) > 0)
                val insetX = 2.dp.toPx()
                val insetY = 3.5.dp.toPx()
                val pillW = (size.width - insetX * 2f).coerceAtLeast(1f)
                val pillH = (size.height - insetY * 2f).coerceAtLeast(1f)
                val radius = (pillH / 2f).coerceAtMost(cornerRadiusPx + 4.dp.toPx())
                val topLeft = Offset(insetX, insetY)
                val pillSize = androidx.compose.ui.geometry.Size(pillW, pillH)
                val corner = CornerRadius(radius, radius)
                drawRoundRect(
                    color = if (isPressed) currentPalette.keyPressedBg else currentPalette.keyBg,
                    topLeft = topLeft,
                    size = pillSize,
                    cornerRadius = corner
                )
                if (!isPressed) {
                    drawRoundRect(
                        color = currentPalette.borderColor.copy(alpha = 0.7f),
                        topLeft = topLeft,
                        size = pillSize,
                        cornerRadius = corner,
                        style = Stroke(width = 0.75.dp.toPx())
                    )
                }
            }
            .onGloballyPositioned { coords ->
                slot?.coords = coords
            }
            .pointerInput(stepPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressedState.value = true
                    performLightKeyHaptic(currentView)
                    var draggingTrackpad = false
                    var dragAccum = 0f
                    var lastX = down.position.x
                    val longPressTimeout = viewConfiguration.longPressTimeoutMillis

                    try {
                        val beforeLongPress = withTimeoutOrNull(longPressTimeout) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull "ENDED"
                                if (!change.pressed) {
                                    change.consume()
                                    if (!draggingTrackpad) {
                                        currentOnTap()
                                    }
                                    return@withTimeoutOrNull "ENDED"
                                }
                                val curX = change.position.x
                                if (!draggingTrackpad && abs(curX - down.position.x) > dragStartSlopPx) {
                                    draggingTrackpad = true
                                    lastX = curX
                                    return@withTimeoutOrNull "DRAG"
                                }
                                lastX = curX
                            }
                            "ENDED"
                        }

                        if (beforeLongPress == "ENDED") {
                            return@awaitEachGesture
                        }

                        if (beforeLongPress == null && !draggingTrackpad) {
                            currentOnLongPress()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                            }
                            return@awaitEachGesture
                        }

                        // Horizontal trackpad sliding
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            val deltaX = change.position.x - lastX
                            lastX = change.position.x
                            dragAccum += deltaX
                            val next = takeTrackpadStep(dragAccum, stepPx)
                            dragAccum = next.remainder
                            if (next.steps != 0) {
                                performTrackpadStepHaptic(currentView)
                                currentOnMoveCursorStep(next.steps)
                            }
                            change.consume()
                        }
                    } finally {
                        pressedState.value = false
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = KeyboardApp.getString(R.string.cd_space)
                onClick {
                    currentOnTap()
                    true
                }
                onLongClick {
                    currentOnLongPress()
                    true
                }
            }
            .testTag("key_spacebar"),
        contentAlignment = Alignment.Center
    ) {}
}

@Composable
private fun ClipboardPanel(
    palette: KeyboardPalette,
    items: List<ClipboardItem>,
    enabled: Boolean,
    height: Dp,
    onPasteItem: (ClipboardItem) -> Unit,
    onMoveItemToSnip: (ClipboardItem) -> Unit
) {
    val view = LocalView.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .padding(8.dp)
    ) {
        if (!enabled) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.clip_history_disabled),
                    fontFamily = GeistFamily,
                    color = palette.keyHintText,
                    fontSize = 13.sp
                )
            }
        } else if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.clip_empty),
                    fontFamily = GeistFamily,
                    color = palette.keyHintText,
                    fontSize = 13.sp
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .focusProperties { canFocus = false }
                    .testTag("clipboard_grid")
            ) {
                items(items, key = { it.id }) { item ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.keyBg)
                            .focusProperties { canFocus = false }
                            .clickable {
                                performLightKeyHaptic(view)
                                onPasteItem(item)
                            }
                            .testTag("clipboard_item_${item.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, top = 8.dp, end = 34.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = item.preview,
                                fontFamily = GeistFamily,
                                color = palette.keyText,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.charCount > 200) {
                                Text(
                                    text = stringResource(R.string.clip_char_count, item.charCount),
                                    fontFamily = GeistFamily,
                                    color = palette.keyHintText,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(3.dp)
                                .size(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.chipHighlightBg)
                                .focusProperties { canFocus = false }
                                .clickable {
                                    performLightKeyHaptic(view)
                                    onMoveItemToSnip(item)
                                }
                                .testTag("clipboard_move_to_snip_${item.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ph_lightning_fill),
                                contentDescription = stringResource(R.string.cd_move_to_snip),
                                tint = palette.accentBg,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
