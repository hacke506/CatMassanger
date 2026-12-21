package com.example.massanger

import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AvatarDraft : ViewModel() {
    var bytes: ByteArray? = null
}

class Profile : MessengerActivity(R.layout.activity_profile, R.id.nav_profile) {
    private val draft by viewModels<AvatarDraft>()
    private val picker = registerForActivityResult(PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        val save = findViewById<Button>(R.id.submit)
        val choose = findViewById<Button>(R.id.choose_photo)
        save.isEnabled = false
        choose.isEnabled = false
        lifecycleScope.launch {
            try {
                draft.bytes = withContext(Dispatchers.IO) { contentResolver.avatarBytes(uri) }
                showAvatar(draft.bytes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GifImage) {
                notifyUser(R.string.gif_error)
            } catch (e: Exception) {
                notifyUser(R.string.photo_error)
            } finally {
                save.isEnabled = true
                choose.isEnabled = true
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val user = DemoAccounts.current ?: return
        val nickname = findViewById<EditText>(R.id.nickname)
        val phone = findViewById<EditText>(R.id.phone)
        val email = findViewById<EditText>(R.id.email)
        val login = findViewById<android.widget.TextView>(R.id.profile_login)
        login.text = getString(R.string.profile_login_label, user.email.loginFromEmail())
        bindModeration()
        nickname.setText(user.nickname)
        phone.setText(user.phone)
        email.setText(user.email)
        showAvatar(draft.bytes ?: user.avatar)

        findViewById<Button>(R.id.choose_photo).setOnClickListener {
            picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        }
        findViewById<Button>(R.id.submit).setOnClickListener {
            val current = DemoAccounts.current ?: return@setOnClickListener
            val updated = UserProfile(email.text.toString().trim(), nickname.text.toString().trim(),
                phone.text.toString().trim(), draft.bytes ?: current.avatar)
            when {
                updated.nickname.isBlank() -> nickname.error = getString(R.string.missing_nick)
                !Patterns.EMAIL_ADDRESS.matcher(updated.email).matches() ->
                    email.error = getString(R.string.invalid_email)
                else -> accountTask({ DemoAccounts.update(current, updated) }) { saved ->
                    if (saved) {
                        login.text = getString(R.string.profile_login_label, updated.email.lowercase().loginFromEmail())
                        notifyUser(R.string.saved)
                    } else email.error = getString(R.string.duplicate_email)
                }
            }
        }
        findViewById<Button>(R.id.logout).setOnClickListener {
            DemoAccounts.logout()
            openLogin()
        }
    }

    private fun showAvatar(bytes: ByteArray?) {
        if (bytes == null) return
        findViewById<ImageView>(R.id.avatar).setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
    }

    private fun notifyUser(message: Int) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
