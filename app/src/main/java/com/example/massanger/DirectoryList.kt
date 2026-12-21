package com.example.massanger

import android.content.Intent
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.SearchView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class DirectoryList<T>(
    private val host: AppCompatActivity,
    private val load: MessagingStore.(String) -> List<T>,
    private val label: (T) -> String,
    private val emptyLabel: (() -> Int)? = null,
    select: (T) -> Unit
) {
    private val search = host.findViewById<SearchView>(R.id.search)
    private val list = host.findViewById<ListView>(R.id.people_list)
    private val empty = host.findViewById<TextView>(R.id.empty_message)
    private val initial = empty.text
    private var job: Job? = null
    private var rows = emptyList<T>()

    init {
        list.setOnItemClickListener { _, _, index, _ -> select(rows[index]) }
        search.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextChange(text: String): Boolean {
                refresh()
                return true
            }

            override fun onQueryTextSubmit(text: String): Boolean {
                search.clearFocus()
                return true
            }
        })
    }

    fun refresh() {
        job?.cancel()
        val query = search.query.toString().trim()
        job = host.messagingTask({ load(query) }) { result ->
            rows = result
            list.adapter = ArrayAdapter(host, android.R.layout.simple_list_item_1, rows.map(label))
            empty.text = if (query.isBlank()) {
                emptyLabel?.invoke()?.let(host::getString) ?: initial
            } else host.getString(R.string.no_results)
            empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        }
    }
}

internal fun AppCompatActivity.openConversation(peer: String) {
    startActivity(Intent(this, Conversation::class.java).putExtra(Conversation.PEER, peer))
}

internal fun <T> AppCompatActivity.messagingTask(
    work: MessagingStore.() -> T,
    done: (T) -> Unit
): Job = lifecycleScope.launch {
    val account = DemoAccounts.currentAccountId() ?: return@launch
    val result = try {
        withContext(Dispatchers.IO) {
            val helper = LocalAccounts.shared(applicationContext)
            MessagingStore(helper.writableDatabase, account).work()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Toast.makeText(this@messagingTask, R.string.storage_error, Toast.LENGTH_SHORT).show()
        return@launch
    }
    if (!isFinishing && DemoAccounts.currentAccountId() == account) done(result)
}
