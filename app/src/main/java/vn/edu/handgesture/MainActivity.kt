package vn.edu.handgesture

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.Typeface
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val analyzerExecutor = Executors.newSingleThreadExecutor()
    private lateinit var cameraPreview: PreviewView
    private lateinit var status: TextView
    private lateinit var detail: TextView
    private lateinit var pointsView: HandPointsView
    private lateinit var pointsSwitch: Switch
    private lateinit var permissionButton: Button
    private var analysis: ImageAnalysis? = null
    private var startingCamera = false

    // Only accessed on analyzerExecutor.
    private var recognizer: GestureRecognizer? = null
    private var lastTimestamp = -1L

    private val requestCamera = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { allowed ->
        if (allowed) {
            startCamera()
        } else {
            renderStatus("Camera chưa được cấp quyền", "Bạn có thể bật quyền Camera trong Cài đặt.")
            permissionButton.visibility = View.VISIBLE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        buildInterface(savedInstanceState?.getBoolean("showPoints", true) ?: true)

        if (hasCameraPermission()) {
            startCamera()
        } else {
            renderStatus("Bật camera để bắt đầu", "Ứng dụng dùng camera để nhận diện tư thế tay.")
            permissionButton.visibility = View.VISIBLE
        }
    }

    override fun onResume() {
        super.onResume()
        if (hasCameraPermission() && analysis == null) startCamera()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("showPoints", pointsSwitch.isChecked)
        super.onSaveInstanceState(outState)
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    private fun startCamera() {
        if (!hasCameraPermission() || startingCamera || analysis != null) return
        startingCamera = true
        permissionButton.visibility = View.GONE
        renderStatus("Đang mở camera", "Hướng lòng bàn tay về phía camera.")
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (isDestroyed) return@addListener
            var pendingAnalysis: ImageAnalysis? = null
            try {
                val provider = future.get()
                val useFront = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                val selector = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA
                    else CameraSelector.DEFAULT_BACK_CAMERA
                val rotation = cameraPreview.display?.rotation ?: windowManager.defaultDisplay.rotation
                val preview = Preview.Builder()
                    .setTargetRotation(rotation)
                    .build()
                preview.setSurfaceProvider(cameraPreview.surfaceProvider)

                val resolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(
                        Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    ))
                    .build()
                val analyzer = ImageAnalysis.Builder()
                    .setResolutionSelector(resolution)
                    .setTargetRotation(rotation)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                pendingAnalysis = analyzer
                analyzer.setAnalyzer(analyzerExecutor) { image -> analyze(image, useFront) }
                provider.bindToLifecycle(this, selector, preview, analyzer)
                analysis = analyzer
            } catch (error: Exception) {
                pendingAnalysis?.clearAnalyzer()
                Log.e(TAG, "Cannot start CameraX", error)
                renderStatus("Không mở được camera", "Kiểm tra quyền hoặc kết nối camera rồi thử lại.")
                permissionButton.visibility = View.VISIBLE
            } finally {
                startingCamera = false
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyze(image: ImageProxy, mirror: Boolean) {
        try {
            val model = recognizer ?: createRecognizer().also { recognizer = it }
            val bitmap = image.toBitmap()
            try {
                val transform = Matrix().apply {
                    postRotate(image.imageInfo.rotationDegrees.toFloat())
                    if (mirror) postScale(-1f, 1f)
                }
                val upright = Bitmap.createBitmap(
                    bitmap, 0, 0, bitmap.width, bitmap.height, transform, true
                )
                try {
                    val timestamp = maxOf(SystemClock.uptimeMillis(), lastTimestamp + 1)
                    lastTimestamp = timestamp
                    val input = BitmapImageBuilder(upright).build()
                    try {
                        val result = model.recognizeForVideo(input, timestamp)
                        val landmarks = result.landmarks().firstOrNull().orEmpty().map {
                            PointF(it.x() * upright.width, it.y() * upright.height)
                        }
                        val prediction = result.gestures().firstOrNull()?.maxByOrNull { it.score() }
                        val score = prediction?.score() ?: 0f
                        val gesture = prediction?.let { Gesture.fromPrediction(it.categoryName(), score) }
                        showResult(landmarks, gesture, score)
                    } finally {
                        input.close()
                    }
                } finally {
                    if (upright !== bitmap) upright.recycle()
                }
            } finally {
                bitmap.recycle()
            }
        } catch (error: Exception) {
            Log.e(TAG, "Cannot analyze camera frame", error)
            runOnUiThread {
                if (!isDestroyed) {
                    analysis?.clearAnalyzer()
                    renderStatus(
                        "Không phân tích được hình ảnh",
                        "Mở lại ứng dụng hoặc xem lỗi HandGesture trong Logcat."
                    )
                }
            }
        } finally {
            image.close()
        }
    }

    private fun createRecognizer(): GestureRecognizer {
        val base = BaseOptions.builder().setModelAssetPath("gesture_recognizer.task").build()
        val options = GestureRecognizer.GestureRecognizerOptions.builder()
            .setBaseOptions(base)
            .setNumHands(1)
            .setRunningMode(RunningMode.VIDEO)
            .build()
        return GestureRecognizer.createFromOptions(this, options)
    }

    private fun showResult(points: List<PointF>, gesture: Gesture?, score: Float) {
        runOnUiThread {
            if (isDestroyed || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                return@runOnUiThread
            }
            when {
                points.isEmpty() -> renderStatus(
                    "Chưa thấy bàn tay", "Đưa một bàn tay vào khung hình."
                )
                gesture == null -> renderStatus(
                    "Chưa nhận diện được", "Thử một trong bốn tư thế ở phía dưới.", points
                )
                else -> renderStatus(
                    gesture.vietnamese, "Độ tin cậy ${(score * 100).roundToInt()}%", points
                )
            }
        }
    }

    private fun renderStatus(title: String, description: String, points: List<PointF> = emptyList()) {
        if (status.text.toString() != title) status.text = title
        if (detail.text.toString() != description) detail.text = description
        pointsView.show(points)
    }

    private fun buildInterface(showPoints: Boolean) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F4EE.toInt())
        }
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(safe.left + dp(18), safe.top + dp(12),
                safe.right + dp(18), safe.bottom + dp(12))
            insets
        }
        ViewCompat.requestApplyInsets(root)

        root.addView(label("Cử chỉ bàn tay", 26f, INK, true))
        root.addView(label("Nhận diện trực tiếp trên điện thoại", 14f, MUTED))

        val cameraCard = FrameLayout(this).apply {
            background = surface(0xFF142820.toInt(), 18)
            clipToOutline = true
        }
        val cameraParams = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(14)
            bottomMargin = dp(12)
        }
        root.addView(cameraCard, cameraParams)
        cameraPreview = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            contentDescription = "Hình ảnh trực tiếp từ camera"
        }
        cameraCard.addView(cameraPreview, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        permissionButton = Button(this).apply {
            text = "Bật camera"
            isAllCaps = false
            visibility = View.GONE
            backgroundTintList = ColorStateList.valueOf(0xFFCDEDD9.toInt())
            setOnClickListener {
                if (hasCameraPermission()) startCamera()
                else requestCamera.launch(Manifest.permission.CAMERA)
            }
        }
        cameraCard.addView(permissionButton, FrameLayout.LayoutParams(
            WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER
        ))

        val result = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(106)
            setPadding(dp(14), dp(8), dp(12), dp(8))
            background = surface(0xFFE1EEE2.toInt(), 16)
        }
        val wording = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        status = label("", 21f, INK, true)
        detail = label("", 13f, MUTED).apply { setPadding(0, dp(4), 0, 0) }
        wording.addView(label("Kết quả", 12f, MUTED, true))
        wording.addView(status)
        wording.addView(detail)
        result.addView(wording, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        pointsView = HandPointsView(this).apply {
            contentDescription = "Sơ đồ các điểm đặc trưng trên bàn tay"
        }
        result.addView(pointsView, LinearLayout.LayoutParams(dp(90), dp(90)))
        root.addView(result, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        pointsSwitch = Switch(this).apply {
            text = "Hiện sơ đồ bàn tay"
            setTextColor(INK)
            isChecked = showPoints
            setOnCheckedChangeListener { _, checked ->
                pointsView.visibility = if (checked) View.VISIBLE else View.INVISIBLE
            }
        }
        pointsView.visibility = if (showPoints) View.VISIBLE else View.INVISIBLE
        root.addView(pointsSwitch, LinearLayout.LayoutParams(MATCH_PARENT, dp(46)))
        root.addView(label(Gesture.entries.joinToString("  /  ") { it.vietnamese }, 12f, MUTED))
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun surface(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    override fun onDestroy() {
        analysis?.clearAnalyzer()
        analyzerExecutor.execute {
            recognizer?.close()
            recognizer = null
        }
        analyzerExecutor.shutdown()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "HandGesture"
        val INK = Color.rgb(19, 51, 41)
        val MUTED = Color.rgb(69, 89, 81)
    }
}
