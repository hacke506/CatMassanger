package com.example.massanger

import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AlertDialog

class Contacts : MessengerActivity(R.layout.activity_contacts, R.id.nav_contacts) {
    private var showAll = true
    private lateinit var directory: DirectoryList<Person>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        showAll = savedInstanceState?.getBoolean(DIRECTORY) ?: intent.getBooleanExtra(DIRECTORY, true)
        val toggle = findViewById<Button>(R.id.show_people)
        fun updateButton() = toggle.setText(if (showAll) R.string.my_contacts else R.string.all_people)
        updateButton()
        directory = DirectoryList(
            host = this,
            load = { query -> people(query, savedOnly = !showAll && query.isBlank()) },
            label = { (_, name, login) -> getString(R.string.person_with_login, name, login) },
            emptyLabel = { if (showAll) R.string.no_local_people else R.string.empty_contacts },
        ) { person -> showContact(person) }
        toggle.setOnClickListener {
            showAll = !showAll
            updateButton()
            directory.refresh()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::directory.isInitialized) directory.refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(DIRECTORY, showAll)
        super.onSaveInstanceState(outState)
    }

    private fun showContact(person: Person) {
        messagingTask({ saved(person.id) to blocked(person.id) }) { (saved, blocked) ->
            val labels = listOf(
                R.string.open_chat,
                if (saved) R.string.contact_remove else R.string.contact_add,
                if (blocked) R.string.unblock_contact else R.string.block_contact,
            )
            AlertDialog.Builder(this).setTitle(person.name)
                .setItems(labels.map { getString(it) }.toTypedArray()) { _, index ->
                    when (index) {
                        0 -> openConversation(person.id)
                        1 -> messagingTask({ setSaved(person.id, !saved) }) {
                            val message = if (saved) R.string.contact_remove else R.string.contact_saved
                            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                            directory.refresh()
                        }
                        2 -> messagingTask({ setBlocked(person.id, !blocked) }) { directory.refresh() }
                    }
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    companion object {
        internal const val DIRECTORY = "show_directory"
    }
}
