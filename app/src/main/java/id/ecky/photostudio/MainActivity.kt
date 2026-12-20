
package id.ecky.photostudio

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Typeface
import android.net.Uri
import android.provider.MediaStore
import android.view.Gravity
import android.widget.*
import android.graphics.drawable.GradientDrawable

class MainActivity : Activity() {

    private lateinit var root: LinearLayout
    private lateinit var photoView: ImageView
    private var original: Bitmap? = null
    private var rotation = 0f

    private var brightness = 0f
    private var contrast = 1f
    private var saturation = 1f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()
    }

    private fun setupRoot() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 25, 20, 20)
            setBackgroundColor(Color.rgb(15, 15, 18))
        }
        setContentView(root)
    }

    private fun addButton(text: String, action: () -> Unit) {
        val button = Button(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(35, 105, 245))
            setOnClickListener { action() }
        }
        root.addView(button)
    }

    private fun showHome() {
        setupRoot()

        val logo = TextView(this).apply {
            text = "LVC"
            textSize = 38f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(logo)

        addButton("PHOTO EDITOR") { showEditor() }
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

        addButton("PILIH FOTO") {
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

        addButton("ROTATE 90°") {
            rotation += 90f
            updatePhoto()
        }

        addButton("SAVE PHOTO") {
            savePhoto()
        }

        addButton("KEMBALI") {
            showHome()
        }
    }

    private fun addSlider(
        name: String,
        min: Int,
        max: Int,
        action: (Int) -> Unit
    ) {
        val label = TextView(this).apply {
            text = name
            setTextColor(Color.WHITE)
            textSize = 14f
        }
        root.addView(label)

        val slider = SeekBar(this).apply {
            this.max = max - min
            progress = -min
            setOnSeekBarChangeListener(object :
                SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    seekBar: SeekBar?,
                    progress: Int,
                    fromUser: Boolean
                ) {
                    action(progress + min)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        root.addView(slider)
    }

    private fun updatePhoto() {
        val bitmap = original ?: return

        val matrix = ColorMatrix().apply {
            setSaturation(saturation)
            val scale = contrast
            val translate = brightness + 128f * (1f - scale)

            postConcat(ColorMatrix(floatArrayOf(
                scale, 0f, 0f, 0f, translate,
                0f, scale, 0f, 0f, translate,
                0f, 0f, scale, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )))
        }

        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }

        val output = Bitmap.createBitmap(
            bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888
        )

        Canvas(output).drawBitmap(bitmap, 0f, 0f, paint)

        val rotateMatrix = Matrix().apply {
            postRotate(rotation)
        }

        val rotated = Bitmap.createBitmap(
            output, 0, 0, output.width, output.height,
            rotateMatrix, true
        )

        photoView.setImageBitmap(rotated)
    }

    private fun savePhoto() {
        val bitmap = original ?: run {
            Toast.makeText(this, "Pilih foto terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }

        val matrix = ColorMatrix().apply {
            setSaturation(saturation)
            val scale = contrast
            val translate = brightness + 128f * (1f - scale)
            postConcat(ColorMatrix(floatArrayOf(
                scale, 0f, 0f, 0f, translate,
                0f, scale, 0f, 0f, translate,
                0f, 0f, scale, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )))
        }

        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }

        val output = Bitmap.createBitmap(
            bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888
        )
        Canvas(output).drawBitmap(bitmap, 0f, 0f, paint)

        val rotated = Bitmap.createBitmap(
            output, 0, 0, output.width, output.height,
            Matrix().apply { postRotate(rotation) }, true
        )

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

            uri?.let {
                contentResolver.openOutputStream(it)?.use { stream ->
                    rotated.compress(Bitmap.CompressFormat.JPEG, 95, stream)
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
            original?.let { photoView.setImageBitmap(it) }
        }
    }
}
