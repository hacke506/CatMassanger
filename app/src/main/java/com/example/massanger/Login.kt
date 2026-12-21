package com.example.massanger

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class Login : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)
        val identity = findViewById<EditText>(R.id.identity)
        val password = findViewById<EditText>(R.id.password)
        if (savedInstanceState == null) {
            intent.getStringExtra("email")?.let {
                identity.setText(it)
                password.requestFocus()
                Toast.makeText(this, R.string.registered, Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.switch_form).setOnClickListener {
            startActivity(Intent(this, Register::class.java))
            finish()
        }
        val submit = findViewById<Button>(R.id.submit)
        submit.setOnClickListener {
            val name = identity.text.toString().trim()
            val secret = password.text.toString()
            when {
                name.isBlank() -> identity.error = getString(R.string.missing_identity)
                secret.isBlank() -> password.error = getString(R.string.missing_password)
                else -> accountTask({ DemoAccounts.login(name, secret) }) { result ->
                    when (result) {
                        DemoAccounts.Result.BLOCKED -> identity.error = getString(R.string.banned)
                        DemoAccounts.Result.NEED_EMAIL -> identity.error = getString(R.string.use_email)
                        DemoAccounts.Result.INVALID -> password.error = getString(R.string.invalid_credentials)
                        DemoAccounts.Result.SUCCESS -> {
                            startActivity(Intent(this, MainApp::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            })
                        }
                    }
                }
            }
        }

        password.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE && submit.isEnabled) {
                submit.performClick()
                true
            } else false
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }
}
