
package id.ecky.photostudio

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var root: LinearLayout
    private var photoView: ImageView? = null

    private val black = Color.rgb(15, 15, 18)
    private val blue = Color.rgb(35, 105, 245)
    private val yellow = Color.rgb(255, 210, 35)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()
    }

    private fun setupRoot() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 35, 24, 24)
            setBackgroundColor(black)
        }
        setContentView(root)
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

        val subtitle = TextView(this).apply {
            text = "PHOTO STUDIO"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(blue)
        }
        root.addView(subtitle)

        addButton("CAMERA") {}
        addButton("PHOTO EDITOR") { showEditor() }
        addButton("VIDEO EDITOR") {}
        addButton("VIDEO STABILIZER") {}
        addButton("HD ENHANCER") {}
        addButton("MY GALLERY") {}
    }

    private fun addButton(title: String, action: () -> Unit) {
        val button = Button(this).apply {
            text = title
            textSize = 15f
            setTextColor(Color.WHITE)
            setBackgroundColor(blue)
            setOnClickListener { action() }
        }

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            65
        )
        params.setMargins(0, 12, 0, 0)
        root.addView(button, params)
    }

    private fun showEditor() {
        setupRoot()

        val title = TextView(this).apply {
            text = "PHOTO EDITOR"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(yellow)
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(title)

        photoView = ImageView(this).apply {
            setBackgroundColor(Color.rgb(35, 35, 40))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        root.addView(
            photoView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        addButton("PILIH FOTO DARI GALERI") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, 100)
        }

        addButton("KEMBALI") { showHome() }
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
            photoView?.setImageURI(uri)
        }
    }
}
