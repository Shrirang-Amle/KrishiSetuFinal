package com.example.krishisetuapp.db

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import com.example.krishisetuapp.LanguageManager
import com.example.krishisetuapp.R

class SoilHealthReportActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        LanguageManager.applySavedLanguage(this)
        super.onCreate(savedInstanceState)

        val avgN = intent.getFloatExtra("avgN", 0f)
        val avgP = intent.getFloatExtra("avgP", 0f)
        val avgK = intent.getFloatExtra("avgK", 0f)

        val scrollView = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
            setBackgroundColor(Color.parseColor("#F1FFF1"))
        }
        scrollView.addView(layout)

        val title = TextView(this).apply {
            text = getString(R.string.soil_health_report_title)
            textSize = 22f
            setTextColor(Color.parseColor("#1B5E20"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 30)
        }
        layout.addView(title)

        val scoreN = calculateScore(avgN, 40f, 80f)
        val scoreP = calculateScore(avgP, 20f, 40f)
        val scoreK = calculateScore(avgK, 20f, 50f)
        val totalScore = scoreN + scoreP + scoreK

        val healthStatus = when {
            totalScore >= 80 -> getString(R.string.soil_health_excellent)
            totalScore >= 60 -> getString(R.string.soil_health_good)
            totalScore >= 40 -> getString(R.string.soil_health_moderate)
            else -> getString(R.string.soil_health_poor)
        }

        val card = CardView(this).apply {
            radius = 20f
            setCardBackgroundColor(Color.WHITE)
            setContentPadding(30, 30, 30, 30)
            cardElevation = 10f
        }

        val text = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.DKGRAY)
            this.text = getString(
                R.string.soil_health_report_body,
                getString(R.string.soil_health_average_values),
                avgN,
                avgP,
                avgK,
                getString(R.string.soil_health_score),
                totalScore,
                getString(R.string.soil_health_status, healthStatus),
                getString(R.string.soil_health_reference_ranges)
            )
        }

        card.addView(text)
        layout.addView(card)
        setContentView(scrollView)
    }

    private fun calculateScore(value: Float, min: Float, max: Float): Int {
        return when {
            value in min..max -> 33
            value in (min - 10)..(max + 10) -> 20
            else -> 10
        }
    }
}
