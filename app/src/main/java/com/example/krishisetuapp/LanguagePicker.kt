package com.example.krishisetuapp

import android.app.Activity
import androidx.appcompat.app.AlertDialog

fun Activity.showLanguagePicker() {
    val labels = arrayOf(
        getString(R.string.language_english),
        getString(R.string.language_hindi),
        getString(R.string.language_marathi)
    )
    val codes = arrayOf(
        LanguageManager.ENGLISH,
        LanguageManager.HINDI,
        LanguageManager.MARATHI
    )
    val current = LanguageManager.getSavedLanguage(this)
    val selectedIndex = codes.indexOf(current).coerceAtLeast(0)

    AlertDialog.Builder(this)
        .setTitle(R.string.language_dialog_title)
        .setSingleChoiceItems(labels, selectedIndex) { dialog, which ->
            LanguageManager.setLanguage(this, codes[which])
            dialog.dismiss()
            recreate()
        }
        .show()
}
