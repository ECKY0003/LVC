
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

        val title = TextView(this).apply {
            text = "LVC PHOTO STUDIO"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        root.addView(title)

        button("PHOTO EDITOR") { showEditor() }
    }

    private fun showEditor() {
        setupRoot()

        val title = TextView(this).apply {
            text = "LVC PHOTO EDITOR"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(Color.YELLOW)
        }
        root.addView(title)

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

        val filterTitle = TextView(this).apply {
            text = "PHOTO FILTERS"
            textSize = 17f
            setTextColor(Color.YELLOW)
            setPadding(0, 12, 0, 5)
        }
        root.addView(filterTitle)

        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        filters.forEach { filter ->
            val b = Button(this).apply {
                text = filter
                textSize = 10f
                setTextColor(Color.WHITE)
                setOnClickListener {
                    selectedFilter = filter
                    updatePhoto()
                }
            }
            filterRow.addView(b, LinearLayout.LayoutParams(
                0, 55, 1f
            ))
        }

        root.addView(filterRow)

        button("ROTATE 90°") {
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

    private fun createFilter(): ColorMatrix {
        val matrix = when (selectedFilter) {
            "Black & White" -> ColorMatrix().apply { setSaturation(0f) }

            "Sepia" -> ColorMatrix(floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))

            "Vintage" -> ColorMatrix(floatArrayOf(
                1.1f, 0.1f, 0f, 0f, 10f,
                0.05f, 1f, 0.05f, 0f, 5f,
                0f, 0.1f, 0.8f, 0f, 0f,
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

            "Cinematic" -> ColorMatrix(floatArrayOf(
                1.15f, 0f, 0f, 0f, -8f,
                0f, 1.05f, 0f, 0f, 0f,
                0f, 0f, 0.9f, 0f, 8f,
                0f, 0f, 0f, 1f, 0f
            ))

            else -> ColorMatrix()
        }
        return matrix
    }

    private fun renderPhoto(): Bitmap? {
        val bitmap = original ?: return null

        val filter = createFilter()
        filter.setSaturation(
            saturation * if (selectedFilter == "Black & White") 0f else 1f
        )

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
            Toast.makeText(this, "Pilih foto dahulu", Toast.LENGTH_SHORT).show()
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
                Toast.makeText(this, "Foto berhasil disimpan!", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal menyimpan foto", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 100 && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            original = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            }
            brightness = 0f
            contrast = 1f
            saturation = 1f
            rotation = 0f
            selectedFilter = "Original"
            updatePhoto()
        }
    }
}
