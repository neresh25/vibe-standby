package com.diy.homeview.screens.home

import android.content.Context
import com.diy.homeview.ui.theme.HvMotion
import android.opengl.Matrix
import android.view.Choreographer
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Texture
import com.google.android.filament.View
import com.google.android.filament.android.UiHelper
import com.google.android.filament.utils.Manipulator
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class Bud { Left, Right }

/** How long a turn takes, in ms. Samsung's popup turns for roughly this long before it settles. */
private const val TurnMillis = 2800f

/** How long the case takes to glide aside (or back) when buds come out (or all go back in). */
private const val GlideMillis = 420f

/** A bud's trip from its slot to beside the case, and back in; how high it arcs; how long the lid takes to shut. */
private const val FlyOutMillis = 900f
private const val FlyInMillis = 500f
private const val FlyArc = 0.9f
private const val LidCloseMillis = 500f
/** Buds and case share one scale, so their sizes match real life (from the model). */
private const val ModelScale = 1.5f

// Layout in model units (after ModelScale). The case is about 3.9 wide, a bud about 1.25 wide and 2.35 tall.
private const val CaseHalfWidth = 1.95f
private const val BudsCentreX = -2.3f
private const val CaseAsideX = 2.3f
private const val BudSpacing = 0.93f
private const val BudHalfWidth = 0.63f
private const val ContentHalfHeight = 3.35f // room for the open lid above the case
private const val CameraDistance = 11f

// The case and its lid, in the model's own units (before ModelScale). Front (the light) is +z, the hinge at the back.
private const val CaseY = -1.3f
private const val CasePitch = 52f
private const val HingeY = 0.2f
private const val HingeZ = -1.25f
private const val LidOpenDegrees = 112f
// Where each bud lies in the case: either side of the middle, stem up.
private const val SlotX = 0.6f
private const val SlotY = 0.25f
private const val SlotZ = 0.05f

/**
 * Our 3D buds and case (assets/buds/buds.glb, made by tools/prepare_buds_glb.py), drawn with Filament into a
 * see-through TextureView, so the tile's clip, fades and the glass behind still work.
 *
 * Shows the case with the buds in it and the buds in [budsOut] beside it; buds fly smoothly between their slots and
 * the outside. [lidClosed] swings the lid shut (the case was closed) with the buds still in the case inside. Changing [caseTurnKey] plays the case turning in (from
 * top-down to front-on). The first bud(s) out play the buds' turntable (one full turn, stopping stems out); a second
 * bud coming out later turns in on its own. When buds come out or all go back in, the case glides aside or back
 * without spinning, and the view zooms to fit.
 *
 * Kind to the device: the model is read off the main thread and fades in once drawn; frames are only drawn while
 * something moves, then drawing stops completely.
 */
@Composable
fun BudsModel(
    budsOut: Set<Bud>,
    lidClosed: Boolean,
    caseTurnKey: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val holder = remember { arrayOfNulls<BudsScene>(1) }
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                alpha = 0f // shown once the model has been drawn
                holder[0] = BudsScene(this)
            }
        },
        modifier = modifier.onSizeChanged { holder[0]?.kick() },
    )
    LaunchedEffect(Unit) {
        val buffer = withContext(Dispatchers.IO) { readModel(context) }
        holder[0]?.setModel(buffer)
    }
    LaunchedEffect(caseTurnKey) { if (caseTurnKey > 0) holder[0]?.playCase() }
    // The scene decides what turns from what changed (first bud out: the buds turn; a second bud: just that one).
    LaunchedEffect(budsOut) { holder[0]?.setBudsOut(budsOut) }
    LaunchedEffect(lidClosed) { holder[0]?.setLidClosed(lidClosed) }
    // Only stop drawing here. Filament's own cleanup runs when the TextureView leaves the window (see BudsScene).
    DisposableEffect(context) { onDispose { holder[0]?.stop(); holder[0] = null } }
}

private fun readModel(context: Context): ByteBuffer {
    val bytes = context.assets.open("buds/buds.glb").use { it.readBytes() }
    return ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.flip() }
}

/**
 * Cleanup order matters (two crashes on 2026-11-17 came from getting it wrong): ModelViewer destroys its engine,
 * renderer, view, scene and model by itself when the TextureView is detached from the window. Our extras (the
 * reflections, the indirect light and the rim light) must go first, so our detach listener is added before
 * ModelViewer adds its own. Nothing else may touch the engine afterwards.
 */
private class BudsScene(private val textureView: TextureView) : Choreographer.FrameCallback {
    private val engine = FilamentLibs.ensure().let { Engine.create() }
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).apply { isOpaque = false }
    private val viewer: ModelViewer
    private val choreographer = Choreographer.getInstance()
    private val rim: Int = EntityManager.get().create()
    private val reflections: Texture

    private var budL = 0
    private var budR = 0
    private var case = 0
    private var lid = 0
    private var loaded = false
    private var shownFrames = 0

    private var budsOut: Set<Bud> = emptySet()

    // Turns: start time (0 = start on the next frame) and progress 0..1 (1 = settled).
    private var caseStart = 0L
    private var caseProgress = 1f
    private var budsStart = 0L
    private var budsProgress = 1f
    // A second bud coming out while one is already showing turns on its own (index = Bud.ordinal).
    private val soloStart = longArrayOf(0L, 0L)
    private val soloProgress = floatArrayOf(1f, 1f)

    // Glides, eased toward their targets each frame: where the case sits, how much room the buds take, and how far
    // apart the buds sit (0 = one bud, centred; 1 = a pair).
    private var caseX = 0f
    private var pairRoom = 0f
    private var lastFrame = 0L

    // Each bud's trip between its slot and its place beside the case: 0 = in the slot, 1 = out (linear; eased when
    // drawn). Index = Bud.ordinal.
    private val outLin = floatArrayOf(0f, 0f)

    // The lid: shut when a bud says the case is closed. Its angle eases toward the target.
    private var lidClosed = false
    private var lidAngle = 0f

    private var extraFrames = 0
    private var running = false
    private var released = false

    init {
        val manipulator = Manipulator.Builder()
            .targetPosition(0f, 0f, 0f)
            .orbitHomePosition(0f, 0.8f, CameraDistance)
            .upVector(0f, 1f, 0f)
            .viewport(1, 1)
            .build(Manipulator.Mode.ORBIT)
        textureView.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) = Unit
            override fun onViewDetachedFromWindow(v: android.view.View) {
                textureView.removeOnAttachStateChangeListener(this)
                releaseExtras()
            }
        })
        viewer = ModelViewer(textureView, engine, uiHelper, manipulator)
        viewer.view.apply {
            blendMode = View.BlendMode.TRANSLUCENT
            // Only what this small scene needs: no shadows, no ambient occlusion, no bloom, plain FXAA edges.
            setShadowingEnabled(false)
            ambientOcclusionOptions = ambientOcclusionOptions.apply { enabled = false }
            bloomOptions = bloomOptions.apply { enabled = false }
            antiAliasing = View.AntiAliasing.FXAA
            dithering = View.Dithering.NONE        }
        viewer.renderer.clearOptions = viewer.renderer.clearOptions.apply {
            clear = true
            clearColor = floatArrayOf(0f, 0f, 0f, 0f)
        }
        // Soft even light all round, plus a cool light from behind for the bright edges seen in product shots.
        reflections = studioCubemap(engine)
        viewer.scene.indirectLight = IndirectLight.Builder()
            .reflections(reflections)
            .irradiance(1, floatArrayOf(0.9f, 0.9f, 0.95f))
            .intensity(30_000f)
            .build(engine)
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.85f, 0.9f, 1f)
            .intensity(70_000f)
            .direction(0.3f, -0.4f, -1f) // toward the camera's far side: lights the edges
            .castShadows(false)
            .build(engine, rim)
        viewer.scene.addEntity(rim)
    }

    /** Builds the model from the bytes read off the main thread, then shows it with the case turning in. */
    fun setModel(buffer: ByteBuffer) {
        if (released || loaded) return
        viewer.loadModelGlb(buffer)
        viewer.asset?.let { a ->
            budL = a.getFirstEntityByName("budL")
            budR = a.getFirstEntityByName("budR")
            case = a.getFirstEntityByName("case")
            lid = a.getFirstEntityByName("caseLid")
        }
        loaded = true
        // Start in place for whatever is already true (buds already out: no glide), then turn in.
        caseX = if (budsOut.isEmpty()) 0f else CaseAsideX
        pairRoom = if (budsOut.size == 2) 1f else 0f
        for (b in Bud.entries) outLin[b.ordinal] = if (b in budsOut) 1f else 0f
        if (budsOut.isEmpty()) playCase() else playBuds()
    }

    fun playCase() {
        caseStart = 0L
        caseProgress = 0f
        kick()
    }

    private fun playBuds() {
        budsStart = 0L
        budsProgress = 0f
        kick()
    }

    private fun playSolo(bud: Bud) {
        soloStart[bud.ordinal] = 0L
        soloProgress[bud.ordinal] = 0f
        kick()
    }

    /** Lid shut (a bud reports the case closed) or open. Closing plays a short swing, no spin. */
    fun setLidClosed(closed: Boolean) {
        if (lidClosed == closed) return
        lidClosed = closed
        kick()
    }

    /**
     * The buds now out. A bud coming out rises from its slot and flies beside the case while turning: the first
     * bud(s) out turn together, a bud coming out while another is showing turns on its own (the one showing slides
     * aside without spinning). A bud going back in flies back into its slot, without spinning.
     */
    fun setBudsOut(out: Set<Bud>) {
        val before = budsOut
        budsOut = out
        val added = out - before
        if (loaded && added.isNotEmpty()) {
            if (before.isEmpty()) playBuds() else added.forEach(::playSolo)
        }
        kick()
    }

    /** Draws until everything has settled, plus a few frames, then stops. */
    fun kick() {
        if (released) return
        extraFrames = 6
        if (!running) {
            running = true
            lastFrame = 0L
            choreographer.postFrameCallback(this)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (released) { running = false; return }
        if (!loaded) { running = false; return }
        val dt = if (lastFrame == 0L) 0f else (frameTimeNanos - lastFrame) / 1_000_000f
        lastFrame = frameTimeNanos

        if (caseProgress < 1f) {
            if (caseStart == 0L) caseStart = frameTimeNanos
            caseProgress = ((frameTimeNanos - caseStart) / 1_000_000f / TurnMillis).coerceIn(0f, 1f)
        }
        if (budsProgress < 1f) {
            if (budsStart == 0L) budsStart = frameTimeNanos
            budsProgress = ((frameTimeNanos - budsStart) / 1_000_000f / TurnMillis).coerceIn(0f, 1f)
        }
        for (i in 0..1) if (soloProgress[i] < 1f) {
            if (soloStart[i] == 0L) soloStart[i] = frameTimeNanos
            soloProgress[i] = ((frameTimeNanos - soloStart[i]) / 1_000_000f / TurnMillis).coerceIn(0f, 1f)
        }
        // Critically damped glide toward the targets (about GlideMillis to settle).
        val k = 1f - exp(-dt / (GlideMillis / 4f))
        val caseTarget = if (budsOut.isEmpty()) 0f else CaseAsideX
        val pairTarget = if (budsOut.size == 2) 1f else 0f
        caseX += (caseTarget - caseX) * k
        pairRoom += (pairTarget - pairRoom) * k
        if (abs(caseTarget - caseX) < 0.002f) caseX = caseTarget
        if (abs(pairTarget - pairRoom) < 0.002f) pairRoom = pairTarget
        var gliding = caseX != caseTarget || pairRoom != pairTarget

        // Bud trips: out over FlyOutMillis, back in over FlyInMillis.
        for (b in Bud.entries) {
            val i = b.ordinal
            val target = if (b in budsOut) 1f else 0f
            if (outLin[i] < target) outLin[i] = min(target, outLin[i] + dt / FlyOutMillis)
            else if (outLin[i] > target) outLin[i] = max(target, outLin[i] - dt / FlyInMillis)
            if (outLin[i] != target) gliding = true
        }

        // Lid: opens with the case turn; shuts (eased) when the case closes.
        val lidTarget = if (lidClosed) 0f else LidOpenDegrees * smooth(0.35f, 1f, caseProgress)
        if (caseProgress < 1f && !lidClosed) {
            lidAngle = lidTarget
        } else {
            lidAngle += (lidTarget - lidAngle) * (1f - exp(-dt / (LidCloseMillis / 4f)))
            if (abs(lidTarget - lidAngle) < 0.2f) lidAngle = lidTarget
            if (lidAngle != lidTarget) gliding = true
        }
        val turning = caseProgress < 1f || budsProgress < 1f || soloProgress[0] < 1f || soloProgress[1] < 1f

        pose()
        if (uiHelper.isReadyToRender) {
            viewer.render(frameTimeNanos)
            // Fade the view in once the first frames are on screen (not while the model is still being built).
            if (++shownFrames == 2) textureView.animate().alpha(1f).setDuration(HvMotion.modelFadeMillis.toLong()).start()
        }
        if (turning || gliding || extraFrames-- > 0) {
            choreographer.postFrameCallback(this)
        } else {
            running = false
        }
    }

    // Reused every frame (nothing is allocated while animating).
    private val m = FloatArray(16)
    private val caseM = FloatArray(16)
    private val qSlot = FloatArray(4)
    private val qOut = FloatArray(4)
    private val qTmp = FloatArray(4)
    private val slotPoint = FloatArray(4)
    private val slotPos = FloatArray(4)

    private fun pose() {
        // Zoom to fit: half the width the content needs, from where the case is and how far out the buds are.
        val budsRoom = max(smooth(0f, 1f, outLin[0]), smooth(0f, 1f, outLin[1]))
        val budsLeftEdge = abs(BudsCentreX) + BudSpacing + BudHalfWidth
        val halfWidth = max(abs(caseX) + CaseHalfWidth, budsRoom * budsLeftEdge) + 0.25f
        if (textureView.width > 0 && textureView.height > 0) {
            val aspect = textureView.width.toDouble() / textureView.height
            val fitHeight = CameraDistance * 12.0 / (ContentHalfHeight * 1.08)
            val fitWidth = CameraDistance * 12.0 * aspect / halfWidth
            viewer.camera.setLensProjection(min(fitHeight, fitWidth), aspect, 0.1, 100.0)
        }

        val tm = engine.transformManager
        // Case: from a top-down view, turned away, to tilted toward the viewer so the buds inside show.
        val e = easeOutCubic(caseProgress)
        val casePitch = lerp(80f, CasePitch, e)
        val caseYaw = lerp(-80f, 0f, e)
        Matrix.setIdentityM(caseM, 0)
        Matrix.translateM(caseM, 0, caseX, CaseY, 0f)
        Matrix.rotateM(caseM, 0, casePitch, 1f, 0f, 0f)
        Matrix.rotateM(caseM, 0, caseYaw, 0f, 1f, 0f)
        Matrix.scaleM(caseM, 0, ModelScale, ModelScale, ModelScale)
        if (case != 0) tm.setTransform(tm.getInstance(case), caseM)
        if (lid != 0) {
            // The lid swings on its hinge (back top edge). Child of the case.
            Matrix.setIdentityM(m, 0)
            Matrix.translateM(m, 0, 0f, HingeY, HingeZ)
            Matrix.rotateM(m, 0, -lidAngle, 1f, 0f, 0f)
            Matrix.translateM(m, 0, 0f, -HingeY, -HingeZ)
            tm.setTransform(tm.getInstance(lid), m)
        }

        val groupYaw = lerp(-330f, 0f, easeOutCubic(budsProgress))
        for (bud in Bud.entries) {
            val entity = if (bud == Bud.Left) budL else budR
            if (entity == 0) continue
            val i = bud.ordinal
            val side = if (bud == Bud.Left) -1f else 1f
            val t = smooth(0f, 1f, outLin[i]) // eased trip: 0 in the slot, 1 out

            // In the slot: lying stem up, moving with the case. Its position, and its turn as a quaternion.
            slotPoint[0] = SlotX * side; slotPoint[1] = SlotY; slotPoint[2] = SlotZ; slotPoint[3] = 1f
            Matrix.multiplyMV(slotPos, 0, caseM, 0, slotPoint, 0)
            quatAxis(qSlot, casePitch, 1f, 0f, 0f)
            quatAxis(qTmp, caseYaw, 0f, 1f, 0f); quatMul(qSlot, qSlot, qTmp)
            quatAxis(qTmp, -90f, 1f, 0f, 0f); quatMul(qSlot, qSlot, qTmp)

            // Out, beside the case, like Samsung's final pose: the right bud a little higher, each turned slightly
            // outward. A pair turns together around their middle; a bud out second turns on its own.
            val spin = groupYaw + lerp(-330f, 0f, easeOutCubic(soloProgress[i]))
            val g = Math.toRadians(groupYaw.toDouble())
            val ox = BudSpacing * side * pairRoom
            val outX = BudsCentreX + (cos(g) * ox).toFloat()
            val outY = 0.1f + if (side > 0) 0.3f else -0.18f
            val outZ = (-sin(g) * ox).toFloat()
            quatAxis(qOut, -14f * side, 0f, 1f, 0f)

            // Blend: the turn from slot to out (no flips: they are about 40 degrees apart), with the spin added as
            // the bud leaves, so it is exactly the slot pose at 0 and the out pose at 1. It rises in an arc so it
            // lifts out of the case instead of passing through its wall.
            quatSlerp(qTmp, qSlot, qOut, t)
            quatAxis(qOut, spin * t, 0f, 1f, 0f)
            quatMul(qTmp, qOut, qTmp)
            val px = lerp(slotPos[0], outX, t)
            val py = lerp(slotPos[1], outY, t) + sin(PI * t).toFloat() * FlyArc
            val pz = lerp(slotPos[2], outZ, t)
            quatToMatrix(m, qTmp, ModelScale, px, py, pz)
            tm.setTransform(tm.getInstance(entity), m)
        }
    }

    /** Stops drawing. Safe to call at any time, any number of times. */
    fun stop() {
        choreographer.removeFrameCallback(this)
        running = false
        extraFrames = 0
        caseProgress = 1f
        budsProgress = 1f
        soloProgress.fill(1f)
    }

    /** Runs just before ModelViewer tears the engine down. */
    private fun releaseExtras() {
        if (released) return
        released = true
        stop()
        val ibl = viewer.scene.indirectLight
        viewer.scene.indirectLight = null
        ibl?.let { engine.destroyIndirectLight(it) }
        engine.destroyTexture(reflections)
        viewer.scene.removeEntity(rim)
        engine.destroyEntity(rim)
        EntityManager.get().destroy(rim)
    }
}

/** Loads Filament's native libraries once, before the first engine is made. */
private object FilamentLibs {
    init {
        Utils.init()
    }

    fun ensure() = Unit
}

/**
 * A small made-up photo studio for the shiny parts to reflect: a bright soft box up front on the left, light from
 * above, a darker floor. Without it, metal (the stems) renders black.
 */
private fun studioCubemap(engine: Engine, size: Int = 64): Texture {
    val levels = 1 + (ln(size.toFloat()) / ln(2f)).toInt()
    val tex = Texture.Builder()
        .width(size).height(size).levels(levels)
        .sampler(Texture.Sampler.SAMPLER_CUBEMAP)
        .format(Texture.InternalFormat.RGBA8)
        .build(engine)
    val faceBytes = size * size * 4
    val buf = ByteBuffer.allocateDirect(faceBytes * 6).order(ByteOrder.nativeOrder())
    val box = floatArrayOf(-0.45f, 0.55f, 0.7f).also { v -> val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); for (i in 0..2) v[i] /= l }
    for (face in 0 until 6) {
        for (j in 0 until size) for (i in 0 until size) {
            val a = 2f * (i + 0.5f) / size - 1f
            val b = 2f * (j + 0.5f) / size - 1f
            // OpenGL cubemap face order and orientation: +X, -X, +Y, -Y, +Z, -Z.
            var x: Float; var y: Float; var z: Float
            when (face) {
                0 -> { x = 1f; y = -b; z = -a }
                1 -> { x = -1f; y = -b; z = a }
                2 -> { x = a; y = 1f; z = b }
                3 -> { x = a; y = -1f; z = -b }
                4 -> { x = a; y = -b; z = 1f }
                else -> { x = -a; y = -b; z = -1f }
            }
            val l = sqrt(x * x + y * y + z * z); x /= l; y /= l; z /= l
            val sky = smooth(-0.35f, 0.9f, y)
            // A dim sky: the stems face up while the buds lie in the case, and a bright sky turned them white.
            var v = 0.2f + 0.3f * sky
            val d = x * box[0] + y * box[1] + z * box[2]
            if (d > 0.82f) v = 1f else if (d > 0.6f) v = maxOf(v, 0.45f + 0.55f * (d - 0.6f) / 0.22f)
            // A soft strip light straight in front, so stems facing the viewer still catch light.
            if (z > 0.75f && y > -0.2f && y < 0.35f) v = maxOf(v, 0.55f)
            val c = (v.coerceIn(0f, 1f) * 255f).toInt().toByte()
            buf.put(c); buf.put(c); buf.put((minOf(255, (v * 262f).toInt())).toByte()); buf.put(255.toByte())
        }
    }
    buf.flip()
    val offsets = IntArray(6) { it * faceBytes }
    tex.setImage(engine, 0, Texture.PixelBufferDescriptor(buf, Texture.Format.RGBA, Texture.Type.UBYTE), offsets)
    tex.generateMipmaps(engine)
    return tex
}

private fun smooth(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// Tiny quaternion helpers (x, y, z, w) for blending turns. They write into arrays passed in, so they allocate nothing.

/** A turn of [deg] degrees around the unit axis (x, y, z). */
private fun quatAxis(out: FloatArray, deg: Float, x: Float, y: Float, z: Float) {
    val h = Math.toRadians(deg.toDouble()) / 2
    val s = sin(h).toFloat()
    out[0] = x * s; out[1] = y * s; out[2] = z * s; out[3] = cos(h).toFloat()
}

/** out = a * b (b's turn first, then a's), like multiplying matrices. [out] may be [a] or [b]. */
private fun quatMul(out: FloatArray, a: FloatArray, b: FloatArray) {
    val x = a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1]
    val y = a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0]
    val z = a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3]
    val w = a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]
    out[0] = x; out[1] = y; out[2] = z; out[3] = w
}

/** The turn [t] of the way from [a] to [b], the short way round. [out] must not be [a] or [b]. */
private fun quatSlerp(out: FloatArray, a: FloatArray, b: FloatArray, t: Float) {
    var dot = a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3]
    val sign = if (dot < 0f) -1f else 1f
    dot *= sign
    val wa: Float
    val wb: Float
    if (dot > 0.9995f) {
        wa = 1f - t; wb = t * sign
    } else {
        val theta = acos(dot.toDouble())
        val st = sin(theta)
        wa = (sin((1 - t) * theta) / st).toFloat()
        wb = (sin(t * theta) / st).toFloat() * sign
    }
    var len = 0f
    for (k in 0..3) { out[k] = a[k] * wa + b[k] * wb; len += out[k] * out[k] }
    val inv = 1f / sqrt(len)
    for (k in 0..3) out[k] *= inv
}

/** A transform (column-major, as Filament and android.opengl.Matrix use) from a turn, a uniform scale and a position. */
private fun quatToMatrix(m: FloatArray, q: FloatArray, scale: Float, px: Float, py: Float, pz: Float) {
    val x = q[0]; val y = q[1]; val z = q[2]; val w = q[3]
    m[0] = (1 - 2 * (y * y + z * z)) * scale; m[1] = 2 * (x * y + w * z) * scale; m[2] = 2 * (x * z - w * y) * scale; m[3] = 0f
    m[4] = 2 * (x * y - w * z) * scale; m[5] = (1 - 2 * (x * x + z * z)) * scale; m[6] = 2 * (y * z + w * x) * scale; m[7] = 0f
    m[8] = 2 * (x * z + w * y) * scale; m[9] = 2 * (y * z - w * x) * scale; m[10] = (1 - 2 * (x * x + y * y)) * scale; m[11] = 0f
    m[12] = px; m[13] = py; m[14] = pz; m[15] = 1f
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun easeOutCubic(t: Float): Float = 1f - (1f - t) * (1f - t) * (1f - t)
