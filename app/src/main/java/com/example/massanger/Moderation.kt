package com.example.massanger

import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog

private val Role.label: Int get() = when (this) {
    Role.ADMIN -> R.string.role_admin
    Role.MODERATOR -> R.string.role_moderator
    Role.USER -> R.string.role_user
}

internal fun Profile.bindModeration() {
    val role = DemoAccounts.role()
    findViewById<TextView>(R.id.profile_role).setText(role.label)
    if (role == Role.USER) return
    val manage = findViewById<Button>(R.id.manage_users)
    manage.visibility = View.VISIBLE
    manage.setOnClickListener {
        val members = DemoAccounts.members()
        val dialog = AlertDialog.Builder(this).setTitle(R.string.manage_users)
        if (members.isEmpty()) dialog.setMessage(R.string.no_targets)
        else {
            val names = members.map {
                val status = if (it.blocked) " · " + getString(R.string.banned) else ""
                "${it.name} · ${getString(it.role.label)} · #${it.id.take(6)}$status"
            }
            dialog.setItems(names.toTypedArray()) { _, index -> actions(members[index]) }
        }
        dialog.setNegativeButton(android.R.string.cancel, null).show()
    }
}

private fun Profile.actions(member: Member) {
    val options = linkedMapOf<Int, Action?>()
    if (member.blocked) {
        options[R.string.unban] = Action.UNBAN
    } else {
        options[R.string.ban_day] = Action.BAN_DAY
        options[R.string.ban_forever] = Action.BAN_PERMANENT
        if (DemoAccounts.role() == Role.ADMIN) options[R.string.assign_role] = null
    }
    AlertDialog.Builder(this).setTitle(member.name)
        .setItems(options.keys.map { getString(it) }.toTypedArray()) { _, index ->
            val option = options.entries.elementAt(index)
            val action = option.value
            if (action == null) chooseRole(member) else confirm(member, option.key, action)
        }.show()
}

private fun Profile.chooseRole(member: Member) {
    val roles = Role.entries.filter { it != member.role }
    AlertDialog.Builder(this).setTitle(R.string.assign_role)
        .setItems(roles.map { getString(it.label) }.toTypedArray()) { _, index ->
            val role = roles[index]
            val action = when (role) {
                Role.USER -> Action.MAKE_USER
                Role.MODERATOR -> Action.MAKE_MODERATOR
                Role.ADMIN -> Action.MAKE_ADMIN
            }
            confirm(member, role.label, action)
        }.show()
}

private fun Profile.confirm(member: Member, label: Int, action: Action) {
    AlertDialog.Builder(this).setTitle(member.name + " · #" + member.id.take(6))
        .setMessage(label)
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(R.string.confirm_action) { _, _ ->
            accountTask({ DemoAccounts.moderate(member.id, action) }) { ok ->
                val message = if (ok) R.string.action_saved else R.string.access_denied
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        }.show()
}
