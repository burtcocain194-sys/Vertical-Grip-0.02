package com.example.ui.game

import android.annotation.SuppressLint
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.engine3d.ClimbingGLRenderer
import com.example.engine3d.RenderOverlayState
import com.example.engine3d.RockSurfaceField
import com.example.engine3d.Vec3
import com.example.model.PhysicsSnapshot

@SuppressLint("ClickableViewAccessibility")
@Composable
fun ClimbingGLView(
    surfaceField: RockSurfaceField,
    overlayState: RenderOverlayState,
    onPhysicsStep: (Float) -> PhysicsSnapshot,
    onOrbitDrag: (deltaYawDeg: Float, deltaPitchDeg: Float) -> Unit,
    onResetOrbit: () -> Unit,
    onTapWallPlane: ((Vec3) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val renderer = remember {
        ClimbingGLRenderer(context, surfaceField)
    }

    LaunchedEffect(onPhysicsStep) {
        renderer.setPhysicsStepper(onPhysicsStep)
    }

    LaunchedEffect(surfaceField) {
        renderer.setSurfaceField(surfaceField)
    }

    LaunchedEffect(overlayState) {
        renderer.updateState(overlayState)
    }

    val glView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            setEGLConfigChooser(8, 8, 8, 8, 24, 0)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            preserveEGLContextOnPause = true
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val bridge = remember { OrbitTouchBridge() }
    bridge.onOrbitDrag = onOrbitDrag
    bridge.onResetOrbit = onResetOrbit
    bridge.onTapWallPlane = onTapWallPlane

    AndroidView(
        factory = {
            glView.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        val now = System.currentTimeMillis()
                        if (bridge.onTapWallPlane == null && now - bridge.lastDownMs in 60L..290L && !bridge.movedSinceDown) {
                            bridge.onResetOrbit()
                        }
                        bridge.lastDownMs = now
                        bridge.lastX = event.x
                        bridge.lastY = event.y
                        bridge.totalMove = 0f
                        bridge.movedSinceDown = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.x - bridge.lastX
                        val dy = event.y - bridge.lastY
                        bridge.lastX = event.x
                        bridge.lastY = event.y
                        bridge.totalMove += kotlin.math.abs(dx) + kotlin.math.abs(dy)
                        if (bridge.totalMove > 10f) {
                            bridge.movedSinceDown = true
                        }
                        // Continuous smooth orbital drag around the focus point
                        bridge.onOrbitDrag(dx * -0.22f, dy * 0.18f)
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!bridge.movedSinceDown && bridge.onTapWallPlane != null) {
                            val hit = renderer.raycastWallPlane(event.x, event.y)
                            if (hit != null) {
                                bridge.onTapWallPlane?.invoke(hit)
                            }
                        }
                    }
                }
                true
            }
            glView
        },
        modifier = modifier
    )
}

private class OrbitTouchBridge {
    var lastX: Float = 0f
    var lastY: Float = 0f
    var lastDownMs: Long = 0L
    var totalMove: Float = 0f
    var movedSinceDown: Boolean = false
    var onOrbitDrag: (Float, Float) -> Unit = { _, _ -> }
    var onResetOrbit: () -> Unit = {}
    var onTapWallPlane: ((Vec3) -> Unit)? = null
}
