package io.github.lenchobel.beatveil.android

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.lenchobel.beatveil.core.AppProfile
import io.github.lenchobel.beatveil.core.DefaultProfiles
import io.github.lenchobel.beatveil.core.MuteMarker
import io.github.lenchobel.beatveil.core.Observable
import io.github.lenchobel.beatveil.core.ProfileTier
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Remembers on disk that we muted, so a crash can never leave the phone silent. */
class PrefsMuteMarker(context: Context) : MuteMarker {
    private val prefs: SharedPreferences = context.getSharedPreferences("beatveil_state", Context.MODE_PRIVATE)

    @SuppressLint("ApplySharedPref")
    override fun save(savedIndex: Int) {
        // commit, not apply: it must hit disk before we mute
        prefs.edit(commit = true) { putInt(KEY, savedIndex) }
    }

    override fun clear() {
        prefs.edit { remove(KEY) }
    }

    override fun savedIndex(): Int? = if (prefs.contains(KEY)) prefs.getInt(KEY, -1).takeIf { it >= 0 } else null

    private companion object {
        const val KEY = "muted_saved_index"
    }
}

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("beatveil_settings", Context.MODE_PRIVATE)

    val telegramJoined = Observable(prefs.getBoolean("telegram_joined", false))
    val masterEnabled = Observable(prefs.getBoolean("master", true))
    val unmuteDelayMs = Observable(prefs.getInt("unmute_delay_ms", 400))
    val fadeMs = Observable(prefs.getInt("fade_ms", 400))
    val remoteGuard = Observable(prefs.getBoolean("remote_guard", true))
    val watchdogMin = Observable(prefs.getInt("watchdog_min", 3))
    val observeAll = Observable(prefs.getBoolean("observe_all", false))
    val zeroLeak = Observable(prefs.getBoolean("zero_leak", true))
    val edgeLeadMs = Observable(prefs.getInt("edge_lead_ms", 3000))
    val devMode = Observable(prefs.getBoolean("dev_mode", false))
    val logSongNames = Observable(prefs.getBoolean("log_song_names", false))
    val shizukuNeedsReconnect = Observable(prefs.getBoolean("shizuku_needs_reconnect", false))
    val notifyPermissionAsked = Observable(prefs.getBoolean("notify_permission_asked", false))
    val enabledPackages = Observable<Set<String>>(loadEnabled())
    val customProfiles = Observable<List<AppProfile>>(loadCustom())

    fun setTelegramJoined(on: Boolean) {
        prefs.edit { putBoolean("telegram_joined", on) }
        telegramJoined.set(on)
    }

    fun setMaster(on: Boolean) { prefs.edit { putBoolean("master", on) }; masterEnabled.set(on) }
    fun setUnmuteDelay(ms: Int) { prefs.edit { putInt("unmute_delay_ms", ms) }; unmuteDelayMs.set(ms) }
    fun setFade(ms: Int) { prefs.edit { putInt("fade_ms", ms) }; fadeMs.set(ms) }
    fun setRemoteGuard(on: Boolean) { prefs.edit { putBoolean("remote_guard", on) }; remoteGuard.set(on) }
    fun setWatchdogMin(min: Int) { prefs.edit { putInt("watchdog_min", min) }; watchdogMin.set(min) }
    fun setObserveAll(on: Boolean) { prefs.edit { putBoolean("observe_all", on) }; observeAll.set(on) }
    fun setZeroLeak(on: Boolean) { prefs.edit { putBoolean("zero_leak", on) }; zeroLeak.set(on) }
    fun setEdgeLead(ms: Int) { prefs.edit { putInt("edge_lead_ms", ms) }; edgeLeadMs.set(ms) }
    fun setDevMode(on: Boolean) { prefs.edit { putBoolean("dev_mode", on) }; devMode.set(on) }
    fun setLogSongNames(on: Boolean) { prefs.edit { putBoolean("log_song_names", on) }; logSongNames.set(on) }
    fun setShizukuNeedsReconnect(on: Boolean) {
        prefs.edit { putBoolean("shizuku_needs_reconnect", on) }
        shizukuNeedsReconnect.set(on)
    }
    fun setNotifyPermissionAsked(on: Boolean) {
        prefs.edit { putBoolean("notify_permission_asked", on) }
        notifyPermissionAsked.set(on)
    }

    fun setEnabled(pkg: String, on: Boolean) {
        val next = if (on) enabledPackages.value + pkg else enabledPackages.value - pkg
        prefs.edit { putStringSet("enabled", next) }
        enabledPackages.set(next)
    }

    fun addCustom(profile: AppProfile) {
        val next = customProfiles.value.filter { it.packageName != profile.packageName } + profile
        saveCustom(next)
        customProfiles.set(next)
        setEnabled(profile.packageName, true)
    }

    fun removeCustom(pkg: String) {
        val next = customProfiles.value.filter { it.packageName != pkg }
        saveCustom(next)
        customProfiles.set(next)
        setEnabled(pkg, false)
    }

    private fun loadEnabled(): Set<String> =
        prefs.getStringSet("enabled", null)?.toSet()
            ?: DefaultProfiles.all.filter { it.enabledByDefault }.map { it.packageName }.toSet()

    private fun loadCustom(): List<AppProfile> {
        val raw = prefs.getString("custom", null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                AppProfile(
                    packageName = o.getString("pkg"),
                    label = o.optString("label", o.getString("pkg")),
                    tier = ProfileTier.CUSTOM,
                    useAdFlag = o.optBoolean("flag", true),
                    idPrefixes = strings(o.optJSONArray("ids")),
                    titleKeywords = strings(o.optJSONArray("titles")),
                    artistKeywords = strings(o.optJSONArray("artists")),
                    note = "Your own rule.",
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveCustom(list: List<AppProfile>) {
        val array = JSONArray()
        for (p in list) {
            array.put(
                JSONObject()
                    .put("pkg", p.packageName)
                    .put("label", p.label)
                    .put("flag", p.useAdFlag)
                    .put("ids", JSONArray(p.idPrefixes))
                    .put("titles", JSONArray(p.titleKeywords))
                    .put("artists", JSONArray(p.artistKeywords)),
            )
        }
        prefs.edit { putString("custom", array.toString()) }
    }

    private fun strings(array: JSONArray?): List<String> =
        if (array == null) emptyList() else (0 until array.length()).map { array.getString(it) }
}

data class Stats(
    val totalAds: Int = 0,
    val totalSilencedMs: Long = 0L,
    val todayAds: Int = 0,
    val dayKey: String = "",
)

/** Counts, kept on the phone only. */
class StatsStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("beatveil_stats", Context.MODE_PRIVATE)
    val stats = Observable(load())

    fun record(silencedMs: Long) {
        val today = LocalDate.now().toString()
        val s = stats.value
        val todayAds = if (s.dayKey == today) s.todayAds + 1 else 1
        val next = Stats(s.totalAds + 1, s.totalSilencedMs + silencedMs, todayAds, today)
        save(next)
        stats.set(next)
    }

    fun reset() {
        val empty = Stats()
        save(empty)
        stats.set(empty)
    }

    /** Today's count, or 0 when the saved day is not today. */
    fun todayCount(): Int = if (stats.value.dayKey == LocalDate.now().toString()) stats.value.todayAds else 0

    private fun load() = Stats(
        prefs.getInt("total_ads", 0),
        prefs.getLong("total_ms", 0L),
        prefs.getInt("today_ads", 0),
        prefs.getString("day", "") ?: "",
    )

    private fun save(s: Stats) {
        prefs.edit {
            putInt("total_ads", s.totalAds)
            putLong("total_ms", s.totalSilencedMs)
            putInt("today_ads", s.todayAds)
            putString("day", s.dayKey)
        }
    }
}

/** Which app profiles exist and which are switched on. */
class ProfileRepository(private val settings: SettingsStore, private val ownPackage: String) {
    private val cacheLock = Any()
    private var cachedCustom: List<AppProfile>? = null
    private var cachedAll: List<AppProfile> = emptyList()
    private var cachedByPkg: Map<String, AppProfile> = emptyMap()

    private fun snapshot(): Pair<List<AppProfile>, Map<String, AppProfile>> {
        val custom = settings.customProfiles.value
        synchronized(cacheLock) {
            if (custom === cachedCustom) return cachedAll to cachedByPkg
            val customPackages = custom.map { it.packageName }.toSet()
            val merged = DefaultProfiles.all.filter { it.packageName !in customPackages } + custom
            val map = merged.associateBy { it.packageName }
            cachedCustom = custom
            cachedAll = merged
            cachedByPkg = map
            return merged to map
        }
    }

    fun all(): List<AppProfile> = snapshot().first

    fun isEnabled(pkg: String) = pkg in settings.enabledPackages.value

    /** The profile to use for [pkg], or null when BeatVeil should ignore that app. */
    fun active(pkg: String): AppProfile? {
        if (pkg == ownPackage) return DefaultProfiles.lab(ownPackage)
        if (!isEnabled(pkg)) return null
        return snapshot().second[pkg]
    }

    fun knownLabel(pkg: String): String? =
        if (pkg == ownPackage) "Test Lab" else snapshot().second[pkg]?.label
}
