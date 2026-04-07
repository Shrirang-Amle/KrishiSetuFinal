package com.example.krishisetuapp.db

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import com.example.krishisetuapp.LanguageManager
import com.example.krishisetuapp.MainActivity
import com.example.krishisetuapp.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NpkHistoryActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        LanguageManager.applySavedLanguage(this)
        super.onCreate(savedInstanceState)

        val scrollView = ScrollView(this)
        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
            setBackgroundColor(Color.parseColor("#F1FFF1"))
        }
        scrollView.addView(rootLayout)

        val title = TextView(this).apply {
            text = getString(R.string.npk_history_title)
            textSize = 22f
            setTextColor(Color.parseColor("#1B5E20"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 30)
        }
        rootLayout.addView(title)

        val card = CardView(this).apply {
            radius = 20f
            setCardBackgroundColor(Color.WHITE)
            setContentPadding(30, 30, 30, 30)
            cardElevation = 12f
        }

        val dataText = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.DKGRAY)
        }
        card.addView(dataText)
        rootLayout.addView(card)

        rootLayout.addView(Space(this).apply { minimumHeight = 40 })

        val buttonLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 0)
        }

        val uploadButton = Button(this).apply {
            text = getString(R.string.upload_to_firebase)
            setBackgroundColor(Color.parseColor("#2E7D32"))
            setTextColor(Color.WHITE)
            textSize = 16f
        }

        val healthButton = Button(this).apply {
            text = getString(R.string.view_soil_health_report)
            setBackgroundColor(Color.parseColor("#388E3C"))
            setTextColor(Color.WHITE)
            textSize = 16f
        }

        buttonLayout.addView(uploadButton)
        buttonLayout.addView(Space(this).apply { minimumHeight = 20 })
        buttonLayout.addView(healthButton)
        rootLayout.addView(buttonLayout)

        setContentView(scrollView)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val intent = Intent(this@NpkHistoryActivity, MainActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                startActivity(intent)
                finish()
            }
        })

        val prefs = getSharedPreferences("npk_prefs", MODE_PRIVATE)
        val data = prefs.getString("samples", "[]") ?: "[]"
        val jsonArray = JSONArray(data)

        var totalN = 0f
        var totalP = 0f
        var totalK = 0f
        val builder = StringBuilder()
        val sampleList = mutableListOf<Map<String, Float>>()

        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            val n = obj.getDouble("N").toFloat()
            val p = obj.getDouble("P").toFloat()
            val k = obj.getDouble("K").toFloat()

            totalN += n
            totalP += p
            totalK += k
            sampleList.add(mapOf("N" to n, "P" to p, "K" to k))

            builder.append(getString(R.string.sample_label, i + 1)).append('\n')
            builder.append("   ").append(getString(R.string.sample_values, n, p, k)).append("\n\n")
        }

        var avgN = 0f
        var avgP = 0f
        var avgK = 0f

        if (jsonArray.length() > 0) {
            avgN = totalN / jsonArray.length()
            avgP = totalP / jsonArray.length()
            avgK = totalK / jsonArray.length()

            builder.append("------------------\n")
            builder.append(getString(R.string.average_values_title)).append('\n')
            builder.append(getString(R.string.avg_n, avgN)).append('\n')
            builder.append(getString(R.string.avg_p, avgP)).append('\n')
            builder.append(getString(R.string.avg_k, avgK))
        } else {
            builder.append(getString(R.string.no_samples_available))
            uploadButton.isEnabled = false
            healthButton.isEnabled = false
        }

        dataText.text = builder.toString()

        uploadButton.setOnClickListener {
            if (jsonArray.length() == 0) {
                Toast.makeText(this, getString(R.string.no_data_to_upload), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val db = FirebaseFirestore.getInstance()
            val userId = FirebaseAuth.getInstance().currentUser?.uid
            val dateFormat = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault())
            val currentDate = dateFormat.format(Date())

            val uploadData = hashMapOf(
                "user_id" to userId,
                "date" to currentDate,
                "total_samples" to jsonArray.length(),
                "samples" to sampleList,
                "average_N" to avgN,
                "average_P" to avgP,
                "average_K" to avgK,
                "created_at" to System.currentTimeMillis()
            )

            db.collection("npk_average_records")
                .add(uploadData)
                .addOnSuccessListener {
                    Toast.makeText(this, getString(R.string.upload_success_local_cleared), Toast.LENGTH_SHORT).show()
                    prefs.edit().putString("samples", "[]").apply()
                    uploadButton.isEnabled = false
                    healthButton.isEnabled = false
                }
                .addOnFailureListener {
                    Toast.makeText(this, getString(R.string.upload_failed, it.message ?: ""), Toast.LENGTH_LONG).show()
                }
        }

        healthButton.setOnClickListener {
            val intent = Intent(this, SoilHealthReportActivity::class.java)
            intent.putExtra("avgN", avgN)
            intent.putExtra("avgP", avgP)
            intent.putExtra("avgK", avgK)
            startActivity(intent)
        }
    }
}
