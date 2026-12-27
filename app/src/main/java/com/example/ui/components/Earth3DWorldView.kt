package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.character.CharacterCatalog
import com.example.character.PlayerCharacter
import com.example.geo.AircraftState
import com.example.geo.EnuCoord
import com.example.geo.Geodesy
import com.example.geo.GeodeticCoord
import com.example.geo.GlobalNpc
import com.example.geo.KayangaDataset
import com.example.geo.OpenWorldMission
import com.example.geo.OsmDynamicBuilding
import com.example.geo.RealMapLayer
import com.example.geo.RoadNode
import com.example.geo.WebMercator
import com.example.geo.WorldVehicle
import com.example.simulation.ResidentAgent
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Collections
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow

private data class SceneFrame(
    val cameraCoord: GeodeticCoord,
    val cameraZoom: Float,
    val mapLayer: RealMapLayer,
    val player: PlayerCharacter?,
    val residents: List<ResidentAgent>,
    val vehicles: List<WorldVehicle>,
    val globalNpcs: List<GlobalNpc>,
    val osmBuildings: List<OsmDynamicBuilding>,
    val activeRoute: List<RoadNode>,
    val mission: OpenWorldMission?,
    val selectedCoord: GeodeticCoord?,
    val walkPath: List<GeodeticCoord>,
    val aircraft: AircraftState,
    val isFirstPerson: Boolean,
    val isJumping: Boolean
)

@Composable
fun Earth3DWorldView(
    cameraCoord: GeodeticCoord,
    cameraZoom: Float,
    mapLayer: RealMapLayer,
    player: PlayerCharacter?,
    residents: List<ResidentAgent>,
    vehicles: List<WorldVehicle>,
    globalNpcs: List<GlobalNpc>,
    osmBuildings: List<OsmDynamicBuilding>,
    activeRoute: List<RoadNode>,
    mission: OpenWorldMission?,
    selectedCoord: GeodeticCoord?,
    walkPath: List<GeodeticCoord>,
    aircraft: AircraftState,
    isFirstPerson: Boolean,
    isJumping: Boolean,
    onPanDelta: (Double, Double) -> Unit,
    onZoomDelta: (Float) -> Unit,
    onTapCoordinate: (GeodeticCoord) -> Unit,
    onTileError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val sceneView = remember(context) { mutableStateOf<Earth3DGLSurfaceView?>(null) }
    val frame = SceneFrame(
        cameraCoord = cameraCoord,
        cameraZoom = cameraZoom,
        mapLayer = mapLayer,
        player = player,
        residents = residents,
        vehicles = vehicles,
        globalNpcs = globalNpcs,
        osmBuildings = osmBuildings,
        activeRoute = activeRoute,
        mission = mission,
        selectedCoord = selectedCoord,
        walkPath = walkPath,
        aircraft = aircraft,
        isFirstPerson = isFirstPerson,
        isJumping = isJumping
    )
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            Earth3DGLSurfaceView(ctx).also {
                sceneView.value = it
                it.setScene(frame)
                it.setGestures(onPanDelta, onZoomDelta, onTapCoordinate)
                it.setTileErrorListener(onTileError)
            }
        },
        update = { view ->
            sceneView.value = view
            view.setScene(frame)
            view.setGestures(onPanDelta, onZoomDelta, onTapCoordinate)
            view.setTileErrorListener(onTileError)
        }
    )
    DisposableEffect(lifecycleOwner, sceneView.value) {
        val view = sceneView.value
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view?.onResume()
                Lifecycle.Event.ON_PAUSE -> view?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            view?.release()
        }
    }
}

private class Earth3DGLSurfaceView(context: Context) : GLSurfaceView(context) {
    private val sceneRenderer = Earth3DRenderer(context.applicationContext)
    private var frame = SceneFrame(
        cameraCoord = KayangaDataset.KAYANGA_ORIGIN,
        cameraZoom = 16.8f,
        mapLayer = RealMapLayer.SATELLITE,
        player = null,
        residents = emptyList(),
        vehicles = emptyList(),
        globalNpcs = emptyList(),
        osmBuildings = emptyList(),
        activeRoute = emptyList(),
        mission = null,
        selectedCoord = null,
        walkPath = emptyList(),
        aircraft = AircraftState(),
        isFirstPerson = false,
        isJumping = false
    )
    private var onPan: (Double, Double) -> Unit = { _, _ -> }
    private var onZoom: (Float) -> Unit = {}
    private var onTap: (GeodeticCoord) -> Unit = {}
    private var onTileError: (String) -> Unit = {}
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var moved = false
    private var scaleGesture = false
    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            scaleGesture = true
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            onZoom((ln(detector.scaleFactor.toDouble()) / ln(2.0)).toFloat())
            return true
        }
    })

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(sceneRenderer)
        sceneRenderer.setFrameInvalidator { requestRender() }
        renderMode = RENDERMODE_WHEN_DIRTY
        isFocusable = true
    }

    fun setScene(next: SceneFrame) {
        frame = next
        sceneRenderer.setScene(next)
        requestRender()
    }

    fun setGestures(
        pan: (Double, Double) -> Unit,
        zoom: (Float) -> Unit,
        tap: (GeodeticCoord) -> Unit
    ) {
        onPan = pan
        onZoom = zoom
        onTap = tap
    }

    fun setTileErrorListener(listener: (String) -> Unit) {
        onTileError = listener
        sceneRenderer.setTileErrorListener { message ->
            Handler(context.mainLooper).post { onTileError(message) }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                moved = false
                scaleGesture = false
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                scaleGesture = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!scaleGesture && event.pointerCount == 1) {
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    if (kotlin.math.abs(event.x - downX) + kotlin.math.abs(event.y - downY) > 12f) moved = true
                    val zoom = floor(frame.cameraZoom).toInt().coerceIn(2, 18)
                    val metersPerPixel = WebMercator.metersPerPixelAtLat(frame.cameraCoord.latitude, zoom.toDouble())
                    onPan(-dx * metersPerPixel, dy * metersPerPixel)
                    lastX = event.x
                    lastY = event.y
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved && !scaleGesture) {
                    val zoom = floor(frame.cameraZoom).toInt().coerceIn(2, 18)
                    val metersPerPixel = WebMercator.metersPerPixelAtLat(frame.cameraCoord.latitude, zoom.toDouble())
                    val east = (event.x - width / 2.0) * metersPerPixel
                    val north = -(event.y - height / 2.0) * metersPerPixel
                    onTap(Geodesy.enuToGeodetic(EnuCoord(east, north, 0.0), frame.cameraCoord))
                }
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    fun release() {
        onPause()
        sceneRenderer.close()
    }

    override fun onDetachedFromWindow() {
        onPause()
        super.onDetachedFromWindow()
    }
}

private class Earth3DRenderer(context: Context) : GLSurfaceView.Renderer {
    @Volatile private var scene = SceneFrame(
        cameraCoord = KayangaDataset.KAYANGA_ORIGIN,
        cameraZoom = 16.8f,
        mapLayer = RealMapLayer.SATELLITE,
        player = null,
        residents = emptyList(),
        vehicles = emptyList(),
        globalNpcs = emptyList(),
        osmBuildings = emptyList(),
        activeRoute = emptyList(),
        mission = null,
        selectedCoord = null,
        walkPath = emptyList(),
        aircraft = AircraftState(),
        isFirstPerson = false,
        isJumping = false
    )
    private val tileDirectory = java.io.File(context.cacheDir, "earth_3d_tiles").apply { mkdirs() }
    private val downloadExecutor = Executors.newSingleThreadExecutor()
    private val pendingTiles = ConcurrentHashMap.newKeySet<String>()
    private val failedTiles = ConcurrentHashMap<String, Long>()
    private val downloadedTiles = Collections.synchronizedMap(LinkedHashMap<String, Bitmap>(16, 0.75f, true))
    private val textures = LinkedHashMap<String, Int>()
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private var program = 0
    private var positionAttribute = 0
    private var normalAttribute = 0
    private var uvAttribute = 0
    private var mvpUniform = 0
    private var tintUniform = 0
    private var samplerUniform = 0
    private var useTextureUniform = 0
    private var surfaceWidth = 1
    private var surfaceHeight = 1
    private val cubeBuffer = floatBuffer(cubeVertices())
    private val terrainVertices = FloatArray(4 * 4 * 6 * 8)
    private val terrainBuffer = ByteBuffer.allocateDirect(terrainVertices.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()
    @Volatile private var closed = false
    @Volatile private var onTileError: (String) -> Unit = {}
    @Volatile private var onFrameInvalidated: () -> Unit = {}

    fun close() {
        if (closed) return
        closed = true
        downloadExecutor.shutdownNow()
        synchronized(downloadedTiles) {
            downloadedTiles.values.forEach { bitmap -> if (!bitmap.isRecycled) bitmap.recycle() }
            downloadedTiles.clear()
        }
    }

    fun setScene(next: SceneFrame) {
        scene = next
    }

    fun setTileErrorListener(listener: (String) -> Unit) {
        onTileError = listener
    }

    fun setFrameInvalidator(invalidator: () -> Unit) {
        onFrameInvalidated = invalidator
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.43f, 0.68f, 0.82f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        positionAttribute = GLES20.glGetAttribLocation(program, "aPosition")
        normalAttribute = GLES20.glGetAttribLocation(program, "aNormal")
        uvAttribute = GLES20.glGetAttribLocation(program, "aUv")
        mvpUniform = GLES20.glGetUniformLocation(program, "uMvp")
        tintUniform = GLES20.glGetUniformLocation(program, "uTint")
        samplerUniform = GLES20.glGetUniformLocation(program, "uTexture")
        useTextureUniform = GLES20.glGetUniformLocation(program, "uUseTexture")
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
        val ratio = surfaceWidth.toFloat() / surfaceHeight
        Matrix.perspectiveM(projection, 0, 52f, ratio, 0.1f, 50_000f)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val snapshot = scene
        val origin = if (snapshot.aircraft.isActive) snapshot.aircraft.position else snapshot.cameraCoord
        val zoom = snapshot.cameraZoom.coerceIn(2f, 18.5f)
        val altitude = (28.0 * 2.0.pow(16.0 - zoom.toDouble())).toFloat().coerceIn(12f, 12_000f)
        val heading = when {
            snapshot.aircraft.isActive -> snapshot.aircraft.headingDeg
            snapshot.walkPath.size >= 2 -> Geodesy.bearingDegrees(
                snapshot.walkPath[snapshot.walkPath.lastIndex - 1],
                snapshot.walkPath.last()
            )
            else -> 0.0
        }
        val headingRadians = Math.toRadians(heading)
        val forwardEast = kotlin.math.sin(headingRadians).toFloat()
        val forwardNorth = kotlin.math.cos(headingRadians).toFloat()
        val firstPerson = snapshot.isFirstPerson && !snapshot.aircraft.isActive
        val cameraDistance = if (firstPerson) 0.0f else altitude * 0.72f
        val eyeX = -forwardEast * cameraDistance
        val eyeZ = forwardNorth * cameraDistance
        val eyeY = if (firstPerson) 1.65f else altitude
        val targetX = forwardEast * 12f
        val targetZ = -forwardNorth * 12f
        Matrix.setLookAtM(
            view, 0,
            eyeX, eyeY, eyeZ,
            targetX, if (firstPerson) 1.5f else 0f, targetZ,
            0f, 1f, 0f
        )
        GLES20.glUseProgram(program)
        drawSatelliteTerrain(snapshot, origin)
        drawWorldObjects(snapshot, origin)
    }

    private fun drawSatelliteTerrain(snapshot: SceneFrame, origin: GeodeticCoord) {
        val zoom = floor(snapshot.cameraZoom).toInt().coerceIn(2, 18)
        val centerX = WebMercator.lonToFractionalTileX(origin.longitude, zoom)
        val centerY = WebMercator.latToFractionalTileY(origin.latitude, zoom)
        val tileMeters = WebMercator.metersPerPixelAtLat(origin.latitude, zoom.toDouble()) * 256.0
        val minX = floor(centerX - 1.5).toInt()
        val minY = floor(centerY - 1.5).toInt()
        val maxTile = (1 shl zoom) - 1
        for (tileX in minX..minX + 2) {
            for (tileY in minY..minY + 2) {
                if (tileY !in 0..maxTile) continue
                val wrappedX = ((tileX % (1 shl zoom)) + (1 shl zoom)) % (1 shl zoom)
                val key = "${snapshot.mapLayer.name}_${zoom}_${wrappedX}_${tileY}"
                val texture = synchronized(downloadedTiles) {
                    downloadedTiles[key]?.let { uploadTexture(key, it) }
                }
                requestTile(snapshot.mapLayer, zoom, wrappedX, tileY, key)
                val left = (tileX - centerX) * tileMeters
                val south = (tileY - centerY) * tileMeters
                val groundHeight = if (snapshot.aircraft.isActive) -snapshot.aircraft.groundAglMeters().toFloat() else 0f
                fillTerrainTileVertices(terrainVertices, left.toFloat(), south.toFloat(), tileMeters.toFloat(), groundHeight)
                terrainBuffer.clear()
                terrainBuffer.put(terrainVertices)
                terrainBuffer.position(0)
                bindGeometry(terrainBuffer)
                Matrix.setIdentityM(model, 0)
                setMvp(model)
                GLES20.glUniform4f(tintUniform, 1f, 1f, 1f, 1f)
                GLES20.glUniform1i(useTextureUniform, if (texture != null) 1 else 0)
                if (texture != null) {
                    GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
                    GLES20.glUniform1i(samplerUniform, 0)
                } else {
                    GLES20.glUniform4f(tintUniform, 0.22f, 0.32f, 0.25f, 1f)
                }
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, terrainVertices.size / 8)
            }
        }
    }

    private fun drawWorldObjects(snapshot: SceneFrame, origin: GeodeticCoord) {
        if (snapshot.aircraft.isActive) {
            val plane = snapshot.aircraft
            drawCube(0f, 0f, 0f, 4.5f, 1.4f, 7f, 0.95f, 0.82f, 0.16f, plane.headingDeg.toFloat(), plane.bankAngleDeg.toFloat())
            drawCube(0f, 0.05f, 0f, 17f, 0.35f, 2.0f, 0.82f, 0.88f, 0.93f, plane.headingDeg.toFloat(), plane.bankAngleDeg.toFloat())
            drawCube(0f, -0.5f, 2.5f, 6f, 0.3f, 1.0f, 0.82f, 0.88f, 0.93f, plane.headingDeg.toFloat(), plane.bankAngleDeg.toFloat())
        } else {
            val player = snapshot.player
            if (player != null && player.ridingVehicleId == null && !snapshot.isFirstPerson) {
                val playerPos = player.position
                val enu = Geodesy.geodeticToEnu(playerPos, origin)
                val appearance = player.appearance
                val skin = CharacterCatalog.skinTonePalette[appearance.skinToneIndex.coerceIn(0, 7)]
                val skinRed = ((skin shr 16) and 0xFF).toFloat() / 255f
                val skinGreen = ((skin shr 8) and 0xFF).toFloat() / 255f
                val skinBlue = (skin and 0xFF).toFloat() / 255f
                val outfitColor = when (appearance.clothingStyle.lowercase()) {
                    "formal" -> floatArrayOf(0.12f, 0.18f, 0.30f)
                    "work" -> floatArrayOf(0.24f, 0.42f, 0.25f)
                    "kitenge" -> floatArrayOf(0.72f, 0.24f, 0.16f)
                    else -> floatArrayOf(0.24f, 0.46f, 0.76f)
                }
                val trailBearing = if (snapshot.walkPath.size >= 2) {
                    Geodesy.bearingDegrees(
                        snapshot.walkPath[snapshot.walkPath.lastIndex - 1],
                        snapshot.walkPath.last()
                    ).toFloat()
                } else 0f
                val jumpHeight = if (snapshot.isJumping) 0.65f else 0f
                drawHumanoid(
                    enu.eastMeters.toFloat(),
                    enu.upMeters.toFloat() + jumpHeight,
                    -enu.northMeters.toFloat(),
                    0.28f,
                    appearance.heightCm / 100f,
                    outfitColor[0],
                    outfitColor[1],
                    outfitColor[2],
                    skinRed,
                    skinGreen,
                    skinBlue,
                    trailBearing
                )
            }
        }

        snapshot.vehicles.forEach { vehicle ->
            val position = vehicle.resolvedPosition()
            val enu = Geodesy.geodeticToEnu(position, origin)
            val x = enu.eastMeters.toFloat()
            val z = -enu.northMeters.toFloat()
            val heading = vehicle.headingDeg.toFloat()
            if (vehicle.kind == "BODA_BODA") {
                drawCube(x, 0.75f, z, 0.7f, 0.7f, 2.0f, 0.12f, 0.72f, 0.92f, heading)
                drawCube(x, 1.4f, z - 0.1f, 0.65f, 0.55f, 0.8f, 0.96f, 0.65f, 0.1f, heading)
                drawCube(x, 1.8f, z - 0.15f, 0.42f, 0.42f, 0.42f, 0.88f, 0.62f, 0.48f, heading)
            } else {
                drawCube(x, 0.75f, z, 2.1f, 0.8f, 4.3f, 0.96f, 0.48f, 0.08f, heading)
                drawCube(x, 1.5f, z - 0.15f, 1.7f, 0.85f, 2.3f, 0.23f, 0.55f, 0.72f, heading)
                for (side in listOf(-1f, 1f)) {
                    for (axle in listOf(-1.3f, 1.3f)) {
                        drawCube(x + side * 1.05f, 0.35f, z + axle, 0.28f, 0.65f, 0.75f, 0.08f, 0.09f, 0.1f, heading)
                    }
                }
            }
        }

        snapshot.globalNpcs.forEach { npc ->
            val enu = Geodesy.geodeticToEnu(npc.position, origin)
            drawHumanoid(
                enu.eastMeters.toFloat(), enu.upMeters.toFloat(), -enu.northMeters.toFloat(),
                0.22f, 1.65f, 0.3f, 0.72f, 0.36f, 0.55f, 0.34f, 0.23f, npc.headingDeg.toFloat()
            )
        }

        val kayangaDistance = Geodesy.haversineMeters(origin, KayangaDataset.KAYANGA_ORIGIN)
        if (kayangaDistance < 5000.0) {
            KayangaDataset.buildings.forEach { building ->
                val geo = Geodesy.enuToGeodetic(EnuCoord(building.centerEastM, building.centerNorthM, 0.0), KayangaDataset.KAYANGA_ORIGIN)
                val local = Geodesy.geodeticToEnu(geo, origin)
                drawCube(
                    local.eastMeters.toFloat(),
                    (building.heightMeters / 2.0).toFloat(),
                    -local.northMeters.toFloat(),
                    (building.halfWidthM * 2.0).toFloat(),
                    building.heightMeters.toFloat(),
                    (building.halfDepthM * 2.0).toFloat(),
                    0.62f, 0.58f, 0.46f
                )
            }
            snapshot.residents.forEach { resident ->
                val geo = Geodesy.enuToGeodetic(EnuCoord(resident.eastM, resident.northM, 0.0), KayangaDataset.KAYANGA_ORIGIN)
                val local = Geodesy.geodeticToEnu(geo, origin)
                drawHumanoid(
                    local.eastMeters.toFloat(), local.upMeters.toFloat(), -local.northMeters.toFloat(),
                    0.22f, 1.62f, 0.3f, 0.18f, 0.72f, 0.55f, 0.34f, 0.23f
                )
            }
        }

        snapshot.osmBuildings.forEach { building ->
            val local = Geodesy.geodeticToEnu(building.coord, origin)
            drawCube(
                local.eastMeters.toFloat(),
                (building.heightMeters / 2.0).toFloat(),
                -local.northMeters.toFloat(),
                (building.halfWidthM * 2.0).toFloat(),
                building.heightMeters.toFloat(),
                (building.halfDepthM * 2.0).toFloat(),
                0.68f, 0.68f, 0.65f
            )
        }

        snapshot.mission?.let { mission ->
            val local = Geodesy.geodeticToEnu(mission.targetCoord, origin)
            drawCube(local.eastMeters.toFloat(), 2.0f, -local.northMeters.toFloat(), 1f, 4f, 1f, 1f, 0.78f, 0.08f)
        }
        snapshot.selectedCoord?.let { selected ->
            val local = Geodesy.geodeticToEnu(selected, origin)
            drawCube(local.eastMeters.toFloat(), 1.8f, -local.northMeters.toFloat(), 0.7f, 3.6f, 0.7f, 0.1f, 0.9f, 0.95f)
        }
        snapshot.walkPath.takeLast(30).forEach { point ->
            val local = Geodesy.geodeticToEnu(point, origin)
            drawCube(local.eastMeters.toFloat(), 0.12f, -local.northMeters.toFloat(), 0.7f, 0.12f, 0.7f, 0.12f, 0.74f, 0.92f)
        }
        snapshot.activeRoute.forEach { node ->
            val geo = Geodesy.enuToGeodetic(EnuCoord(node.eastM, node.northM, 0.0), KayangaDataset.KAYANGA_ORIGIN)
            val local = Geodesy.geodeticToEnu(geo, origin)
            drawCube(local.eastMeters.toFloat(), 0.16f, -local.northMeters.toFloat(), 2.5f, 0.16f, 2.5f, 0.98f, 0.78f, 0.08f)
        }
    }

    private fun drawHumanoid(
        x: Float,
        y: Float,
        z: Float,
        scale: Float,
        height: Float,
        red: Float,
        green: Float,
        blue: Float,
        skinRed: Float,
        skinGreen: Float,
        skinBlue: Float,
        heading: Float = 0f
    ) {
        drawCube(x, y + height * 0.48f, z, scale * 1.7f, height * 0.48f, scale, red, green, blue, heading)
        drawCube(x, y + height * 0.86f, z, scale * 0.8f, height * 0.32f, scale * 0.8f, skinRed, skinGreen, skinBlue, heading)
        drawCube(x - scale * 0.65f, y + height * 0.45f, z, scale * 0.45f, height * 0.45f, scale * 0.48f, red, green, blue, heading)
        drawCube(x + scale * 0.65f, y + height * 0.45f, z, scale * 0.45f, height * 0.45f, scale * 0.48f, red, green, blue, heading)
        drawCube(x - scale * 0.32f, y + height * 0.12f, z, scale * 0.5f, height * 0.24f, scale * 0.55f, 0.12f, 0.16f, 0.2f, heading)
        drawCube(x + scale * 0.32f, y + height * 0.12f, z, scale * 0.5f, height * 0.24f, scale * 0.55f, 0.12f, 0.16f, 0.2f, heading)
    }

    private fun drawCube(
        x: Float,
        y: Float,
        z: Float,
        width: Float,
        height: Float,
        depth: Float,
        red: Float,
        green: Float,
        blue: Float,
        heading: Float = 0f,
        roll: Float = 0f
    ) {
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, x, y, z)
        if (heading != 0f) Matrix.rotateM(model, 0, -heading, 0f, 1f, 0f)
        if (roll != 0f) Matrix.rotateM(model, 0, roll, 0f, 0f, 1f)
        Matrix.scaleM(model, 0, width, height, depth)
        setMvp(model)
        GLES20.glUniform4f(tintUniform, red, green, blue, 1f)
        GLES20.glUniform1i(useTextureUniform, 0)
        bindGeometry(cubeBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, CUBE_VERTEX_COUNT)
    }

    private fun setMvp(modelMatrix: FloatArray) {
        Matrix.multiplyMM(mvp, 0, view, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvp, 0, projection, 0, mvp, 0)
        GLES20.glUniformMatrix4fv(mvpUniform, 1, false, mvp, 0)
    }

    private fun bindGeometry(buffer: FloatBuffer) {
        buffer.position(0)
        GLES20.glVertexAttribPointer(positionAttribute, 3, GLES20.GL_FLOAT, false, 32, buffer)
        GLES20.glEnableVertexAttribArray(positionAttribute)
        buffer.position(3)
        GLES20.glVertexAttribPointer(normalAttribute, 3, GLES20.GL_FLOAT, false, 32, buffer)
        GLES20.glEnableVertexAttribArray(normalAttribute)
        buffer.position(6)
        GLES20.glVertexAttribPointer(uvAttribute, 2, GLES20.GL_FLOAT, false, 32, buffer)
        GLES20.glEnableVertexAttribArray(uvAttribute)
    }

    private fun uploadTexture(key: String, bitmap: Bitmap): Int {
        textures[key]?.let { return it }
        val texture = IntArray(1)
        GLES20.glGenTextures(1, texture, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        android.opengl.GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        textures[key] = texture[0]
        if (textures.size > 18) {
            val oldest = textures.entries.iterator().next()
            textures.remove(oldest.key)
            GLES20.glDeleteTextures(1, intArrayOf(oldest.value), 0)
        }
        return texture[0]
    }

    private fun requestTile(layer: RealMapLayer, zoom: Int, x: Int, y: Int, key: String) {
        val failedAt = failedTiles[key]
        if (closed ||
            (failedAt != null && System.currentTimeMillis() - failedAt < TILE_RETRY_DELAY_MS) ||
            synchronized(downloadedTiles) { key in downloadedTiles } ||
            !pendingTiles.add(key)
        ) return
        failedTiles.remove(key)
        downloadExecutor.execute {
            try {
                val cacheFile = java.io.File(tileDirectory, "$key.png")
                val bitmap = if (cacheFile.exists() && cacheFile.length() > 100L) {
                    BitmapFactory.decodeFile(cacheFile.absolutePath)
                } else {
                    val tileUrl = when (layer) {
                        RealMapLayer.SATELLITE -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$zoom/$y/$x"
                        RealMapLayer.TOPO -> "https://tile.opentopomap.org/$zoom/$x/$y.png"
                        RealMapLayer.OSM_STREET -> "https://tile.openstreetmap.org/$zoom/$x/$y.png"
                    }
                    val connection = URL(tileUrl).openConnection() as HttpURLConnection
                    connection.connectTimeout = 5000
                    connection.readTimeout = 7000
                    connection.setRequestProperty("User-Agent", "ProjectEarthOpenWorld/1.0 (Android 3D map)")
                    try {
                        connection.inputStream.use { input ->
                            val bytes = ByteArrayOutputStream().use { output ->
                                input.copyTo(output)
                                output.toByteArray()
                            }
                            if (bytes.size > 100) cacheFile.writeBytes(bytes)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
                    } finally {
                        connection.disconnect()
                    }
                }
                if (bitmap != null) {
                    synchronized(downloadedTiles) {
                        if (closed) {
                            if (!bitmap.isRecycled) bitmap.recycle()
                        } else {
                            downloadedTiles[key] = bitmap
                            while (downloadedTiles.size > 18) {
                                val oldest = downloadedTiles.entries.iterator()
                                val removed = oldest.next()
                                oldest.remove()
                                if (!removed.value.isRecycled) removed.value.recycle()
                            }
                        }
                    }
                    if (!closed) onFrameInvalidated()
                } else {
                    failedTiles[key] = System.currentTimeMillis()
                    if (!closed) {
                        onTileError("${layer.label} image tile could not be decoded.")
                        onFrameInvalidated()
                    }
                }
            } catch (_: Exception) {
                failedTiles[key] = System.currentTimeMillis()
                if (!closed) {
                    onTileError("${layer.label} image tile unavailable. Check your connection.")
                    onFrameInvalidated()
                }
            } finally {
                pendingTiles.remove(key)
            }
        }
    }

    private fun fillTerrainTileVertices(
        output: FloatArray,
        left: Float,
        south: Float,
        size: Float,
        elevation: Float
    ) {
        val subdivisions = 4
        var index = 0
        for (row in 0 until subdivisions) {
            for (column in 0 until subdivisions) {
                val x0 = left + size * column / subdivisions
                val x1 = left + size * (column + 1) / subdivisions
                val z0 = south + size * row / subdivisions
                val z1 = south + size * (row + 1) / subdivisions
                val u0 = column.toFloat() / subdivisions
                val u1 = (column + 1).toFloat() / subdivisions
                val v0 = row.toFloat() / subdivisions
                val v1 = (row + 1).toFloat() / subdivisions
                index = putTerrainVertex(output, index, x0, z0, u0, v0, elevation)
                index = putTerrainVertex(output, index, x0, z1, u0, v1, elevation)
                index = putTerrainVertex(output, index, x1, z0, u1, v0, elevation)
                index = putTerrainVertex(output, index, x1, z0, u1, v0, elevation)
                index = putTerrainVertex(output, index, x0, z1, u0, v1, elevation)
                index = putTerrainVertex(output, index, x1, z1, u1, v1, elevation)
            }
        }
    }

    private fun putTerrainVertex(
        output: FloatArray,
        start: Int,
        x: Float,
        z: Float,
        u: Float,
        v: Float,
        elevation: Float
    ): Int {
        output[start] = x
        output[start + 1] = elevation
        output[start + 2] = z
        output[start + 3] = 0f
        output[start + 4] = 1f
        output[start + 5] = 0f
        output[start + 6] = u
        output[start + 7] = v
        return start + 8
    }

    private fun floatBuffer(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(values); position(0) }

    private fun cubeVertices(): FloatArray {
        val vertices = ArrayList<Float>(CUBE_VERTEX_COUNT * 8)
        fun face(
            normal: FloatArray,
            a: FloatArray,
            b: FloatArray,
            c: FloatArray,
            d: FloatArray
        ) {
            listOf(a to floatArrayOf(0f, 0f), b to floatArrayOf(1f, 0f), c to floatArrayOf(0f, 1f),
                b to floatArrayOf(1f, 0f), d to floatArrayOf(1f, 1f), c to floatArrayOf(0f, 1f)).forEach { (point, uv) ->
                vertices.addAll(point.toList())
                vertices.addAll(normal.toList())
                vertices.addAll(uv.toList())
            }
        }
        val p000 = floatArrayOf(-0.5f, -0.5f, -0.5f)
        val p001 = floatArrayOf(-0.5f, -0.5f, 0.5f)
        val p010 = floatArrayOf(-0.5f, 0.5f, -0.5f)
        val p011 = floatArrayOf(-0.5f, 0.5f, 0.5f)
        val p100 = floatArrayOf(0.5f, -0.5f, -0.5f)
        val p101 = floatArrayOf(0.5f, -0.5f, 0.5f)
        val p110 = floatArrayOf(0.5f, 0.5f, -0.5f)
        val p111 = floatArrayOf(0.5f, 0.5f, 0.5f)
        face(floatArrayOf(0f, 0f, 1f), p001, p101, p011, p111)
        face(floatArrayOf(0f, 0f, -1f), p100, p000, p110, p010)
        face(floatArrayOf(1f, 0f, 0f), p101, p100, p111, p110)
        face(floatArrayOf(-1f, 0f, 0f), p000, p001, p010, p011)
        face(floatArrayOf(0f, 1f, 0f), p011, p111, p010, p110)
        face(floatArrayOf(0f, -1f, 0f), p000, p100, p001, p101)
        return vertices.toFloatArray()
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vertex = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        return GLES20.glCreateProgram().also { programId ->
            GLES20.glAttachShader(programId, vertex)
            GLES20.glAttachShader(programId, fragment)
            GLES20.glLinkProgram(programId)
            val status = IntArray(1)
            GLES20.glGetProgramiv(programId, GLES20.GL_LINK_STATUS, status, 0)
            check(status[0] == GLES20.GL_TRUE) { "3D world shader link failed: ${GLES20.glGetProgramInfoLog(programId)}" }
            GLES20.glDeleteShader(vertex)
            GLES20.glDeleteShader(fragment)
        }
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE) { "3D world shader compilation failed: ${GLES20.glGetShaderInfoLog(shader)}" }
        return shader
    }

    companion object {
        private const val TILE_RETRY_DELAY_MS = 30_000L
        private const val CUBE_VERTEX_COUNT = 36
        private const val VERTEX_SHADER = """
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec2 aUv;
            uniform mat4 uMvp;
            varying vec2 vUv;
            varying float vLight;
            void main() {
                gl_Position = uMvp * vec4(aPosition, 1.0);
                vUv = aUv;
                vLight = 0.62 + 0.38 * max(dot(normalize(aNormal), normalize(vec3(-0.35, 0.9, 0.25))), 0.0);
            }
        """
        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexture;
            uniform vec4 uTint;
            uniform int uUseTexture;
            varying vec2 vUv;
            varying float vLight;
            void main() {
                vec4 baseColor = uUseTexture == 1 ? texture2D(uTexture, vUv) * uTint : uTint;
                gl_FragColor = vec4(baseColor.rgb * vLight, baseColor.a);
            }
        """
    }
}
