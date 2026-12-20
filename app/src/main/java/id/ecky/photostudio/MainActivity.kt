Kotlin

package id.ecky.photostudio

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {

    private lateinit var root: LinearLayout
    private lateinit var previewView: PreviewView
    private lateinit var imageCapture: ImageCapture
    private lateinit var cameraExecutor: ExecutorService

    private var camera: Camera? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var flashEnabled = false
    private var gridEnabled = true
    private var focusLocked = false
    private var lastFocusPoint: MeteringPoint? = null
    private var photoCount = 0
    private var timerSeconds = 0
    private var selectedRatio = "4:3"
    private var highQuality = true

    private var originalBitmap: Bitmap? = null
    private var editedBitmap: Bitmap? = null
    private var rotation = 0f
    private var brightness = 0f
    private var contrast = 1f
    private var saturation = 1f
    private var filter = "Original"

    private val undoStack = ArrayList<Bitmap>()
    private val redoStack = ArrayList<Bitmap>()

    private val handler = Handler(Looper.getMainLooper())

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (it) startCamera()
            else toast("Izin kamera diperlukan")
        }

    private val galleryLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) {
            if (it != null) openPhoto(it)
        }

    private val videoLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) {
            if (it != null) openVideo(it)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cameraExecutor = Executors.newSingleThreadExecutor()
        showHome()
    }

    private fun makeRoot() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 12, 12, 12)
            setBackgroundColor(Color.rgb(20, 20, 24))
        }
        setContentView(root)
    }

    private fun button(
        text: String,
        action: () -> Unit
    ): Button {
        return Button(this).apply {
            this.text = text
            setOnClickListener { action() }
        }
    }

    private fun addButton(text: String, action: () -> Unit) {
        root.addView(
            button(text, action),
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
    }

    private fun addTitle(text: String) {
        root.addView(TextView(this).apply {
            this.text = text
            textSize = 23f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(8, 16, 8, 16)
        })
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun showHome() {
        makeRoot()
        addTitle("LVC PHOTO STUDIO")

        addButton("BUKA KAMERA") {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                showCamera()
            } else {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }

        addButton("PILIH FOTO DARI GALERI") {
            galleryLauncher.launch("image/*")
        }

        addButton("BUKA VIDEO") {
            videoLauncher.launch("video/*")
        }

        addButton("TENTANG APLIKASI") {
            toast("LVC PHOTO STUDIO")
        }
    }

    private fun showCamera() {
        makeRoot()
        addTitle("KAMERA LVC")

        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }

        val previewContainer = FrameLayout(this)
        previewContainer.addView(
            previewView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0
            ).apply {
                height = resources.displayMetrics.heightPixels * 55 / 100
            }
        )

        val grid = GridOverlay(this)
        grid.visibility = if (gridEnabled) View.VISIBLE else View.GONE
        previewContainer.addView(
            grid,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                resources.displayMetrics.heightPixels * 55 / 100
            )
        )

        root.addView(previewContainer)

        previewView.setOnTouchListener { _, event ->
            if (event.action == android.view.MotionEvent.ACTION_UP) {
                focusAt(event.x, event.y)
            }
            true
        }

        addButton("AMBIL FOTO") { takePhoto() }

        addButton("KAMERA DEPAN / BELAKANG") {
            lensFacing =
                if (lensFacing == CameraSelector.LENS_FACING_BACK)
                    CameraSelector.LENS_FACING_FRONT
                else
                    CameraSelector.LENS_FACING_BACK
            startCamera()
        }

        addButton("FLASH ON / OFF") {
            flashEnabled = !flashEnabled
            camera?.cameraControl?.enableTorch(flashEnabled)
            toast(if (flashEnabled) "Flash aktif" else "Flash mati")
        }

        addButton("GRID 3 x 3 ON / OFF") {
            gridEnabled = !gridEnabled
            grid.visibility = if (gridEnabled) View.VISIBLE else View.GONE
        }

        addButton("KUNCI / BUKA FOKUS") {
            toggleFocusLock()
        }

        addButton("TIMER: $timerSeconds DETIK") {
            timerSeconds = when (timerSeconds) {
                0 -> 3
                3 -> 10
                else -> 0
            }
            toast("Timer $timerSeconds detik")
        }

        addButton("RASIO: $selectedRatio") {
            selectedRatio = when (selectedRatio) {
                "4:3" -> "16:9"
                "16:9" -> "1:1"
                else -> "4:3"
            }
            toast("Rasio $selectedRatio")
            startCamera()
        }

        addButton("KUALITAS: ${if (highQuality) "TINGGI" else "CEPAT"}") {
            highQuality = !highQuality
            startCamera()
        }

        addButton("ZOOM -") {
            val current = camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: 1f
            camera?.cameraControl?.setZoomRatio((current - 0.2f).coerceAtLeast(1f))
        }

        addButton("ZOOM +") {
            val current = camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: 1f
            val max = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 4f
            camera?.cameraControl?.setZoomRatio((current + 0.2f).coerceAtMost(max))
        }

        addButton("GALERI") {
            galleryLauncher.launch("image/*")
        }

        addButton("KEMBALI") {
            showHome()
        }

        startCamera()
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)

        future.addListener({
            try {
                cameraProvider = future.get()

                val provider = cameraProvider ?: return@addListener

                val selector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                val captureBuilder = ImageCapture.Builder()
                    .setCaptureMode(
                        if (highQuality)
                            ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                        else
                            ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                    )

                if (selectedRatio == "16:9") {
                    captureBuilder.setTargetAspectRatio(
                        AspectRatio.RATIO_16_9
                    )
                } else {
                    captureBuilder.setTargetAspectRatio(
                        AspectRatio.RATIO_4_3
                    )
                }

                imageCapture = captureBuilder.build()
                imageCapture.flashMode =
                    if (flashEnabled) ImageCapture.FLASH_MODE_ON
                    else ImageCapture.FLASH_MODE_OFF

                provider.unbindAll()

                camera = provider.bindToLifecycle(
                    this,
                    selector,
                    preview,
                    imageCapture
                )

                camera?.cameraControl?.enableTorch(flashEnabled)

            } catch (e: Exception) {
                toast("Kamera gagal dibuka: ${e.message}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun focusAt(x: Float, y: Float) {
        val factory = previewView.meteringPointFactory
        val point = factory.createPoint(x, y)
        lastFocusPoint = point

        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or
                    FocusMeteringAction.FLAG_AE or
                    FocusMeteringAction.FLAG_AWB
        ).build()

        camera?.cameraControl?.startFocusAndMetering(action)
    }

    private fun toggleFocusLock() {
        val control = camera?.cameraControl ?: return

        if (focusLocked) {
            control.cancelFocusAndMetering()
            focusLocked = false
            toast("Fokus dibuka")
        } else {
            val point = lastFocusPoint
                ?: previewView.meteringPointFactory.createPoint(
                    previewView.width / 2f,
                    previewView.height / 2f
                )

            val action = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or
                        FocusMeteringAction.FLAG_AE or
                        FocusMeteringAction.FLAG_AWB
            ).disableAutoCancel().build()

            control.startFocusAndMetering(action)
            focusLocked = true
            toast("Fokus dan metering dikunci")
        }
    }

    private fun takePhoto() {
        if (!::imageCapture.isInitialized) return

        if (timerSeconds > 0) {
            val seconds = timerSeconds
            toast("Foto dalam $seconds detik")
            handler.postDelayed({ captureNow() }, seconds * 1000L)
        } else {
            captureNow()
        }
    }

    private fun captureNow() {
        val values = ContentValues().apply {
            put(
                MediaStore.MediaColumns.DISPLAY_NAME,
                "LVC_${System.currentTimeMillis()}.jpg"
            )
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/LVC"
                )
            }
        }

        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ).build()

        imageCapture.takePicture(
            outputOptions,
            cameraExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(
                    output: ImageCapture.OutputFileResults
                ) {
                    runOnUiThread {
                        photoCount++
                        toast("Foto tersimpan. Jumlah sesi: $photoCount")

                        output.savedUri?.let { openPhoto(it) }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    runOnUiThread {
                        toast("Gagal mengambil foto: ${exception.message}")
                    }
                }
            }
        )
    }

    private fun openPhoto(uri: Uri) {
        try {
            val bitmap = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: return

            originalBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, true)
            editedBitmap = originalBitmap?.copy(Bitmap.Config.ARGB_8888, true)

            rotation = 0f
            brightness = 0f
            contrast = 1f
            saturation = 1f
            filter = "Original"

            undoStack.clear()
            redoStack.clear()

            showEditor()
        } catch (e: Exception) {
            toast("Foto tidak bisa dibuka")
        }
    }

    private fun openVideo(uri: Uri) {
        makeRoot()
        addTitle("PEMUTAR VIDEO")

        val videoView = VideoView(this)
        root.addView(
            videoView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        videoView.setVideoURI(uri)
        videoView.setOnPreparedListener {
            videoView.start()
        }

        addButton("PUTAR / JEDA") {
            if (videoView.isPlaying) videoView.pause()
            else videoView.start()
        }

        addButton("KEMBALI") {
            showHome()
        }
    }

    private fun showEditor() {
        makeRoot()
        addTitle("EDITOR FOTO")

        val image = ImageView(this).apply {
            setImageBitmap(editedBitmap)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        root.addView(
            image,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        addButton("PUTAR 90 DERAJAT") {
            saveUndo()
            rotation += 90f
            updatePhoto(image)
        }

        addButton("CROP RASIO ${selectedRatio}") {
            saveUndo()
            cropPhoto()
            updatePhoto(image)
        }

        addButton("FILTER: $filter") {
            saveUndo()
            filter = when (filter) {
                "Original" -> "Vintage"
                "Vintage" -> "B&W"
                "B&W" -> "Sepia"
                "Sepia" -> "Cool"
                "Cool" -> "Warm"
                "Warm" -> "Cinematic"
                else -> "Original"
            }
            updatePhoto(image)
        }

        addButton("BRIGHTNESS +") {
            saveUndo()
            brightness = (brightness + 0.1f).coerceAtMost(1f)
            updatePhoto(image)
        }

        addButton("BRIGHTNESS -") {
            saveUndo()
            brightness = (brightness - 0.1f).coerceAtLeast(-1f)
            updatePhoto(image)
        }

        addButton("CONTRAST +") {
            saveUndo()
            contrast = (contrast + 0.1f).coerceAtMost(2f)
            updatePhoto(image)
        }

        addButton("SATURATION +") {
            saveUndo()
            saturation = (saturation + 0.1f).coerceAtMost(2f)
            updatePhoto(image)
        }

        addButton("TAMBAH TEKS") {
            val input = EditText(this)
            input.hint = "Masukkan teks"

            AlertDialog.Builder(this)
                .setTitle("Teks foto")
                .setView(input)
                .setPositiveButton("Tambah") { _, _ ->
                    val text = input.text.toString()
                    if (text.isNotBlank()) {
                        saveUndo()
                        addText(text)
                        updatePhoto(image)
                    }
                }
                .setNegativeButton("Batal", null)
                .show()
        }

        addButton("BLUR / PIXELASI") {
            saveUndo()
            pixelate()
            updatePhoto(image)
        }

        addButton("UNDO") {
            undo()
            updatePhoto(image)
        }

        addButton("REDO") {
            redo()
            updatePhoto(image)
        }

        addButton("SIMPAN FOTO") {
            savePhoto()
        }

        addButton("KEMBALI KE BERANDA") {
            showHome()
        }
    }

    private fun saveUndo() {
        editedBitmap?.let {
            undoStack.add(it.copy(Bitmap.Config.ARGB_8888, true))
            if (undoStack.size > 20) undoStack.removeAt(0)
            redoStack.clear()
        }
    }

    private fun undo() {
        if (undoStack.isEmpty()) return
        editedBitmap?.let {
            redoStack.add(it.copy(Bitmap.Config.ARGB_8888, true))
        }
        editedBitmap = undoStack.removeAt(undoStack.lastIndex)
    }

    private fun redo() {
        if (redoStack.isEmpty()) return
        editedBitmap?.let {
            undoStack.add(it.copy(Bitmap.Config.ARGB_8888, true))
        }
        editedBitmap = redoStack.removeAt(redoStack.lastIndex)
    }

    private fun renderPhoto(): Bitmap? {
        val source = editedBitmap ?: originalBitmap ?: return null

        val matrix = Matrix().apply {
            postRotate(rotation)
        }

        val rotated = Bitmap.createBitmap(
            source,
            0,
            0,
            source.width,
            source.height,
            matrix,
            true
        )

        val result = Bitmap.createBitmap(
            rotated.width,
            rotated.height,
            Bitmap.Config.ARGB_8888
        )

        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val colorMatrix = ColorMatrix().apply {
            setSaturation(saturation)

            val values = floatArrayOf(
                contrast, 0f, 0f, 0f, brightness * 255,
                0f, contrast, 0f, 0f, brightness * 255,
                0f, 0f, contrast, 0f, brightness * 255,
                0f, 0f, 0f, 1f, 0f
            )
            postConcat(ColorMatrix(values))

            when (filter) {
                "B&W" -> setSaturation(0f)
                "Sepia" -> set(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                "Vintage" -> set(
                    floatArrayOf(
                        0.9f, 0.3f, 0.1f, 0f, 10f,
                        0.2f, 0.8f, 0.1f, 0f, 5f,
                        0.1f, 0.2f, 0.7f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                "Cool" -> set(
                    floatArrayOf(
                        0.9f, 0f, 0f, 0f, 0f,
                        0f, 1f, 0f, 0f, 0f,
                        0f, 0f, 1.2f, 0f, 10f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                "Warm" -> set(
                    floatArrayOf(
                        1.2f, 0f, 0f, 0f, 10f,
                        0f, 1f, 0f, 0f, 0f,
                        0f, 0f, 0.8f, 0f, 0f,
                        Kotlin

package id.ecky.photostudio

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {

    private lateinit var root: LinearLayout
    private lateinit var previewView: PreviewView
    private lateinit var imageCapture: ImageCapture
    private lateinit var cameraExecutor: ExecutorService

    private var camera: Camera? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var flashEnabled = false
    private var gridEnabled = true
    private var focusLocked = false
    private var lastFocusPoint: MeteringPoint? = null
    private var photoCount = 0
    private var timerSeconds = 0
    private var selectedRatio = "4:3"
    private var highQuality = true

    private var originalBitmap: Bitmap? = null
    private var editedBitmap: Bitmap? = null
    private var rotation = 0f
    private var brightness = 0f
    private var contrast = 1f
    private var saturation = 1f
    private var filter = "Original"

    private val undoStack = ArrayList<Bitmap>()
    private val redoStack = ArrayList<Bitmap>()

    private val handler = Handler(Looper.getMainLooper())

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (it) startCamera()
            else toast("Izin kamera diperlukan")
        }

    private val galleryLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) {
            if (it != null) openPhoto(it)
        }

    private val videoLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) {
            if (it != null) openVideo(it)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cameraExecutor = Executors.newSingleThreadExecutor()
        showHome()
    }

    private fun makeRoot() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 12, 12, 12)
            setBackgroundColor(Color.rgb(20, 20, 24))
        }
        setContentView(root)
    }

    private fun button(
        text: String,
        action: () -> Unit
    ): Button {
        return Button(this).apply {
            this.text = text
            setOnClickListener { action() }
        }
    }

    private fun addButton(text: String, action: () -> Unit) {
        root.addView(
            button(text, action),
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
    }

    private fun addTitle(text: String) {
        root.addView(TextView(this).apply {
            this.text = text
            textSize = 23f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(8, 16, 8, 16)
        })
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun showHome() {
        makeRoot()
        addTitle("LVC PHOTO STUDIO")

        addButton("BUKA KAMERA") {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                showCamera()
            } else {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }

        addButton("PILIH FOTO DARI GALERI") {
            galleryLauncher.launch("image/*")
        }

        addButton("BUKA VIDEO") {
            videoLauncher.launch("video/*")
        }

        addButton("TENTANG APLIKASI") {
            toast("LVC PHOTO STUDIO")
        }
    }

    private fun showCamera() {
        makeRoot()
        addTitle("KAMERA LVC")

        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }

        val previewContainer = FrameLayout(this)
        previewContainer.addView(
            previewView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0
            ).apply {
                height = resources.displayMetrics.heightPixels * 55 / 100
            }
        )

        val grid = GridOverlay(this)
        grid.visibility = if (gridEnabled) View.VISIBLE else View.GONE
        previewContainer.addView(
            grid,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                resources.displayMetrics.heightPixels * 55 / 100
            )
        )

        root.addView(previewContainer)

        previewView.setOnTouchListener { _, event ->
            if (event.action == android.view.MotionEvent.ACTION_UP) {
                focusAt(event.x, event.y)
            }
            true
        }

        addButton("AMBIL FOTO") { takePhoto() }

        addButton("KAMERA DEPAN / BELAKANG") {
            lensFacing =
                if (lensFacing == CameraSelector.LENS_FACING_BACK)
                    CameraSelector.LENS_FACING_FRONT
                else
                    CameraSelector.LENS_FACING_BACK
            startCamera()
        }

        addButton("FLASH ON / OFF") {
            flashEnabled = !flashEnabled
            camera?.cameraControl?.enableTorch(flashEnabled)
            toast(if (flashEnabled) "Flash aktif" else "Flash mati")
        }

        addButton("GRID 3 x 3 ON / OFF") {
            gridEnabled = !gridEnabled
            grid.visibility = if (gridEnabled) View.VISIBLE else View.GONE
        }

        addButton("KUNCI / BUKA FOKUS") {
            toggleFocusLock()
        }

        addButton("TIMER: $timerSeconds DETIK") {
            timerSeconds = when (timerSeconds) {
                0 -> 3
                3 -> 10
                else -> 0
            }
            toast("Timer $timerSeconds detik")
        }

        addButton("RASIO: $selectedRatio") {
            selectedRatio = when (selectedRatio) {
                "4:3" -> "16:9"
                "16:9" -> "1:1"
                else -> "4:3"
            }
            toast("Rasio $selectedRatio")
            startCamera()
        }

        addButton("KUALITAS: ${if (highQuality) "TINGGI" else "CEPAT"}") {
            highQuality = !highQuality
            startCamera()
        }

        addButton("ZOOM -") {
            val current = camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: 1f
            camera?.cameraControl?.setZoomRatio((current - 0.2f).coerceAtLeast(1f))
        }

        addButton("ZOOM +") {
            val current = camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: 1f
            val max = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 4f
            camera?.cameraControl?.setZoomRatio((current + 0.2f).coerceAtMost(max))
        }

        addButton("GALERI") {
            galleryLauncher.launch("image/*")
        }

        addButton("KEMBALI") {
            showHome()
        }

        startCamera()
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)

        future.addListener({
            try {
                cameraProvider = future.get()

                val provider = cameraProvider ?: return@addListener

                val selector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                val captureBuilder = ImageCapture.Builder()
                    .setCaptureMode(
                        if (highQuality)
                            ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                        else
                            ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                    )

                if (selectedRatio == "16:9") {
                    captureBuilder.setTargetAspectRatio(
                        AspectRatio.RATIO_16_9
                    )
                } else {
                    captureBuilder.setTargetAspectRatio(
                        AspectRatio.RATIO_4_3
                    )
                }

                imageCapture = captureBuilder.build()
                imageCapture.flashMode =
                    if (flashEnabled) ImageCapture.FLASH_MODE_ON
                    else ImageCapture.FLASH_MODE_OFF

                provider.unbindAll()

                camera = provider.bindToLifecycle(
                    this,
                    selector,
                    preview,
                    imageCapture
                )

                camera?.cameraControl?.enableTorch(flashEnabled)

            } catch (e: Exception) {
                toast("Kamera gagal dibuka: ${e.message}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun focusAt(x: Float, y: Float) {
        val factory = previewView.meteringPointFactory
        val point = factory.createPoint(x, y)
        lastFocusPoint = point

        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or
                    FocusMeteringAction.FLAG_AE or
                    FocusMeteringAction.FLAG_AWB
        ).build()

        camera?.cameraControl?.startFocusAndMetering(action)
    }

    private fun toggleFocusLock() {
        val control = camera?.cameraControl ?: return

        if (focusLocked) {
            control.cancelFocusAndMetering()
            focusLocked = false
            toast("Fokus dibuka")
        } else {
            val point = lastFocusPoint
                ?: previewView.meteringPointFactory.createPoint(
                    previewView.width / 2f,
                    previewView.height / 2f
                )

            val action = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or
                        FocusMeteringAction.FLAG_AE or
                        FocusMeteringAction.FLAG_AWB
            ).disableAutoCancel().build()

            control.startFocusAndMetering(action)
            focusLocked = true
            toast("Fokus dan metering dikunci")
        }
    }

    private fun takePhoto() {
        if (!::imageCapture.isInitialized) return

        if (timerSeconds > 0) {
            val seconds = timerSeconds
            toast("Foto dalam $seconds detik")
            handler.postDelayed({ captureNow() }, seconds * 1000L)
        } else {
            captureNow()
        }
    }

    private fun captureNow() {
        val values = ContentValues().apply {
            put(
                MediaStore.MediaColumns.DISPLAY_NAME,
                "LVC_${System.currentTimeMillis()}.jpg"
            )
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/LVC"
                )
            }
        }

        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ).build()

        imageCapture.takePicture(
            outputOptions,
            cameraExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(
                    output: ImageCapture.OutputFileResults
                ) {
                    runOnUiThread {
                        photoCount++
                        toast("Foto tersimpan. Jumlah sesi: $photoCount")

                        output.savedUri?.let { openPhoto(it) }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    runOnUiThread {
                        toast("Gagal mengambil foto: ${exception.message}")
                    }
                }
            }
        )
    }

    private fun openPhoto(uri: Uri) {
        try {
            val bitmap = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: return

            originalBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, true)
            editedBitmap = originalBitmap?.copy(Bitmap.Config.ARGB_8888, true)

            rotation = 0f
            brightness = 0f
            contrast = 1f
            saturation = 1f
            filter = "Original"

            undoStack.clear()
            redoStack.clear()

            showEditor()
        } catch (e: Exception) {
            toast("Foto tidak bisa dibuka")
        }
    }

    private fun openVideo(uri: Uri) {
        makeRoot()
        addTitle("PEMUTAR VIDEO")

        val videoView = VideoView(this)
        root.addView(
            videoView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        videoView.setVideoURI(uri)
        videoView.setOnPreparedListener {
            videoView.start()
        }

        addButton("PUTAR / JEDA") {
            if (videoView.isPlaying) videoView.pause()
            else videoView.start()
        }

        addButton("KEMBALI") {
            showHome()
        }
    }

    private fun showEditor() {
        makeRoot()
        addTitle("EDITOR FOTO")

        val image = ImageView(this).apply {
            setImageBitmap(editedBitmap)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        root.addView(
            image,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        addButton("PUTAR 90 DERAJAT") {
            saveUndo()
            rotation += 90f
            updatePhoto(image)
        }

        addButton("CROP RASIO ${selectedRatio}") {
            saveUndo()
            cropPhoto()
            updatePhoto(image)
        }

        addButton("FILTER: $filter") {
            saveUndo()
            filter = when (filter) {
                "Original" -> "Vintage"
                "Vintage" -> "B&W"
                "B&W" -> "Sepia"
                "Sepia" -> "Cool"
                "Cool" -> "Warm"
                "Warm" -> "Cinematic"
                else -> "Original"
            }
            updatePhoto(image)
        }

        addButton("BRIGHTNESS +") {
            saveUndo()
            brightness = (brightness + 0.1f).coerceAtMost(1f)
            updatePhoto(image)
        }

        addButton("BRIGHTNESS -") {
            saveUndo()
            brightness = (brightness - 0.1f).coerceAtLeast(-1f)
            updatePhoto(image)
        }

        addButton("CONTRAST +") {
            saveUndo()
            contrast = (contrast + 0.1f).coerceAtMost(2f)
            updatePhoto(image)
        }

        addButton("SATURATION +") {
            saveUndo()
            saturation = (saturation + 0.1f).coerceAtMost(2f)
            updatePhoto(image)
        }

        addButton("TAMBAH TEKS") {
            val input = EditText(this)
            input.hint = "Masukkan teks"

            AlertDialog.Builder(this)
                .setTitle("Teks foto")
                .setView(input)
                .setPositiveButton("Tambah") { _, _ ->
                    val text = input.text.toString()
                    if (text.isNotBlank()) {
                        saveUndo()
                        addText(text)
                        updatePhoto(image)
                    }
                }
                .setNegativeButton("Batal", null)
                .show()
        }

        addButton("BLUR / PIXELASI") {
            saveUndo()
            pixelate()
            updatePhoto(image)
        }

        addButton("UNDO") {
            undo()
            updatePhoto(image)
        }

        addButton("REDO") {
            redo()
            updatePhoto(image)
        }

        addButton("SIMPAN FOTO") {
            savePhoto()
        }

        addButton("KEMBALI KE BERANDA") {
            showHome()
        }
    }

    private fun saveUndo() {
        editedBitmap?.let {
            undoStack.add(it.copy(Bitmap.Config.ARGB_8888, true))
            if (undoStack.size > 20) undoStack.removeAt(0)
            redoStack.clear()
        }
    }

    private fun undo() {
        if (undoStack.isEmpty()) return
        editedBitmap?.let {
            redoStack.add(it.copy(Bitmap.Config.ARGB_8888, true))
        }
        editedBitmap = undoStack.removeAt(undoStack.lastIndex)
    }

    private fun redo() {
        if (redoStack.isEmpty()) return
        editedBitmap?.let {
            undoStack.add(it.copy(Bitmap.Config.ARGB_8888, true))
        }
        editedBitmap = redoStack.removeAt(redoStack.lastIndex)
    }

    private fun renderPhoto(): Bitmap? {
        val source = editedBitmap ?: originalBitmap ?: return null

        val matrix = Matrix().apply {
            postRotate(rotation)
        }

        val rotated = Bitmap.createBitmap(
            source,
            0,
            0,
            source.width,
            source.height,
            matrix,
            true
        )

        val result = Bitmap.createBitmap(
            rotated.width,
            rotated.height,
            Bitmap.Config.ARGB_8888
        )

        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val colorMatrix = ColorMatrix().apply {
            setSaturation(saturation)

            val values = floatArrayOf(
                contrast, 0f, 0f, 0f, brightness * 255,
                0f, contrast, 0f, 0f, brightness * 255,
                0f, 0f, contrast, 0f, brightness * 255,
                0f, 0f, 0f, 1f, 0f
            )
            postConcat(ColorMatrix(values))

            when (filter) {
                "B&W" -> setSaturation(0f)
                "Sepia" -> set(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                "Vintage" -> set(
                    floatArrayOf(
                        0.9f, 0.3f, 0.1f, 0f, 10f,
                        0.2f, 0.8f, 0.1f, 0f, 5f,
                        0.1f, 0.2f, 0.7f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                "Cool" -> set(
                    floatArrayOf(
                        0.9f, 0f, 0f, 0f, 0f,
                        0f, 1f, 0f, 0f, 0f,
                        0f, 0f, 1.2f, 0f, 10f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                "Warm" -> set(
                    floatArrayOf(
                        1.2f, 0f, 0f, 0f, 10f,
                        0f, 1f, 0f, 0f, 0f,
                        0f, 0f, 0.8f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                "Cinematic" -> set(
                    floatArrayOf(
                        1.1f, 0f, 0f, 0f, 0f,
                        0f, 1f, 0f, 0f, 0f,
                        0f, 0f, 0.9f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
        }

        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        canvas.drawBitmap(rotated, 0f, 0f, paint)

        if (rotated !== source && !rotated.isRecycled) {
            rotated.recycle()
        }

        return result
    }

    private fun updatePhoto(image: ImageView) {
        val bitmap = renderPhoto()
        if (bitmap != null) {
            image.setImageBitmap(bitmap)
        } else {
            image.setImageDrawable(null)
        }
    }

    private fun cropPhoto() {
        val bitmap = editedBitmap ?: return

        val ratio = when (selectedRatio) {
            "1:1" -> 1f
            "16:9" -> 16f / 9f
            else -> 4f / 3f
        }

        val currentRatio = bitmap.width.toFloat() / bitmap.height

        val width: Int
        val height: Int

        if (currentRatio > ratio) {
            height = bitmap.height
            width = (height * ratio).toInt()
        } else {
            width = bitmap.width
            height = (width / ratio).toInt()
        }

        val x = (bitmap.width - width) / 2
        val y = (bitmap.height - height) / 2

        editedBitmap = Bitmap.createBitmap(
            bitmap,
            x.coerceAtLeast(0),
            y.coerceAtLeast(0),
            width.coerceAtLeast(1),
            height.coerceAtLeast(1)
        )
    }

    private fun addText(text: String) {
        val bitmap = editedBitmap ?: return
        val result = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (bitmap.width / 12f).coerceAtLeast(30f)
            typeface = Typeface.create(
                Typeface.DEFAULT,
                Typeface.BOLD
            )
            setShadowLayer(5f, 2f, 2f, Color.BLACK)
        }

        canvas.drawText(
            text,
            30f,
            bitmap.height - 60f,
            paint
        )

        editedBitmap = result
    }

    private fun pixelate() {
        val bitmap = editedBitmap ?: return

        val smallWidth = (bitmap.width / 20).coerceAtLeast(1)
        val smallHeight = (bitmap.height / 20).coerceAtLeast(1)

        val small = Bitmap.createScaledBitmap(
            bitmap,
            smallWidth,
            smallHeight,
            false
        )

        editedBitmap = Bitmap.createScaledBitmap(
            small,
            bitmap.width,
            bitmap.height,
            false
        )
    }

    private fun savePhoto() {
        val bitmap = renderPhoto() ?: return

        val values = ContentValues().apply {
            put(
                MediaStore.MediaColumns.DISPLAY_NAME,
                "LVC_EDIT_${System.currentTimeMillis()}.jpg"
            )
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/LVC"
                )
        }

        val uri = contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        )

        if (uri == null) {
            toast("Gagal menyimpan foto")
            return
        }

        val success = contentResolver.openOutputStream(uri)?.use {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
        } ?: false

        toast(if (success) "Foto berhasil disimpan di Pictures/LVC"
        else "Gagal menyimpan foto")
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        if (::cameraExecutor.isInitialized) {
            cameraExecutor.shutdown()
        }
    }

    private class GridOverlay(context: android.content.Context) :
        View(context) {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = 150
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            val thirdWidth = width / 3f
            val thirdHeight = height / 3f

            for (i in 1..2) {
                canvas.drawLine(
                    thirdWidth * i,
                    0f,
                    thirdWidth * i,
                    height.toFloat(),
                    paint
                )

                canvas.drawLine(
                    0f,
                    thirdHeight * i,
                    width.toFloat(),
                    thirdHeight * i,
                    paint
                )
            }
        }
    }
}
