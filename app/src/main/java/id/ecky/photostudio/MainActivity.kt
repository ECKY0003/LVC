
package id.ecky.photostudio

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private val black = Color.rgb(15, 15, 18)
    private val yellow = Color.rgb(255, 210, 35)
    private val blue = Color.rgb(35, 105, 245)
    private val red = Color.rgb(235, 55, 65)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = black
        window.navigationBarColor = black

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(black)
            setPadding(22, 35, 22, 20)
        }

        val logo = TextView(this).apply {
            text = "ECKY"
            textSize = 38f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 5)
        }
        root.addView(logo)

        val subtitle = TextView(this).apply {
            text = "PHOTO STUDIO"
            textSize = 12f
            setTextColor(blue)
            gravity = Gravity.CENTER
            letterSpacing = 0.3f
        }
        root.addView(subtitle)

        val heading = TextView(this).apply {
            text = "Your Creative Studio"
            textSize = 23f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 45, 0, 8)
        }
        root.addView(heading)

        val description = TextView(this).apply {
            text = "Create something extraordinary."
            textSize = 14f
            setTextColor(Color.LTGRAY)
            setPadding(0, 0, 0, 25)
        }
        root.addView(description)

        addMenu(root, "CAMERA", "Capture your best moments", yellow)
        addMenu(root, "PHOTO EDITOR", "Edit your photos beautifully", blue)
        addMenu(root, "VIDEO EDITOR", "Create amazing videos", red)
        addMenu(root, "VIDEO STABILIZER", "Make videos smoother", yellow)
        addMenu(root, "HD ENHANCER", "Improve photo and video quality", blue)
        addMenu(root, "MY GALLERY", "View your creations", red)

        setContentView(root)
    }

    private fun addMenu(
        root: LinearLayout,
        title: String,
        description: String,
        accent: Int
    ) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 16, 20, 16)
            setBackgroundColor(Color.rgb(32, 32, 37))
        }

        val name = TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(accent)
            typeface = Typeface.DEFAULT_BOLD
        }

        val detail = TextView(this).apply {
            text = description
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 5, 0, 0)
        }

        card.addView(name)
        card.addView(detail)

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.setMargins(0, 7, 0, 7)

        root.addView(card, params)
    }
}
