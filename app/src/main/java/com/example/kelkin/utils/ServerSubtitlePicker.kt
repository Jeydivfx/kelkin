package com.example.kelkin.utils

import android.content.Context
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.text.TextWatcher
import android.text.Editable
import androidx.appcompat.app.AlertDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.net.URI

internal fun showServerSubtitlePicker(context: Context, scope: CoroutineScope, library: ServerSubtitleLibrary,
    movieUrl: String, isCurrent: () -> Boolean, registerOnly: ((ServerSubtitleEntry) -> Unit)? = null, selected: (File) -> Unit): AlertDialog {
    val root = MediaServerSettings(context).subtitleRoot
    val padding = (16 * context.resources.displayMetrics.density).toInt()
    val panel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(padding, padding, padding, padding)
    }
    val search = EditText(context).apply { hint = "جست‌وجو در این پوشه"; setSingleLine() }
    val status = TextView(context).apply { textSize = 12f; setPadding(0, padding / 2, 0, padding / 2) }
    val list = ListView(context)
    panel.addView(search); panel.addView(status)
    panel.addView(list, LinearLayout.LayoutParams(-1, (220 * context.resources.displayMetrics.density).toInt()))
    val dialog = AlertDialog.Builder(context).setTitle("زیرنویس‌های سرور")
        .setView(panel).setNegativeButton("بستن", null).create()
    var current = root
    var entries = emptyList<ServerSubtitleEntry>()
    var shown = emptyList<ServerSubtitleEntry>()
    var request: Job? = null
    fun render() {
        val query = search.text.toString().trim()
        shown = entries.filter { it.name.contains(query, ignoreCase = true) }
        list.adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1,
            shown.map { (if (it.folder) "📁 " else "") + it.name })
        if (entries.isNotEmpty()) status.text = "${shown.size} مورد · ${URI(current).path}"
    }
    fun load(url: String) {
        request?.cancel()
        current = url
        entries = emptyList(); render(); search.setText("")
        status.text = "در حال دریافت فهرست زیرنویس‌ها…"
        list.isEnabled = false
        request = scope.launch {
            try {
                val found = library.list(root, url)
                if (!dialog.isShowing || !isCurrent()) return@launch
                val parent = if (url != root) listOf(ServerSubtitleEntry("پوشهٔ بالاتر", URI(url).resolve("../").toString(), true)) else emptyList()
                entries = parent + found
                render()
                if (found.isEmpty()) status.text = "فایل SRT پیدا نشد. پوشه باید فهرست HTML یا index.json قابل خواندن داشته باشد."
                list.isEnabled = true
                if (entries.isNotEmpty() && com.example.kelkin.BuildConfig.IS_TV) { list.requestFocus(); list.setSelection(0) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                if (dialog.isShowing) status.text = "فهرست دریافت نشد؛ اتصال شبکه، مسیر پوشه و امکان نمایش فهرست فایل‌ها را بررسی کنید."
            }
        }
    }
    search.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { render() }
        override fun afterTextChanged(s: Editable?) = Unit
    })
    list.setOnItemClickListener { _, _, position, _ ->
        val entry = shown.getOrNull(position) ?: return@setOnItemClickListener
        if (!isCurrent()) { dialog.dismiss(); return@setOnItemClickListener }
        if (entry.folder) load(entry.url)
        else {
            if (registerOnly != null) {
                registerOnly(entry); dialog.dismiss(); return@setOnItemClickListener
            }
            list.isEnabled = false
            search.isEnabled = false
            status.text = "در حال دریافت و بررسی ${entry.name}…"
            request = scope.launch {
                try {
                    val file = library.download(entry, movieUrl)
                    if (dialog.isShowing && isCurrent()) { selected(file); dialog.dismiss() }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) {
                    if (dialog.isShowing) {
                        status.text = "دریافت ناموفق؛ فایل باید SRT معتبر، UTF-8 و کوچک‌تر از ۲ مگابایت باشد."
                        list.isEnabled = true; search.isEnabled = true
                    }
                }
            }
        }
    }
    dialog.setOnDismissListener { request?.cancel() }
    dialog.setOnShowListener { load(root) }
    dialog.show()
    return dialog
}
