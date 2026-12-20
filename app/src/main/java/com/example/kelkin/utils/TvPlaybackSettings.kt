package com.example.kelkin.utils

import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListView
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.DefaultTrackNameProvider
import androidx.media3.ui.PlayerView
import androidx.media3.ui.R as PlayerUi
import com.example.kelkin.R
import java.util.Locale

@OptIn(UnstableApi::class)
internal fun showTvPlaybackSettings(anchor: View, view: PlayerView, player: Player, isCurrent: () -> Boolean) {
    val context = anchor.context
    showPlaybackPopup(anchor, view, listOf(context.getString(R.string.tv_audio_tracks), context.getString(R.string.tv_playback_speed))) { index ->
        if (!isCurrent()) return@showPlaybackPopup
        if (index == 0) showTvAudioTracks(anchor, view, player, isCurrent)
        else {
            val speeds = listOf(.25f, .5f, .75f, 1f, 1.25f, 1.5f, 2f)
            showPlaybackPopup(anchor, view, speeds.map { "${it}×" }, speeds.indexOf(player.playbackParameters.speed)) { choice ->
                if (isCurrent()) player.setPlaybackSpeed(speeds[choice])
            }
        }
    }
}

/** Uses Media3's own row layout and checkmark, with our unfiltered audio entries. */
@OptIn(UnstableApi::class)
private fun showPlaybackPopup(anchor: View, view: PlayerView, labels: List<String>, checked: Int = -1, select: (Int) -> Unit) {
    if (!anchor.isShown || !anchor.isAttachedToWindow) return
    val context = anchor.context
    val inflater = LayoutInflater.from(context)
    val rowHeight = context.resources.getDimensionPixelSize(PlayerUi.dimen.exo_settings_height)
    val list = ListView(context).apply {
        divider = null
        setPadding(0, 0, 0, 0)
        adapter = object : BaseAdapter() {
            override fun getCount() = labels.size
            override fun getItem(position: Int) = labels[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, recycled: View?, parent: ViewGroup): View {
                val row = recycled ?: inflater.inflate(PlayerUi.layout.exo_styled_sub_settings_list_item, parent, false)
                row.findViewById<TextView>(PlayerUi.id.exo_text).apply {
                    text = labels[position]
                    isSingleLine = true
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }
                row.findViewById<View>(PlayerUi.id.exo_check).visibility = if (position == checked) View.VISIBLE else View.INVISIBLE
                return row
            }
        }
    }
    val width = (context.resources.getDimensionPixelSize(PlayerUi.dimen.exo_setting_width) * 1.5f).toInt()
    val height = (rowHeight * labels.size).coerceAtMost((view.height / 2).coerceAtLeast(rowHeight))
    val popup = PopupWindow(list, width, height, true).apply {
        setBackgroundDrawable(ColorDrawable(0xD9000000.toInt()))
        isOutsideTouchable = true
        inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
    }
    val timeout = view.controllerShowTimeoutMs
    view.controllerShowTimeoutMs = 0
    popup.setOnDismissListener { view.controllerShowTimeoutMs = timeout }
    list.setOnItemClickListener { _, _, position, _ ->
        popup.dismiss()
        select(position)
    }
    popup.showAsDropDown(anchor, 0, -height - anchor.height, Gravity.RIGHT)
    list.requestFocus()
    list.setSelection(checked.coerceAtLeast(0))
}

private data class PlaybackTrack(val group: Tracks.Group, val index: Int) {
    val format get() = group.getTrackFormat(index)
}

private fun Player.tracksOfType(type: Int) = currentTracks.groups.filter { it.type == type }
    .flatMap { group -> (0 until group.length).map { PlaybackTrack(group, it) } }

private fun languageCode(language: String?): String = when (val code = language.orEmpty().lowercase(Locale.ROOT).substringBefore('-')) {
    "fas", "per", "pes" -> "fa"
    "eng" -> "en"
    else -> code
}

@OptIn(UnstableApi::class)
internal fun showTvSubtitleTracks(anchor: View, view: PlayerView, player: Player, isCurrent: () -> Boolean,
    registeredSubtitle: (() -> Unit)? = null, chooseServerSubtitle: (() -> Unit)? = null) {
    val context = anchor.context
    val tracks = player.tracksOfType(C.TRACK_TYPE_TEXT)
    val languages = tracks.map { languageCode(it.format.language) }
    val totals = languages.groupingBy { it }.eachCount()
    val counts = mutableMapOf<String, Int>()
    val persian = Locale.forLanguageTag("fa")
    val labels = tracks.mapIndexed { position, track ->
        val code = languages[position]
        val count = (counts[code] ?: 0) + 1
        counts[code] = count
        val name = when (code) {
            "fa" -> "فارسی"
            "en" -> "انگلیسی"
            "", "und" -> context.getString(R.string.tv_subtitle_track_number, position + 1)
            else -> Locale.forLanguageTag(code).getDisplayLanguage(persian).ifBlank { code }
        }
        val numbered = if (code.isNotEmpty() && code != "und" && totals.getValue(code) > 1) "$name $count" else name
        val label = track.format.label?.takeIf { it.isNotBlank() && !numbered.contains(it, ignoreCase = true) }
        val description = listOfNotNull(numbered, label).joinToString(" · ")
        if (track.group.isTrackSupported(track.index)) description
        else context.getString(R.string.tv_track_unsupported_label, description)
    }
    val selected = if (C.TRACK_TYPE_TEXT in player.trackSelectionParameters.disabledTrackTypes) -1
    else tracks.indexOfFirst { it.group.isTrackSelected(it.index) }
    val options = listOf(context.getString(R.string.tv_subtitle_none)) + labels +
        (if (registeredSubtitle != null) listOf("فارسی — ثبت‌شده توسط مدیر") else emptyList()) +
        if (chooseServerSubtitle != null) listOf("انتخاب زیرنویس از سرور…") else emptyList()
    showPlaybackPopup(anchor, view, options, selected + 1) { choice ->
        if (!isCurrent()) return@showPlaybackPopup
        if (registeredSubtitle != null && choice == labels.size + 1) {
            registeredSubtitle(); return@showPlaybackPopup
        }
        if (chooseServerSubtitle != null && choice == options.lastIndex) {
            chooseServerSubtitle(); return@showPlaybackPopup
        }
        val builder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setIgnoredTextSelectionFlags(0)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, choice == 0)
        if (choice != 0) {
            val (group, index) = tracks[choice - 1]
            val current = player.currentTracks.groups.firstOrNull { it.mediaTrackGroup == group.mediaTrackGroup }
            if (current == null || !current.isTrackSupported(index)) {
                Toast.makeText(context, R.string.tv_subtitle_unavailable, Toast.LENGTH_SHORT).show()
                return@showPlaybackPopup
            }
            builder.setOverrideForType(TrackSelectionOverride(current.mediaTrackGroup, listOf(index)))
        }
        player.trackSelectionParameters = builder.build()
        if (choice == 0) view.subtitleView?.setCues(emptyList())
    }
}

@OptIn(UnstableApi::class)
private fun showTvAudioTracks(anchor: View, view: PlayerView, player: Player, isCurrent: () -> Boolean) {
    val context = anchor.context
    val tracks = player.tracksOfType(C.TRACK_TYPE_AUDIO)
    if (tracks.isEmpty()) {
        Toast.makeText(context, R.string.tv_no_audio_tracks, Toast.LENGTH_SHORT).show()
        return
    }
    val names = DefaultTrackNameProvider(context.resources)
    val languageCounts = mutableMapOf<String, Int>()
    val labels = tracks.mapIndexed { position, (group, index) ->
        val format = group.getTrackFormat(index)
        val language = languageCode(format.language)
        val count = (languageCounts[language] ?: 0) + 1
        languageCounts[language] = count
        val name = when (language) {
            "fa" -> "فارسی $count"
            "en" -> "انگلیسی $count"
            "", "und" -> context.getString(R.string.tv_audio_track_number, position + 1)
            else -> "${names.getTrackName(format)} · $count"
        }
        val label = format.label?.takeIf { it.isNotBlank() && !name.contains(it, ignoreCase = true) }
        val description = listOfNotNull(name, label).joinToString(" · ")
        if (group.isTrackSupported(index, true)) description
        else context.getString(R.string.tv_audio_unsupported_label, description)
    }
    val parameters = player.trackSelectionParameters
    val overrideIndex = tracks.indexOfFirst { (group, index) ->
        parameters.overrides[group.mediaTrackGroup]?.trackIndices?.contains(index) == true
    }
    val playingIndex = tracks.indexOfFirst { (group, index) -> group.isTrackSelected(index) }
    val auto = labels.getOrNull(playingIndex)?.let { context.getString(R.string.tv_audio_auto_current, it) }
        ?: context.getString(R.string.tv_audio_auto)
    showPlaybackPopup(anchor, view, listOf(auto) + labels, overrideIndex + 1) { choice ->
            if (!isCurrent()) return@showPlaybackPopup
            val builder = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            if (choice == 0) builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            else {
                val (group, index) = tracks[choice - 1]
                val current = player.currentTracks.groups.firstOrNull { it.mediaTrackGroup == group.mediaTrackGroup }
                if (current == null || !current.isTrackSupported(index, true)) {
                    Toast.makeText(context, R.string.tv_audio_unavailable, Toast.LENGTH_SHORT).show()
                    return@showPlaybackPopup
                }
                builder.setOverrideForType(TrackSelectionOverride(current.mediaTrackGroup, listOf(index)))
            }
            player.trackSelectionParameters = builder.build()
    }
}
