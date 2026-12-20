
package id.ecky.photostudio

import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {

    private lateinit var root: LinearLayout
    private lateinit var photoView: ImageView

    private var original: Bitmap? = null
    private var rotation = 0f
    private var brightness = 0f
    private var contrast = 1f
    private var saturation = 1f
    private var selectedFilter = "Original"
    private var overlayText = ""
    private var cameraUri: Uri? = null

    private val undoStack = ArrayList<Bitmap>()
    private val redoStack = ArrayList<Bitmap>()

    private val filters = listOf(
        "Original",
        "Vintage",
        "Black & White",
        "Sepia",
        "Cool",
        "Warm",
        "Cinematic"
    )

    private val imagePicker =
        registerForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri ->
            if (uri != null) loadPhoto(uri)
        }

    private val videoPicker =
        registerForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri ->
            if (uri != null) showVideo(uri)
        }

    private val cameraLauncher =
        registerForActivityResult(
            ActivityResultContracts.TakePicture()
        ) { success ->
            if (success && cameraUri != null) {
                loadPhoto(cameraUri!!)
            } else {
                toast("Foto tidak diambil")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun setupRoot() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(Color.rgb(15, 17, 23))
        }

        setContentView(root)
    }

    private fun addTitle(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(Color.YELLOW)
            setPadding(0, dp(12), 0, dp(18))
        })
    }

    private fun addButton(
        parent: LinearLayout,
        text: String,
        action: () -> Unit
    ) {
        parent.addView(Button(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(35, 105, 245))
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(48)
        ).apply {
            bottomMargin = dp(7)
        })
    }

    private fun showHome() {
        setupRoot()
        addTitle(root, "LVC PHOTO STUDIO")

        root.addView(TextView(this).apply {
            text = "PHOTO & VIDEO CREATIVE STUDIO"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.LTGRAY)
            setPadding(0, 0, 0, dp(30))
        })

        addButton(root, "📷  KAMERA") {
            openCamera()
        }

        addButton(root, "🖼  PHOTO EDITOR") {
            showEditor()
        }

        addButton(root, "🎬  VIDEO EDITOR") {
            videoPicker.launch("video/*")
        }

        addButton(root, "📁  PILIH FOTO DARI GALERI") {
            imagePicker.launch("image/*")
        }

        addButton(root, "MY GALLERY") {
            try {
                val intent = Intent(
                    Intent.ACTION_VIEW
                ).apply {
                    setDataAndType(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        "image/*"
                    )
                }
                startActivity(intent)
            } catch (e: Exception) {
                toast("Galeri tidak tersedia")
            }
        }

        root.addView(TextView(this).apply {
            text = "LVC PHOTO STUDIO"
            gravity = Gravity.CENTER
            setTextColor(Color.GRAY)
            setPadding(0, dp(30), 0, 0)
        })
    }

    private fun openCamera() {
        try {
            val values = ContentValues().apply {
                put(
                    MediaStore.Images.Media.DISPLAY_NAME,
                    "LVC_${System.currentTimeMillis()}.jpg"
                )
                put(
                    MediaStore.Images.Media.MIME_TYPE,
                    "image/jpeg"
                )

                if (Build.VERSION.SDK_INT >= 29) {
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "Pictures/LVC"
                    )
                }
            }

            val uri = contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values
            )

            if (uri == null) {
                toast("Tidak dapat membuka kamera")
                return
            }

            cameraUri = uri
            cameraLauncher.launch(uri)

        } catch (e: Exception) {
            toast("Kamera tidak tersedia")
        }
    }

    private fun loadPhoto(uri: Uri) {
        try {
            val bitmap = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            }

            if (bitmap == null) {
                toast("Foto tidak dapat dibuka")
                return
            }

            original = bitmap.copy(
                Bitmap.Config.ARGB_8888,
                true
            )

            rotation = 0f
            brightness = 0f
            contrast = 1f
            saturation = 1f
            selectedFilter = "Original"
            overlayText = ""

            undoStack.clear()
            redoStack.clear()

            showEditor()
            updatePhoto()

        } catch (e: Exception) {
            toast("Gagal membuka foto")
        }
    }

    private fun showVideo(uri: Uri) {
        setupRoot()
        addTitle(root, "LVC VIDEO PLAYER")

        val videoView = VideoView(this)

        root.addView(
            videoView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(300)
            )
        )

        videoView.setVideoURI(uri)

        videoView.setOnPreparedListener {
            videoView.start()
        }

        videoView.setOnErrorListener { _, _, _ ->
            toast("Video tidak dapat diputar")
            true
        }

        addButton(root, "PUTAR ULANG") {
            videoView.seekTo(0)
            videoView.start()
        }

        addButton(root, "JEDA VIDEO") {
            videoView.pause()
        }

        addButton(root, "KEMBALI KE MENU") {
            videoView.stopPlayback()
            showHome()
        }
    }

    private fun showEditor() {
        setupRoot()
        addTitle(root, "LVC PHOTO EDITOR")

        photoView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.rgb(30, 32, 40))
        }

        root.addView(
            photoView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(230)
            )
        )

        val scroll = ScrollView(this)

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        scroll.addView(controls)

        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        addButton(controls, "PILIH FOTO") {
            imagePicker.launch("image/*")
        }

        addButton(controls, "AMBIL FOTO") {
            openCamera()
        }

        addButton(controls, "CROP FOTO") {
            cropPhoto()
        }

        addButton(controls, "ROTATE 90°") {
            if (original == null) {
                toast("Pilih foto dahulu")
                return@addButton
            }

            pushUndo()
            rotation += 90f
            updatePhoto()
        }

        addButton(controls, "TAMBAH TEKS") {
            addText()
        }

        addButton(controls, "HAPUS TEKS") {
            if (overlayText.isNotEmpty()) {
                pushUndo()
                overlayText = ""
                updatePhoto()
            }
        }

        addButton(controls, "BLUR SEDERHANA") {
            applyBlur()
        }

        addButton(controls, "UNDO") {
            undo()
        }

        addButton(controls, "REDO") {
            redo()
        }

        addSlider(controls, "Brightness", -100, 100) {
            brightness = it.toFloat()
            updatePhoto()
        }

        addSlider(controls, "Contrast", 0, 200) {
            contrast = it / 100f
            updatePhoto()
        }

        addSlider(controls, "Saturation", 0, 200) {
            saturation = it / 100f
            updatePhoto()
        }

        controls.addView(TextView(this).apply {
            text = "FILTER FOTO"
            textSize = 18f
            setTextColor(Color.YELLOW)
            setPadding(0, dp(15), 0, dp(8))
        })

        filters.forEach { filter ->
            addButton(controls, filter) {
                if (original == null) {
                    toast("Pilih foto dahulu")
                    return@addButton
                }

                pushUndo()
                selectedFilter = filter
                updatePhoto()
            }
        }

        addButton(controls, "SIMPAN FOTO") {
            savePhoto()
        }

        addButton(controls, "KEMBALI KE MENU") {
            showHome()
        }
    }

    private fun addSlider(
        parent: LinearLayout,
        name: String,
        min: Int,
        max: Int,
        action: (Int) -> Unit
    ) {
        parent.addView(TextView(this).apply {
            text = name
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, 0)
        })

        val seek = SeekBar(this).apply {
            this.max = max - min
            progress = -min

            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {

                    override fun onProgressChanged(
                        bar: SeekBar?,
                        value: Int,
                        fromUser: Boolean
                    ) {
                        if (fromUser) {
                            action(value + min)
                        }
                    }

                    override fun onStartTrackingTouch(
                        bar: SeekBar?
                    ) {
                        pushUndo()
                    }

                    override fun onStopTrackingTouch(
                        bar: SeekBar?
                    ) {}
                }
            )
        }

        parent.addView(seek)
    }

    private fun pushUndo() {
        val bitmap = renderPhoto() ?: return

        undoStack.add(
            bitmap.copy(Bitmap.Config.ARGB_8888, true)
        )

        if (undoStack.size > 15) {
            undoStack.removeAt(0)
        }

        redoStack.clear()
    }

    private fun restoreBitmap(bitmap: Bitmap) {
        original = bitmap.copy(
            Bitmap.Config.ARGB_8888,
            true
        )

        rotation = 0f
        brightness = 0f
        contrast = 1f
        saturation = 1f
        selectedFilter = "Original"
        overlayText = ""

        updatePhoto()
    }

    private fun undo() {
        if (undoStack.isEmpty()) {
            toast("Tidak ada perubahan")
            return
        }

        renderPhoto()?.let {
            redoStack.add(
                it.copy(Bitmap.Config.ARGB_8888, true)
            )
        }

        restoreBitmap(
            undoStack.removeAt(undoStack.lastIndex)
        )
    }

    private fun redo() {
        if (redoStack.isEmpty()) {
            toast("Tidak ada perubahan untuk diulang")
            return
        }

        renderPhoto()?.let {
            undoStack.add(
                it.copy(Bitmap.Config.ARGB_8888, true)
            )
        }

        restoreBitmap(
            redoStack.removeAt(redoStack.lastIndex)
        )
    }

    private fun cropPhoto() {
        val bitmap = renderPhoto() ?: run {
            toast("Pilih foto dahulu")
            return
        }

        val options = arrayOf(
            "Persegi 1:1",
            "Landscape 16:9",
            "Portrait 9:16",
            "Bebas - potong tengah"
        )

        AlertDialog.Builder(this)
            .setTitle("PILIH UKURAN CROP")
            .setItems(options) { _, which ->

                val ratio = when (which) {
                    0 -> 1f
                    1 -> 16f / 9f
                    2 -> 9f / 16f
                    else -> 0f
                }

                val w = bitmap.width
                val h = bitmap.height

                var cropW = w
                var cropH = h

                if (ratio > 0f) {
                    if (w.toFloat() / h > ratio) {
                        cropW = (h * ratio).toInt()
                    } else {
                        cropH = (w / ratio).toInt()
                    }
                } else {
                    cropW = (w * 0.85f).toInt()
                    cropH = (h * 0.85f).toInt()
                }

                cropW = cropW.coerceIn(1, w)
                cropH = cropH.coerceIn(1, h)

                val x = (w - cropW) / 2
                val y = (h - cropH) / 2

                pushUndo()

                val cropped = Bitmap.createBitmap(
                    bitmap,
                    x,
                    y,
                    cropW,
                    cropH
                )

                restoreBitmap(cropped)
                toast("Crop berhasil")
            }
            .setNegativeButton("BATAL", null)
            .show()
    }

    private fun addText() {
        val input = EditText(this).apply {
            hint = "Tulis teks di foto"
            setTextColor(Color.BLACK)
        }

        AlertDialog.Builder(this)
            .setTitle("TAMBAH TEKS")
            .setView(input)
            .setPositiveButton("TAMBAH") { _, _ ->
                val value = input.text.toString()

                if (value.isNotBlank()) {
                    pushUndo()
                    overlayText = value
                    updatePhoto()
                }
            }
            .setNegativeButton("BATAL", null)
            .show()
    }

    private fun applyBlur() {
        val bitmap = renderPhoto() ?: run {
            toast("Pilih foto dahulu")
            return
        }

        try {
            pushUndo()

            val small = Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width / 12).coerceAtLeast(1),
                (bitmap.height / 12).coerceAtLeast(1),
                true
            )

            original = Bitmap.createScaledBitmap(
                small,
                bitmap.width,
                bitmap.height,
                true
            )

            rotation = 0f
            brightness = 0f
            contrast = 1f
            saturation = 1f
            selectedFilter = "Original"
            overlayText = ""

            updatePhoto()
            toast("Soft blur diterapkan")

        } catch (e: Exception) {
            toast("Blur gagal")
        }
    }

    private fun filterMatrix(): ColorMatrix {
        return when (selectedFilter) {

            "Sepia" -> ColorMatrix(floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))

            "Cool" -> ColorMatrix(floatArrayOf(
                0.9f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1.2f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f
            ))

            "Warm" -> ColorMatrix(floatArrayOf(
                1.2f, 0f, 0f, 0f, 10f,
                0f, 1.05f, 0f, 0f, 0f,
                0f, 0f, 0.85f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))

            "Vintage" -> ColorMatrix(floatArrayOf(
                1.1f, 0.1f, 0f, 0f, 10f,
                0.05f, 1f, 0.05f, 0f, 5f,
                0f, 0.1f, 0.8f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))

            "Cinematic" -> ColorMatrix(floatArrayOf(
                1.1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 0.9f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))

            "Black & White" -> ColorMatrix().apply {
                setSaturation(0f)
            }

            else -> ColorMatrix()
        }
    }

    private fun renderPhoto(): Bitmap? {
        val source = original ?: return null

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

        val colorMatrix = ColorMatrix().apply {
            setSaturation(saturation)
            postConcat(filterMatrix())

            postConcat(
                ColorMatrix(floatArrayOf(
                    contrast, 0f, 0f, 0f, brightness,
                    0f, contrast, 0f, 0f, brightness,
                    0f, 0f, contrast, 0f, brightness,
                    0f, 0f, 0f, 1f, 0f
                ))
            )
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(colorMatrix)
        }

        val canvas = Canvas(result)
        canvas.drawBitmap(rotated, 0f, 0f, paint)

        if (overlayText.isNotEmpty()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (result.width * 0.07f)
                    .coerceIn(24f, 100f)
                typeface = Typeface.create(
                    "sans-serif",
                    Typeface.BOLD
                )
                setShadowLayer(5f, 2f, 2f, Color.BLACK)
            }

            canvas.drawText(
                overlayText,
                result.width * 0.05f,
                result.height * 0.9f,
                textPaint
            )
        }

        if (rotated !== source && !rotated.isRecycled) {
            rotated.recycle()
        }

        return result
    }

    private fun updatePhoto() {
        if (!::photoView.isInitialized) return

        val bitmap = renderPhoto()

        if (bitmap != null) {
            photoView.setImageBitmap(bitmap)
        } else {
            photoView.setImageDrawable(null)
        }
    }

    private fun savePhoto() {
    val bitmap = renderPhoto() ?: run {
        toast("Pilih foto dahulu")
        return
    }

    try {
        val values = ContentValues().apply {
            put(
                MediaStore.Images.Media.DISPLAY_NAME,
                "LVC_EDIT_${System.currentTimeMillis()}.jpg"
            )
            put(
                MediaStore.Images.Media.MIME_TYPE,
                "image/jpeg"
            )

            if (Build.VERSION.SDK_INT >= 29) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/LVC"
                )
            }
        }

        val uri = contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ) ?: run {
            toast("Gagal menyimpan foto")
            return
        }

        val saved = contentResolver.openOutputStream(uri)?.use {
            bitmap.compress(
                Bitmap.CompressFormat.JPEG,
                95,
                it
            )
        } ?: false

        if (saved) {
            toast("Foto berhasil disimpan di Pictures/LVC")
        } else {
            contentResolver.delete(uri, null, null)
            toast("Gagal menyimpan foto")
        }

    } catch (e: Exception) {
        toast("Gagal menyimpan: ${e.message}")
    }
    }
}
    
            put(
                MediaStore.Images.Media.MIME_TYPE,
                "image/jpeg"
            )

            if (Build.VERSION.SDK_INT >= 29) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/LVC"
                )
            }
        }

        val uri = contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ) ?: run {
            toast("Gagal menyimpan foto")
            return
        }

        val saved = contentResolver.openOutputStream(uri)?.use {
            bitmap.compress(
                Bitmap.CompressFormat.JPEG,
                95,
                it
            )
        } ?: false

        if (saved) {
            toast("Foto berhasil disimpan di Pictures/LVC")
        } else {
            contentResolver.delete(uri, null, null)
            toast("Gagal menyimpan foto")
        }

    } catch (e: Exception) {
        toast("Gagal menyimpan: ${e.message}")
    }
}

}

