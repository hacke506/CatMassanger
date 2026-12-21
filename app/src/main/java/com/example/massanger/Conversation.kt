package com.example.massanger

import android.content.res.ColorStateList
import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.google.android.material.color.MaterialColors
import java.util.Date

class Conversation : AppCompatActivity() {
    private lateinit var peer: String
    private lateinit var rows: ListView
    private lateinit var input: EditText
    private lateinit var sendButton: Button
    private lateinit var older: Button
    private var messages = emptyList<ChatMessage>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val recipient = intent.getStringExtra(PEER)
        if (recipient == null || DemoAccounts.currentAccountId() == null) {
            finish()
            return
        }
        peer = recipient
        enableEdgeToEdge()
        setContentView(R.layout.activity_conversation)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val padding = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom)
            insets
        }
        rows = findViewById(R.id.chat_messages)
        input = findViewById(R.id.message_body)
        sendButton = findViewById(R.id.send_message)
        older = findViewById(R.id.older_messages)
        findViewById<Button>(R.id.chat_back).setOnClickListener { finish() }
        sendButton.isEnabled = false
        sendButton.setOnClickListener { send() }
        older.setOnClickListener { loadOlder() }
        rows.setOnItemLongClickListener { _, _, index, _ ->
            val message = messages.getOrNull(index) ?: return@setOnItemLongClickListener false
            if (message.mine) messageActions(message)
            message.mine
        }
        refresh()
    }

    private fun refresh() {
        older.isEnabled = false
        messagingTask({
            val person = person(peer)
            person to if (person == null) emptyList() else messages(peer, null)
        }) { (person, page) ->
            if (person == null) {
                findViewById<TextView>(R.id.empty_thread).setText(R.string.chat_missing)
            } else {
                findViewById<TextView>(R.id.chat_title).text = person.name
                show(page, page.lastIndex, page.size == PAGE_SIZE)
                sendButton.isEnabled = true
            }
        }.invokeOnCompletion { runOnUiThread { older.isEnabled = true } }
    }

    private fun loadOlder() {
        val first = messages.firstOrNull() ?: return
        older.isEnabled = false
        messagingTask({ messages(peer, first.id) }) { page ->
            show(page + messages, page.size, page.size == PAGE_SIZE)
        }.invokeOnCompletion { runOnUiThread { older.isEnabled = true } }
    }

    private fun show(page: List<ChatMessage>, position: Int, hasOlder: Boolean) {
        messages = page
        older.isVisible = hasOlder
        findViewById<TextView>(R.id.empty_thread).isVisible = page.isEmpty()
        rows.adapter = MessageAdapter(page)
        if (position >= 0) rows.setSelection(position)
    }

    private inner class MessageAdapter(page: List<ChatMessage>) :
        ArrayAdapter<ChatMessage>(this@Conversation, R.layout.item_chat_message, page) {

        private val time = DateFormat.getTimeFormat(this@Conversation)
        private val date = DateFormat.getDateFormat(this@Conversation)

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = convertView ?: layoutInflater.inflate(R.layout.item_chat_message, parent, false)
            val message = requireNotNull(getItem(position))
            val bubble = row.findViewById<LinearLayout>(R.id.message_bubble)
            val body = row.findViewById<TextView>(R.id.bubble_body)
            val timestamp = row.findViewById<TextView>(R.id.bubble_time)
            val available = parent.width - parent.paddingStart - parent.paddingEnd
            val density = resources.displayMetrics.density
            val width = if (available > 0) (available * 0.78f).toInt() else (230 * density).toInt()
            val textWidth = (width.coerceAtMost((460 * density).toInt()) -
                bubble.paddingStart - bubble.paddingEnd).coerceAtLeast(1)
            body.maxWidth = textWidth
            timestamp.maxWidth = textWidth

            val params = bubble.layoutParams as FrameLayout.LayoutParams
            params.gravity = if (message.mine) Gravity.END else Gravity.START
            bubble.layoutParams = params

            val background = if (message.mine) com.google.android.material.R.attr.colorPrimaryContainer
                else com.google.android.material.R.attr.colorSurfaceContainerHigh
            val foreground = if (message.mine) com.google.android.material.R.attr.colorOnPrimaryContainer
                else com.google.android.material.R.attr.colorOnSurface
            bubble.backgroundTintList = ColorStateList.valueOf(MaterialColors.getColor(bubble, background))
            body.setTextColor(MaterialColors.getColor(body, foreground))
            timestamp.setTextColor(MaterialColors.getColor(timestamp,
                if (message.mine) foreground else com.google.android.material.R.attr.colorOnSurfaceVariant))

            body.text = message.body
            val sent = Date(message.sentAt)
            val stamp = time.format(sent)
            val detail = if (DateUtils.isToday(message.sentAt)) stamp else "${date.format(sent)} · $stamp"
            timestamp.text = if (message.edited) getString(R.string.edited_message, detail) else detail
            return row
        }
    }

    private fun send() {
        val original = input.text.toString()
        val body = original.trim()
        if (body.isEmpty()) return
        sendButton.isEnabled = false
        messagingTask({ send(peer, body) }) { sent ->
            if (sent) {
                if (input.text.toString() == original) input.text.clear()
                refresh()
            } else input.error = getString(R.string.message_unavailable)
        }.invokeOnCompletion { runOnUiThread { sendButton.isEnabled = true } }
    }

    private fun messageActions(message: ChatMessage) {
        val labels = listOf(getString(R.string.edit_message), getString(R.string.delete_message))
        AlertDialog.Builder(this).setItems(labels.toTypedArray()) { _, index ->
            if (index == 0) editMessage(message)
            else AlertDialog.Builder(this).setMessage(R.string.delete_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    messagingTask({ delete(peer, message.id) }) { refresh() }
                }.show()
        }.show()
    }

    private fun editMessage(message: ChatMessage) {
        val field = EditText(this).apply {
            filters = arrayOf(InputFilter.LengthFilter(2000))
            setText(message.body)
            setSelection(length())
        }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.edit_message).setView(field)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.save_profile, null).create()
        dialog.setOnShowListener {
            val save = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            save.setOnClickListener {
                val body = field.text.toString().trim()
                if (body.isEmpty()) {
                    field.error = getString(R.string.message_hint)
                    return@setOnClickListener
                }
                save.isEnabled = false
                messagingTask({ edit(peer, message.id, body) }) { changed ->
                    if (changed) {
                        dialog.dismiss()
                        refresh()
                    } else field.error = getString(R.string.message_unavailable)
                }.invokeOnCompletion { runOnUiThread { save.isEnabled = true } }
            }
        }
        dialog.show()
    }

    companion object {
        internal const val PEER = "conversation_peer"
        private const val PAGE_SIZE = 100
    }
}
