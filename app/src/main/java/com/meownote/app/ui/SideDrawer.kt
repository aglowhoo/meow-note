package com.meownote.app.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val EaseOutStrong = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/**
 * 左から出すサイドメニューの状態（Meow Task の SideDrawer から写した）。
 * Material の引き出しは、画面のどこから引いても開き、左端だけに絞れないので、自分で持つ。
 * offset は、メニューが画面に出ている幅（px）。0 で閉じている、width で開いている。
 *
 * 指で動かしている間は、指の動きをその場で offset に反映する（後回しにすると、指を離したあとに
 * 遅れて届いた動きが、始まった開く・閉じる動きを止めてしまい、メニューが途中で止まるため）
 */
@Stable
class SideDrawerState(private val scope: CoroutineScope, open: Boolean) {
    var offset by mutableFloatStateOf(0f)
        private set
    private var width = 1f

    /** 開いている（または開く途中の）とき true */
    var isOpen by mutableStateOf(open)
        private set
    private var animating by mutableStateOf(false)
    private var job: Job? = null

    internal val visible: Boolean get() = offset > 0f || animating
    internal val fraction: Float get() = (offset / width).coerceIn(0f, 1f)
    internal val hidden: Float get() = width - offset

    /** 画面の幅が決まったとき。回転で作り直したあとは、開いたままにする */
    internal fun resize(px: Float) {
        width = px
        if (isOpen && !animating && offset != px) offset = px
    }

    /** ☰ から開くとき：ふつうの開く動き */
    fun open() = animateTo(width, tween(260, easing = EaseOutStrong), 0f)

    fun close() {
        if (isOpen || offset > 0f) animateTo(0f, tween(220, easing = EaseOutStrong), 0f)
    }

    /** 指で動かしている間：指の動いた分だけ、その場で動かす（動いている途中の開く・閉じる動きは止める） */
    internal fun dragBy(dx: Float) {
        job?.cancel()
        animating = false
        offset = (offset + dx).coerceIn(0f, width)
    }

    /** 指を離したとき：右へはじいたら開く、左へはじいたら閉じる。ゆっくり離したら、半分より出ていれば開く */
    internal fun settle(velocity: Float, flingVelocity: Float) {
        val toOpen = when {
            velocity > flingVelocity -> true
            velocity < -flingVelocity -> false
            else -> fraction > 0.5f
        }
        // 指の速さを引き継いで、最後まで動かしきる
        animateTo(
            if (toOpen) width else 0f,
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            velocity,
        )
    }

    private fun animateTo(target: Float, spec: AnimationSpec<Float>, velocity: Float) {
        job?.cancel()
        isOpen = target > 0f
        animating = true
        job = scope.launch {
            try {
                animate(offset, target, velocity, spec) { value, _ -> offset = value }
            } finally {
                animating = false
            }
        }
    }
}

@Composable
fun rememberSideDrawerState(): SideDrawerState {
    val scope = rememberCoroutineScope()
    return rememberSaveable(
        saver = Saver<SideDrawerState, Boolean>(save = { it.isOpen }, restore = { SideDrawerState(scope, it) }),
    ) { SideDrawerState(scope, false) }
}

/**
 * 左から出すメニュー。content の上に、drawerContent を左から重ねる。
 * 開いている間は、メニューか暗くした部分を左へ引くと閉じ、暗くした部分をタップしても閉じる
 */
@Composable
fun SideDrawer(
    state: SideDrawerState,
    drawerWidth: Dp,
    drawerContent: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val fling = with(density) { 400.dp.toPx() }
    val scrim = DrawerDefaults.scrimColor
    BoxWithConstraints(Modifier.fillMaxSize()) {
        state.resize(with(density) { drawerWidth.coerceAtMost(maxWidth).toPx() })
        content()
        if (state.visible) {
            val drag = rememberDraggableState { dx -> state.dragBy(dx) }
            Box(
                Modifier
                    .fillMaxSize()
                    .draggable(drag, Orientation.Horizontal, onDragStopped = { v -> state.settle(v, fling) })
                    .graphicsLayer { alpha = state.fraction }
                    .background(scrim)
                    .pointerInput(state) { detectTapGestures { state.close() } },
            )
            Box(
                Modifier
                    .width(drawerWidth)
                    .fillMaxHeight()
                    .offset { IntOffset(-state.hidden.roundToInt(), 0) }
                    .draggable(drag, Orientation.Horizontal, onDragStopped = { v -> state.settle(v, fling) }),
            ) { drawerContent() }
        }
    }
}

/**
 * 左端から引いてメニューを開く帯の幅。
 * 画面のいちばん端は Android の「戻る」の操作に使われていて、アプリには届かない。
 * その幅（端末の「戻る操作の感度」で変わる）に 24dp を足して、内側の部分を上から下まで使えるようにする
 */
@Composable
fun rememberEdgeSwipeWidth(): Dp {
    val density = LocalDensity.current
    val back = with(density) { WindowInsets.systemGestures.getLeft(this, LayoutDirection.Ltr).toDp() }
    return maxOf(40.dp, back + 24.dp)
}

/**
 * 左端の帯から右へ引いたときに、メニューを指に合わせて引き出す（指の動いた分だけ出す。指の位置までは飛ばさない）。
 * 子より先に指の動きを見て、右へ引いたときだけ横取りする。タップと上下のスクロールはそのまま子に渡す
 */
fun Modifier.edgeSwipeDrawer(
    edge: Dp,
    state: SideDrawerState,
    /** true を返すあいだは開かない（入力中など）。指を置くたびに呼ぶ */
    blocked: () -> Boolean,
): Modifier = pointerInput(edge, state) {
    val edgePx = edge.toPx()
    val slop = viewConfiguration.touchSlop
    val fling = 400.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (down.position.x > edgePx || state.isOpen || blocked()) return@awaitEachGesture
        // はじく速さは、指を置いたところから測る（引き始めてから測ると、速くはじいたときに数が足りず、速さが 0 になる）
        val tracker = VelocityTracker()
        tracker.addPointerInputChange(down)
        var dx = 0f
        var dy = 0f
        while (true) {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if (!ch.pressed || blocked()) return@awaitEachGesture
            tracker.addPointerInputChange(ch)
            dx += ch.position.x - ch.previousPosition.x
            dy += ch.position.y - ch.previousPosition.y
            if (abs(dy) > slop && abs(dy) >= abs(dx)) return@awaitEachGesture // 上下のスクロール
            if (dx < -slop) return@awaitEachGesture // 左へ引いた
            if (dx > slop && dx > abs(dy)) break
        }
        // ここから指を離すまで、指に合わせて動かす
        state.dragBy(dx - slop)
        while (true) {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            val ch = ev.changes.firstOrNull { it.id == down.id }
            ev.changes.forEach { it.consume() }
            if (ch == null || !ch.pressed) break
            tracker.addPointerInputChange(ch)
            state.dragBy(ch.position.x - ch.previousPosition.x)
        }
        state.settle(tracker.calculateVelocity().x, fling)
    }
}
