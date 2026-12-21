package com.example.massanger

import android.content.Intent
import android.os.Bundle
import android.widget.Button

class MainApp : MessengerActivity(R.layout.activity_main_app, R.id.nav_chats) {
    private lateinit var directory: DirectoryList<ChatRow>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        directory = DirectoryList(this, { query -> chatSearch(query) }, { row ->
            val snippet = row.latest?.replace('\n', ' ')?.take(100) ?: getString(R.string.open_chat)
            val unread = if (row.unread == 0) "" else " · " + getString(R.string.unread_count, row.unread)
            val name = getString(R.string.person_with_login, row.person.name, row.person.login)
            "$name$unread\n$snippet"
        }) { openConversation(it.person.id) }
        findViewById<Button>(R.id.show_people).setOnClickListener {
            startActivity(Intent(this, Contacts::class.java).putExtra(Contacts.DIRECTORY, true))
        }
    }

    override fun onResume() {
        super.onResume()
        if (::directory.isInitialized) directory.refresh()
    }
}
