package com.example.krishisetuapp

import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class LoginActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    override fun onCreate(savedInstanceState: Bundle?) {
        LanguageManager.applySavedLanguage(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        val etEmail = findViewById<EditText>(R.id.etEmail)
        val etPassword = findViewById<EditText>(R.id.etPassword)
        val btnLogin = findViewById<Button>(R.id.btnLogin)
        val btnLanguage = findViewById<Button>(R.id.btnLanguage)
        val tvRegister = findViewById<TextView>(R.id.tvRegister)

        btnLanguage.setOnClickListener {
            showLanguagePicker()
        }

        btnLogin.setOnClickListener {

            val email = etEmail.text.toString().trim()
            val password = etPassword.text.toString().trim()

            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, getString(R.string.fields_cannot_be_empty), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            btnLogin.isEnabled = false
            btnLogin.text = getString(R.string.signing_in)

            auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener {
                    checkUserRole()
                }
                .addOnFailureListener { e ->
                    btnLogin.isEnabled = true
                    btnLogin.text = getString(R.string.sign_in)
                    Toast.makeText(this, getString(R.string.login_failed, e.message ?: ""), Toast.LENGTH_LONG).show()
                }
        }

        tvRegister.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }

    private fun checkUserRole() {
        val uid = auth.currentUser?.uid ?: return

        db.collection("users").document(uid).get()
            .addOnSuccessListener { doc ->

                val role = doc.getString("role")
                var navigated = false

                when (role) {
                    "admin" -> {
                        startActivity(Intent(this, AdminDashboardActivity::class.java))
                        navigated = true
                    }
                    "farmer" -> {
                        val intent = Intent(this, MainActivity::class.java)
                        startActivity(intent)
                        navigated = true
                    }
                    else -> {
                        resetLoginButton()
                        Toast.makeText(this, getString(R.string.invalid_role), Toast.LENGTH_SHORT).show()
                    }
                }
                if (navigated) {
                    finish()
                }
            }
            .addOnFailureListener {
                resetLoginButton()
                Toast.makeText(this, getString(R.string.error_fetching_role), Toast.LENGTH_SHORT).show()
            }
    }

    private fun resetLoginButton() {
        val btnLogin = findViewById<Button>(R.id.btnLogin)
        btnLogin.isEnabled = true
        btnLogin.text = getString(R.string.sign_in)
    }
}
