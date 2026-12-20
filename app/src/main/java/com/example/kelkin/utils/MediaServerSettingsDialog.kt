package com.example.kelkin.utils

import android.content.Context
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import java.net.URI

internal fun showMediaServerSettings(context: Context, updated: () -> Unit) {
    val settings = MediaServerSettings(context)
    val padding = (20 * context.resources.displayMetrics.density).toInt()
    val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
        setPadding(padding, padding, padding, padding)
    }
    val toggle = Switch(context).apply { text = "استفاده از شبکهٔ محلی روی این دستگاه"; isChecked = settings.local }
    content.addView(toggle)
    content.addView(TextView(context).apply {
        text = "در خانه و روی شبکهٔ سرور روشن کنید؛ بیرون از خانه خاموش باشد و Tailscale متصل باشد. لینک‌های آرشیو تغییر نمی‌کنند."
        setPadding(0, padding / 2, 0, padding / 2)
    })
    val origin = EditText(context).apply { setText(settings.localOrigin); hint = "آدرس محلی سرور"; inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI; setSingleLine() }
    content.addView(TextView(context).apply { text = "آدرس محلی سرور" }); content.addView(origin)
    val path = EditText(context).apply { setText(settings.subtitlePath); hint = "/files/Subtitles/"; setSingleLine() }
    content.addView(TextView(context).apply { text = "مسیر پوشهٔ زیرنویس (نسبت به سرور)" }); content.addView(path)
    val dialog = AlertDialog.Builder(context).setTitle("اتصال به سرور فیلم")
        .setView(content).setPositiveButton("ذخیره", null).setNegativeButton("انصراف", null).create()
    dialog.setOnShowListener {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val url = origin.text.toString().trim()
            val uri = runCatching { URI(url) }.getOrNull()
            if (uri == null || uri.scheme !in listOf("http", "https") || uri.host.isNullOrBlank() || uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null || uri.path.orEmpty().trim('/').isNotEmpty()) {
                origin.error = "فقط آدرس اصلی سرور؛ مثل http://192.168.14.3:8080/"; origin.requestFocus(); return@setOnClickListener
            }
            val folder = path.text.toString().trim().let { "/${it.trim('/')}/" }
            val folderUri = runCatching { URI(folder) }.getOrNull()
            if (folder == "//" || folderUri == null || folderUri.rawAuthority != null || folderUri.rawQuery != null || folderUri.rawFragment != null || folderUri.normalize().path != folderUri.path) {
                path.error = "مسیر معتبر پوشه را وارد کنید؛ مثلاً /files/Subtitles/"; path.requestFocus(); return@setOnClickListener
            }
            settings.save(toggle.isChecked, url.trimEnd('/') + "/", folder)
            updated(); dialog.dismiss()
        }
    }
    dialog.show()
}
