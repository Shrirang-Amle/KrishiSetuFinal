package com.example.krishisetuapp

import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class RegisterActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    override fun onCreate(savedInstanceState: Bundle?) {
        LanguageManager.applySavedLanguage(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        val name = findViewById<EditText>(R.id.etName)
        val phone = findViewById<EditText>(R.id.etPhone)
        val village = findViewById<EditText>(R.id.etVillage)
        val email = findViewById<EditText>(R.id.etEmail)
        val password = findViewById<EditText>(R.id.etPassword)
        val confirmPassword = findViewById<EditText>(R.id.etConfirmPassword)
        val registerBtn = findViewById<Button>(R.id.btnRegister)
        val btnLanguage = findViewById<Button>(R.id.btnLanguage)
        val tvLogin = findViewById<TextView>(R.id.tvLogin)

        btnLanguage.setOnClickListener {
            showLanguagePicker()
        }

        registerBtn.setOnClickListener {

            val userName = name.text.toString().trim()
            val userPhone = phone.text.toString().trim()
            val userVillage = village.text.toString().trim()
            val userEmail = email.text.toString().trim()
            val userPass = password.text.toString().trim()
            val userConfirmPass = confirmPassword.text.toString().trim()

            // 🔥 Validation
            if (userName.isEmpty() || userPhone.isEmpty() ||
                userVillage.isEmpty() || userEmail.isEmpty() ||
                userPass.isEmpty() || userConfirmPass.isEmpty()) {

                Toast.makeText(this, getString(R.string.all_fields_required), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (userPass.length < 6) {
                Toast.makeText(this, getString(R.string.password_min_length), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (userPass != userConfirmPass) {
                Toast.makeText(this, getString(R.string.passwords_do_not_match), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            registerBtn.isEnabled = false
            registerBtn.text = getString(R.string.creating_account)

            // 🔐 Create user in Firebase Auth
            auth.createUserWithEmailAndPassword(userEmail, userPass)
                .addOnSuccessListener { result ->

                    val uid = result.user!!.uid

                    // 🔥 Save full details in Firestore
                    val userData = hashMapOf(
                        "uid" to uid,
                        "name" to userName,
                        "phone" to userPhone,
                        "village" to userVillage,
                        "email" to userEmail,
                        "role" to "farmer",   // everyone becomes farmer
                        "createdAt" to System.currentTimeMillis()
                    )

                    db.collection("users").document(uid)
                        .set(userData)
                        .addOnSuccessListener {
                            Toast.makeText(this, getString(R.string.registered_successfully), Toast.LENGTH_SHORT).show()
                            startActivity(Intent(this, LoginActivity::class.java))
                            finish()
                        }
                        .addOnFailureListener { e ->
                            resetRegisterButton()
                            Toast.makeText(this, getString(R.string.firestore_error, e.message ?: ""), Toast.LENGTH_LONG).show()
                        }
                }
                .addOnFailureListener { e ->
                    resetRegisterButton()
                    Toast.makeText(this, getString(R.string.auth_error, e.message ?: ""), Toast.LENGTH_LONG).show()
                }
        }

        tvLogin.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    private fun resetRegisterButton() {
        val registerBtn = findViewById<Button>(R.id.btnRegister)
        registerBtn.isEnabled = true
        registerBtn.text = getString(R.string.create_account)
    }
}
