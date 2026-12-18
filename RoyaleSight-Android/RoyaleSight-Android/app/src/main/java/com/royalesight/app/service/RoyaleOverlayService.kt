package com.royalesight.app.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.royalesight.app.data.CardCatalog
import com.royalesight.app.data.FrameAnalysisDto
import com.royalesight.app.data.TrackedCard
import com.royalesight.app.gemini.GeminiDeckClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.abs

class RoyaleOverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val geminiClient = GeminiDeckClient()

    private lateinit var windowManager: WindowManager
    private var overlayView: LinearLayout? = null
    private var headerTitleView: TextView? = null
    private var headerMetaView: TextView? = null
    private var tipTextView: TextView? = null
    private var cardGrid: GridLayout? = null
    private var bodyContainer: LinearLayout? = null
    private var collapsed = false

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var scanJob: Job? = null

    private var scanIntervalMs: Long = 4000L
    private var autoResetOnBattleStart: Boolean = true
    private var prevScreenState: String = "other"
    private var prevLumaSample: IntArray? = null

    private val confirmedCards = mutableListOf<TrackedCard>()
    private var predictedCards = listOf<TrackedCard>()
    private var currentArchetype: String = "Ожидание боя..."
    private var currentTip: String = "Начните бой в Clash Royale — колода определится автоматически."

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        scanIntervalMs = (intent?.getIntExtra(EXTRA_INTERVAL_SEC, 4) ?: 4) * 1000L
        autoResetOnBattleStart = intent?.getBooleanExtra(EXTRA_AUTO_RESET, true) ?: true

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        attachOverlayWindow()
        startProjection(resultCode, resultData)
        _isRunning.value = true
        return START_STICKY
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = manager.getMediaProjection(resultCode, data) ?: run {
            stopSelf()
            return
        }
        mediaProjection = projection

        val metrics = resources.displayMetrics
        val captureW = 540
        val captureH = (captureW.toFloat() * metrics.heightPixels / metrics.widthPixels)
            .toInt()
            .coerceIn(720, 1200)

        imageReader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 2)
        virtualDisplay = projection.createVirtualDisplay(
            "RoyaleSightCapture",
            captureW,
            captureH,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface,
            null,
            null
        )

        scanJob?.cancel()
        scanJob = scope.launch {
            delay(900L)
            while (isActive) {
                captureAndAnalyze()
                delay(scanIntervalMs)
            }
        }
    }

    private suspend fun captureAndAnalyze() {
        val bitmap = withContext(Dispatchers.Default) { acquireLatestBitmap() } ?: return
        try {
            if (!hasSignificantMotion(bitmap)) return

            val jpegBase64 = withContext(Dispatchers.Default) {
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            }

            val knownNames = confirmedCards.map { it.card.nameEn }
            val result = geminiClient.analyzeFrame(jpegBase64, knownNames)
            result.onSuccess { analysis ->
                applyAnalysis(analysis)
            }.onFailure { err ->
                tipTextView?.text = err.message ?: "Ошибка Gemini API"
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun acquireLatestBitmap(): Bitmap? {
        val image = imageReader?.acquireLatestImage() ?: return null
        return try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width

            val rawBitmap = Bitmap.createBitmap(
                image.width + rowPadding / pixelStride,
                image.height,
                Bitmap.Config.ARGB_8888
            )
            rawBitmap.copyPixelsFromBuffer(buffer)
            val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height)
            if (cropped != rawBitmap) rawBitmap.recycle()
            cropped
        } finally {
            image.close()
        }
    }

    private fun hasSignificantMotion(bitmap: Bitmap): Boolean {
        val scaled = Bitmap.createScaledBitmap(bitmap, 24, 40, false)
        val pixels = IntArray(24 * 40)
        scaled.getPixels(pixels, 0, 24, 0, 0, 24, 40)
        scaled.recycle()

        val luma = IntArray(pixels.size) { i ->
            val p = pixels[i]
            (((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF)) / 3
        }

        val prev = prevLumaSample
        prevLumaSample = luma
        if (prev == null || prev.size != luma.size) return true

        var changed = 0
        for (i in luma.indices) {
            if (abs(luma[i] - prev[i]) > 14) changed++
        }
        return (changed.toFloat() / luma.size) >= 0.035f
    }

    private fun applyAnalysis(dto: FrameAnalysisDto) {
        val enteringBattle = (dto.screenState == "battle_start" || dto.screenState == "in_battle") &&
            (prevScreenState == "menu" || prevScreenState == "matchmaking" || prevScreenState == "battle_end")

        if (autoResetOnBattleStart && (enteringBattle || (dto.screenState == "battle_start" && prevScreenState != "battle_start"))) {
            confirmedCards.clear()
            predictedCards = emptyList()
        }
        prevScreenState = dto.screenState

        for (seen in dto.opponentCardsSeen) {
            if (seen.confidence < 0.45) continue
            val resolved = CardCatalog.resolve(seen.nameEn, seen.nameRu)
            val idx = confirmedCards.indexOfFirst { it.card.id == resolved.id }
            if (idx >= 0) {
                confirmedCards[idx] = confirmedCards[idx].copy(
                    isEvolution = confirmedCards[idx].isEvolution || seen.isEvolution
                )
            } else if (confirmedCards.size < 8) {
                confirmedCards.add(
                    TrackedCard(card = resolved, confirmed = true, isEvolution = seen.isEvolution)
                )
            }
        }

        val confirmedIds = confirmedCards.map { it.card.id }.toSet()
        predictedCards = dto.predictedRemainingCards
            .map {
                TrackedCard(
                    card = CardCatalog.resolve(it.nameEn, it.nameRu),
                    confirmed = false,
                    probability = it.probability.coerceIn(15, 99)
                )
            }
            .filter { it.card.id !in confirmedIds }

        if (dto.predictedArchetype.isNotBlank()) {
            currentArchetype = dto.predictedArchetype
        } else if (dto.screenState == "in_battle" || dto.screenState == "battle_start") {
            currentArchetype = "Идёт бой"
        }

        if (dto.tacticalTip.isNotBlank()) {
            currentTip = dto.tacticalTip
        }

        renderOverlayHud(dto.opponentName, dto.timeRemaining)
    }

    private fun attachOverlayWindow() {
        if (overlayView != null) return

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E80E1525"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#334155"))
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        headerTitleView = TextView(this).apply {
            text = currentArchetype
            setTextColor(Color.parseColor("#F8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            paint.isFakeBoldText = true
        }

        headerMetaView = TextView(this).apply {
            text = "0/8 карт · — эл."
            setTextColor(Color.parseColor("#C084FC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        }

        titleColumn.addView(headerTitleView)
        titleColumn.addView(headerMetaView)

        val collapseBtn = TextView(this).apply {
            text = "—"
            setTextColor(Color.parseColor("#F59E0B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(10), dp(4), dp(6), dp(4))
            setOnClickListener {
                collapsed = !collapsed
                bodyContainer?.visibility = if (collapsed) View.GONE else View.VISIBLE
                text = if (collapsed) "+" else "—"
            }
        }

        val resetBtn = TextView(this).apply {
            text = "↻"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(6), dp(4), dp(6), dp(4))
            setOnClickListener {
                confirmedCards.clear()
                predictedCards = emptyList()
                currentArchetype = "Новый бой"
                renderOverlayHud("", "")
            }
        }

        headerRow.addView(titleColumn)
        headerRow.addView(resetBtn)
        headerRow.addView(collapseBtn)

        bodyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, 0)
        }

        cardGrid = GridLayout(this).apply {
            columnCount = 4
            rowCount = 2
        }

        tipTextView = TextView(this).apply {
            text = currentTip
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setPadding(0, dp(6), 0, 0)
            maxLines = 2
        }

        bodyContainer?.addView(cardGrid)
        bodyContainer?.addView(tipTextView)

        container.addView(headerRow)
        container.addView(bodyContainer)

        val params = WindowManager.LayoutParams(
            dp(320),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(72)
        }

        // Enable dragging overlay anywhere on top of Clash Royale
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        headerRow.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - touchX).toInt()
                    params.y = initialY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(container, params)
                    true
                }
                else -> false
            }
        }

        overlayView = container
        windowManager.addView(container, params)
        renderOverlayHud("", "")
    }

    private fun renderOverlayHud(opponentName: String, timeRemaining: String) {
        val slots = (confirmedCards + predictedCards).take(8)
        val avg = CardCatalog.averageElixir(slots)

        val titlePrefix = if (opponentName.isNotBlank()) "$opponentName · " else ""
        headerTitleView?.text = "$titlePrefix$currentArchetype"
        val timePart = if (timeRemaining.isNotBlank()) " · $timeRemaining" else ""
        headerMetaView?.text = "${confirmedCards.size}/8 карт · ${if (avg > 0) avg else "—"} эл.$timePart"
        tipTextView?.text = currentTip

        val grid = cardGrid ?: return
        grid.removeAllViews()

        for (i in 0 until 8) {
            val slot = slots.getOrNull(i)
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(5), dp(4), dp(5), dp(4))
                background = GradientDrawable().apply {
                    setColor(
                        if (slot?.confirmed == true) Color.parseColor("#1B2740")
                        else Color.parseColor("#111827")
                    )
                    cornerRadius = dp(6).toFloat()
                    setStroke(
                        dp(1),
                        if (slot?.confirmed == true) Color.parseColor("#10B981")
                        else Color.parseColor("#334155")
                    )
                }
                layoutParams = GridLayout.LayoutParams().apply {
                    width = dp(71)
                    height = dp(40)
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                }
            }

            val topLine = TextView(this).apply {
                text = if (slot != null) {
                    val mark = if (slot.confirmed) {
                        if (slot.isEvolution) "ЭВО" else "OK"
                    } else "${slot.probability}%"
                    "${slot.card.elixir}  $mark"
                } else "?"
                setTextColor(
                    if (slot?.confirmed == true) Color.parseColor("#C084FC")
                    else Color.parseColor("#64748B")
                )
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                paint.isFakeBoldText = true
            }

            val nameLine = TextView(this).apply {
                text = slot?.card?.shortRu ?: "Скрыта"
                setTextColor(
                    if (slot?.confirmed == true) Color.parseColor("#F8FAFC")
                    else Color.parseColor("#94A3B8")
                )
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                maxLines = 1
            }

            cell.addView(topLine)
            cell.addView(nameLine)
            grid.addView(cell)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "RoyaleSight Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("RoyaleSight активен поверх Clash Royale")
            .setContentText("Автоопределение колоды соперника через Gemini Vision")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    override fun onDestroy() {
        _isRunning.value = false
        scanJob?.cancel()
        scope.cancel()
        virtualDisplay?.release()
        imageReader?.close()
        mediaProjection?.stop()
        overlayView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        overlayView = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.royalesight.app.START_OVERLAY"
        const val ACTION_STOP = "com.royalesight.app.STOP_OVERLAY"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_INTERVAL_SEC = "interval_sec"
        const val EXTRA_AUTO_RESET = "auto_reset"

        private const val CHANNEL_ID = "royalesight_overlay_channel"
        private const val NOTIFICATION_ID = 1042

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning
    }
}
