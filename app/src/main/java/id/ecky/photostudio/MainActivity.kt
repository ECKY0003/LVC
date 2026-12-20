
package id.ecky.photostudio

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.*
import android.net.Uri
import android.provider.MediaStore
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {

    private lateinit var root: LinearLayout
    private lateinit var photoView: ImageView

    private var original: Bitmap? = null
    private var rotation = 0f
    private var brightness = 0f
    private var contrast = 1f
    private var saturation = 1f
    private var selectedFilter = "Original"

    private val filters = listOf(
        "Original", "Vintage", "Black & White",
        "Sepia", "Cool", "Warm", "Cinematic"
    )

    private val undoStack = ArrayList<Bitmap>()
    private val redoStack = ArrayList<Bitmap>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()
    }

    private fun setupRoot() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 20, 18, 20)
            setBackgroundColor(Color.rgb(15, 15, 18))
        }
        setContentView(root)
    }

    private fun button(label: String, action: () -> Unit) {
        val b = Button(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(35, 105, 245))
            setOnClickListener { action() }
        }
        root.addView(b)
    }

    private fun showHome() {
        setupRoot()
        root.addView(TextView(this).apply {
            text = "LVC PHOTO STUDIO"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        })
        button("PHOTO EDITOR") { showEditor() }
    }

    private fun showEditor() {
        setupRoot()

        root.addView(TextView(this).apply {
            text = "LVC PHOTO EDITOR"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(Color.YELLOW)
        })

        photoView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.rgb(35, 35, 40))
        }

        root.addView(photoView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        button("PILIH FOTO") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, 100)
        }

        button("CROP FOTO") { cropPhoto() }
        button("UNDO") { undo() }
        button("REDO") { redo() }

        addSlider("Brightness", -100, 100) {
            brightness = it.toFloat()
            updatePhoto()
        }

        addSlider("Contrast", 0, 200) {
            contrast = it / 100f
            updatePhoto()
        }

        addSlider("Saturation", 0, 200) {
            saturation = it / 100f
            updatePhoto()
        }

        filters.forEach { filter ->
            button("FILTER: $filter") {
                saveUndo()
                selectedFilter = filter
                updatePhoto()
            }
        }

        button("ROTATE 90°") {
            saveUndo()
            rotation += 90f
            updatePhoto()
        }

        button("SAVE PHOTO") { savePhoto() }
        button("KEMBALI") { showHome() }
    }

    private fun addSlider(
        name: String,
        min: Int,
        max: Int,
        action: (Int) -> Unit
    ) {
        root.addView(TextView(this).apply {
            text = name
            setTextColor(Color.WHITE)
        })

        val seek = SeekBar(this).apply {
            this.max = max - min
            progress = -min
            setOnSeekBarChangeListener(object :
                SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    bar: SeekBar?, value: Int, fromUser: Boolean
                ) {
                    if (fromUser) action(value + min)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }
        root.addView(seek)
    }

    private fun saveUndo() {
        renderPhoto()?.let {
            undoStack.add(it.copy(Bitmap.Config.ARGB_8888, true))
            redoStack.clear()
            if (undoStack.size > 10) undoStack.removeAt(0)
        }
    }

    private fun undo() {
        if (undoStack.isEmpty()) {
            toast("Tidak ada perubahan sebelumnya")
            return
        }
        redoStack.add(renderPhoto()!!)
        val previous = undoStack.removeAt(undoStack.lastIndex)
        original = previous
        rotation = 0f
        brightness = 0f
        contrast = 1f
        saturation = 1f
        selectedFilter = "Original"
        updatePhoto()
    }

    private fun redo() {
        if (redoStack.isEmpty()) {
            toast("Tidak ada perubahan untuk diulang")
            return
        }
        undoStack.add(renderPhoto()!!)
        original = redoStack.removeAt(redoStack.lastIndex)
        rotation = 0f
        brightness = 0f
        contrast = 1f
        saturation = 1f
        selectedFilter = "Original"
        updatePhoto()
    }

    private fun cropPhoto() {
        val uri = contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            android.content.ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "LVC_Crop_Temp.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            }
        )

        if (uri == null) {
            toast("Tidak dapat memulai crop")
            return
        }

        val intent = Intent("com.android.camera.action.CROP").apply {
            setDataAndType(uri, "image/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            putExtra("crop", "true")
            putExtra("return-data", true)
            putExtra("aspectX", 1)
            putExtra("aspectY", 1)
        }

        try {
            startActivityForResult(intent, 200)
        } catch (e: Exception) {
            toast("Fitur crop belum tersedia di perangkat ini")
        }
    }

    private fun createFilter(): ColorMatrix {
        return when (selectedFilter) {
            "Black & White" -> ColorMatrix().apply { setSaturation(0f) }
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
                1.15f, 0f, 0f, 0f, -8f,
                0f, 1.05f, 0f, 0f, 0f,
                0f, 0f, 0.9f, 0f, 8f,
                0f, 0f, 0f, 1f, 0f
            ))
            else -> ColorMatrix()
        }
    }

    private fun renderPhoto(): Bitmap? {
        val bitmap = original ?: return null
        val filter = createFilter()
        if (selectedFilter != "Black & White") {
            filter.setSaturation(saturation)
        }

        val scale = contrast
        val translate = brightness + 128f * (1f - scale)

        filter.postConcat(ColorMatrix(floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )))

        val output = Bitmap.createBitmap(
            bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888
        )

        Canvas(output).drawBitmap(
            bitmap, 0f, 0f,
            Paint().apply {
                colorFilter = ColorMatrixColorFilter(filter)
            }
        )

        return Bitmap.createBitmap(
            output, 0, 0, output.width, output.height,
            Matrix().apply { postRotate(rotation) }, true
        )
    }

    private fun updatePhoto() {
        renderPhoto()?.let { photoView.setImageBitmap(it) }
    }

    private fun savePhoto() {
        val output = renderPhoto() ?: run {
            toast("Pilih foto dahulu")
            return
        }

        try {
            val values = android.content.ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME,
                    "LVC_${System.currentTimeMillis()}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/LVC")
            }

            val uri = contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
            )

            if (uri != null) {
                contentResolver.openOutputStream(uri)?.use {
                    output.compress(Bitmap.CompressFormat.JPEG, 95, it)
                }
                toast("Foto berhasil disimpan!")
            }
        } catch (e: Exception) {
            toast("Gagal menyimpan foto")
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (resultCode == RESULT_OK) {
            if (requestCode == 100) {
                val uri = data?.data ?: return
                original = contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it)
                }
                rotation = 0f
                brightness = 0f
                contrast = 1f
                saturation = 1f
                selectedFilter = "Original"
                undoStack.clear()
                redoStack.clear()
                updatePhoto()
            } else if (requestCode == 200) {
                val bitmap = data?.extras?.getParcelable<Bitmap>("data")
                if (bitmap != null) {
                    saveUndo()
                    original = bitmap
                    rotation = 0f
                    brightness = 0f
                    contrast = 1f
                    saturation = 1f
                    selectedFilter = "Original"
                    updatePhoto()
                }
            }
        }
    }
}
