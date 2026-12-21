package com.example.massanger

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.SearchView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

abstract class MessengerActivity(private val layout: Int, private val selected: Int) : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (DemoAccounts.current == null) {
            openLogin()
            return
        }
        enableEdgeToEdge()
        setContentView(layout)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        val screens = mapOf(
            R.id.nav_chats to MainApp::class.java,
            R.id.nav_calls to Calls::class.java,
            R.id.nav_contacts to Contacts::class.java,
            R.id.nav_profile to Profile::class.java
        )
        for ((id, screen) in screens) {
            val button = findViewById<Button>(id)
            button.isSelected = id == selected
            if (id == selected) {
                button.setTypeface(button.typeface, android.graphics.Typeface.BOLD)
                continue
            }
            button.setOnClickListener {
                if (id != R.id.nav_chats) startActivity(Intent(this, screen))
                if (selected != R.id.nav_chats) finish()
            }
        }
        if (selected == R.id.nav_chats || selected == R.id.nav_contacts) return
        val search = findViewById<SearchView>(R.id.search) ?: return
        val message = findViewById<TextView>(R.id.empty_message)
        val empty = message.text
        search.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextChange(text: String): Boolean {
                message.text = if (text.isBlank()) empty else getString(R.string.no_results)
                return true
            }

            override fun onQueryTextSubmit(text: String): Boolean {
                search.clearFocus()
                return true
            }
        })
    }

    protected fun openLogin() {
        startActivity(Intent(this, Login::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }
}
