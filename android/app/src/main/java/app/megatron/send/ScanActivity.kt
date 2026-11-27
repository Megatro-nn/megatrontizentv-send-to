package app.megatron.send

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.EnumMap
import java.util.concurrent.Executors

/** QR scanner with pinch-to-zoom, a zoom slider and +/- buttons. Returns the text as EXTRA_TEXT. */
class ScanActivity : AppCompatActivity() {

    companion object { const val EXTRA_TEXT = "text" }

    private lateinit var preview: PreviewView
    private lateinit var slider: SeekBar
    private var camera: Camera? = null
    private var done = false
    private var updatingSlider = false
    private val executor = Executors.newSingleThreadExecutor()
    private val reader = MultiFormatReader().apply {
        val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java)
        hints[DecodeHintType.POSSIBLE_FORMATS] = listOf(BarcodeFormat.QR_CODE)
        hints[DecodeHintType.TRY_HARDER] = true
        setHints(hints)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun btn(s: String, onClick: () -> Unit) = TextView(this).apply {
        text = s; textSize = 24f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        setBackgroundColor(0x66000000)
        layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
        setOnClickListener { onClick() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        preview = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        root.addView(preview, FrameLayout.LayoutParams(-1, -1))

        root.addView(TextView(this).apply {
            text = "Scan the QR code in the TV: Settings, Cast from another device.\nPinch or use the slider to zoom."
            setTextColor(Color.WHITE); textSize = 15f; gravity = Gravity.CENTER
            setBackgroundColor(0x66000000)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        slider = SeekBar(this).apply {
            max = 100
            progress = 20
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) camera?.cameraControl?.setLinearZoom(p / 100f)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        fun step(d: Int) {
            val p = (slider.progress + d).coerceIn(0, 100)
            slider.progress = p
            camera?.cameraControl?.setLinearZoom(p / 100f)
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0x66000000)
            setPadding(dp(12), dp(12), dp(12), dp(24))
            addView(btn("\u2212") { step(-10) })
            addView(slider, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8); marginEnd = dp(8) })
            addView(btn("+") { step(10) })
        }
        root.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        setContentView(root)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 7)
        }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) startCamera()
        else { AppLog.add(this, "scan: camera permission denied"); finish() }
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val pv = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { img ->
                    try {
                        if (!done) {
                            val plane = img.planes[0]
                            val buf = plane.buffer
                            val data = ByteArray(buf.remaining())
                            buf.get(data)
                            val src = PlanarYUVLuminanceSource(data, plane.rowStride, img.height, 0, 0, img.width, img.height, false)
                            val result = try { reader.decodeWithState(BinaryBitmap(HybridBinarizer(src))) } catch (e: Exception) { null }
                            if (result != null) {
                                done = true
                                runOnUiThread {
                                    AppLog.add(this, "scan: QR read")
                                    setResult(RESULT_OK, Intent().putExtra(EXTRA_TEXT, result.text))
                                    finish()
                                }
                            }
                        }
                    } finally {
                        reader.reset()
                        img.close()
                    }
                }
                provider.unbindAll()
                val cam = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, pv, analysis)
                camera = cam
                cam.cameraControl.setLinearZoom(0.2f)
                cam.cameraInfo.zoomState.observe(this) { z ->
                    updatingSlider = true
                    slider.progress = (z.linearZoom * 100).toInt()
                    updatingSlider = false
                }
                AppLog.add(this, "scan: camera started")
            } catch (e: Exception) {
                AppLog.add(this, "scan: camera error " + (e.message ?: e.javaClass.simpleName))
                finish()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
    }
}
