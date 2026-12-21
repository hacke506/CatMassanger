package com.example.massanger

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class Register : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_register)
        val email = findViewById<EditText>(R.id.email)
        val password = findViewById<EditText>(R.id.password)
        val repeat = findViewById<EditText>(R.id.repeat_password)

        findViewById<TextView>(R.id.switch_form).setOnClickListener {
            startActivity(Intent(this, Login::class.java))
            finish()
        }
        findViewById<Button>(R.id.submit).setOnClickListener {
            val address = email.text.toString().trim()
            val secret = password.text.toString()
            when {
                !Patterns.EMAIL_ADDRESS.matcher(address).matches() ->
                    email.error = getString(R.string.invalid_email)
                secret.isBlank() -> password.error = getString(R.string.missing_password)
                secret != repeat.text.toString() -> repeat.error = getString(R.string.password_mismatch)
                else -> accountTask({ DemoAccounts.register(address, secret) }) { created ->
                    if (created) {
                        startActivity(Intent(this, Login::class.java).putExtra("email", address))
                        finish()
                    } else {
                        email.error = getString(R.string.duplicate_email)
                    }
                }
            }
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }
}
