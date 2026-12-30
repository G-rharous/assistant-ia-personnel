package fr.assistant.personnel

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class HomeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
        }
        content.addView(TextView(this).apply {
            text = "Assistant IA personnel"
            textSize = 28f
            gravity = Gravity.CENTER
        }, matchWidth())
        content.addView(TextView(this).apply {
            text = "Choisissez votre interface."
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(28))
        }, matchWidth())
        content.addView(Button(this).apply {
            text = "Discussion IA"
            setOnClickListener {
                startActivity(Intent(this@HomeActivity, WebAssistantActivity::class.java))
            }
        }, matchWidth())
        content.addView(Button(this).apply {
            text = "Assistant vocal"
            setOnClickListener {
                startActivity(Intent(this@HomeActivity, MainActivity::class.java))
            }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(12)
        })
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )
}
