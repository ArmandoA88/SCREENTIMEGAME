package com.screentimegame.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

enum class TrackMode { ALL, SELECTED }

data class Settings(
    val mode: TrackMode = TrackMode.ALL,
    val selectedApps: Set<String> = emptySet(),
    /** Apps that drain points twice as fast. They always count, whatever the mode. */
    val costlyApps: Set<String> = emptySet(),
    /** Minutes of counted screen time that use up the whole day's points. */
    val drainMinutes: Int = 300,
    val freeEnabled: Boolean = false,
    /** Free window, as minutes after midnight. May wrap past midnight. */
    val freeStart: Int = 9 * 60,
    val freeEnd: Int = 17 * 60,
    val breakBonus: Boolean = true,
    /** Keep the existing allowance every day until a separate weekend budget is enabled. */
    val weekendEnabled: Boolean = false,
    val weekendDrainMinutes: Int = drainMinutes,
    /** Remaining whole-minute thresholds that the user wants to be warned about. */
    val timeWarnings: Set<Int> = setOf(30, 15, 5),
)

/** [ms] is the time that cost points; [mult] is 2 for a costly app, otherwise 1. */
data class AppUsage(val pkg: String, val label: String, val ms: Long, val pointsLost: Int, val mult: Int = 1)

data class DayRecord(
    val date: String,
    val screenMs: Long,
    val countedMs: Long,
    val pointsLost: Int,
    val pointsLeft: Int,
    val topApps: List<AppUsage>,
    val bonus: Int = 0,
    val freeMs: Long = 0,
)

data class Reward(val id: String, val name: String, val cost: Int)

data class Redemption(val name: String, val cost: Int, val timestamp: Long)

const val DAILY_POINTS = 1000

/** Everything the app remembers, kept in one SharedPreferences file as small JSON blobs. */
class Store private constructor(ctx: Context) {
    private val sp = ctx.getSharedPreferences("screen_time_game", Context.MODE_PRIVATE)

    companion object {
        @Volatile
        private var instance: Store? = null

        fun get(ctx: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(ctx.applicationContext).also { instance = it }
        }
    }

    var settings: Settings
        get() = Settings(
            mode = runCatching { TrackMode.valueOf(sp.getString("mode", "ALL")!!) }
                .getOrDefault(TrackMode.ALL),
            selectedApps = sp.getStringSet("selectedApps", emptySet())!!.toSet(),
            costlyApps = sp.getStringSet("costlyApps", emptySet())!!.toSet(),
            drainMinutes = sp.getInt("drainMinutes", 300).coerceAtLeast(1),
            freeEnabled = sp.getBoolean("freeEnabled", false),
            freeStart = sp.getInt("freeStart", 9 * 60),
            freeEnd = sp.getInt("freeEnd", 17 * 60),
            breakBonus = sp.getBoolean("breakBonus", true),
            weekendEnabled = sp.getBoolean("weekendEnabled", false),
            weekendDrainMinutes = sp.getInt("weekendDrainMinutes", sp.getInt("drainMinutes", 300))
                .coerceAtLeast(1),
            timeWarnings = sp.getStringSet("timeWarnings", setOf("30", "15", "5"))!!
                .mapNotNull { it.toIntOrNull()?.takeIf { minutes -> minutes > 0 } }.toSet(),
        )
        set(v) = sp.edit()
            .putString("mode", v.mode.name)
            .putStringSet("selectedApps", v.selectedApps)
            .putStringSet("costlyApps", v.costlyApps)
            .putInt("drainMinutes", v.drainMinutes.coerceAtLeast(1))
            .putBoolean("freeEnabled", v.freeEnabled)
            .putInt("freeStart", v.freeStart)
            .putInt("freeEnd", v.freeEnd)
            .putBoolean("breakBonus", v.breakBonus)
            .putBoolean("weekendEnabled", v.weekendEnabled)
            .putInt("weekendDrainMinutes", v.weekendDrainMinutes.coerceAtLeast(1))
            .putStringSet("timeWarnings", v.timeWarnings.filter { it > 0 }.map { it.toString() }.toSet())
            .apply()

    var bank: Int
        get() = sp.getInt("bank", 0)
        set(v) = sp.edit().putInt("bank", v).apply()

    /** The last day whose leftover points were already moved into the bank. */
    var lastFinalized: LocalDate?
        get() = sp.getString("lastFinalized", null)?.let { LocalDate.parse(it) }
        set(v) = sp.edit().putString("lastFinalized", v?.toString()).apply()

    /** Date of a finished day whose summary the user has not looked at yet. */
    var unseenSummary: String?
        get() = sp.getString("unseenSummary", null)
        set(v) = sp.edit().putString("unseenSummary", v).apply()

    /** Lowest warning level already notified today, stored as "date|level". */
    var alertState: String?
        get() = sp.getString("alertState", null)
        set(v) = sp.edit().putString("alertState", v).apply()

    /** Time thresholds already notified today, recorded separately from points warnings. */
    var timeAlertState: String?
        get() = sp.getString("timeAlertState", null)
        set(v) = sp.edit().putString("timeAlertState", v).apply()

    var pinnedRewardId: String?
        get() = sp.getString("pinnedRewardId", null)
        set(v) = sp.edit().putString("pinnedRewardId", v).apply()

    fun history(): List<DayRecord> {
        val arr = JSONArray(sp.getString("history", "[]"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val apps = o.getJSONArray("apps")
            DayRecord(
                date = o.getString("date"),
                screenMs = o.getLong("screenMs"),
                countedMs = o.getLong("countedMs"),
                pointsLost = o.getInt("lost"),
                pointsLeft = o.getInt("left"),
                topApps = (0 until apps.length()).map { j ->
                    val a = apps.getJSONObject(j)
                    AppUsage(
                        a.getString("pkg"), a.getString("label"), a.getLong("ms"),
                        a.getInt("lost"), a.optInt("mult", 1),
                    )
                },
                bonus = o.optInt("bonus", 0),
                freeMs = o.optLong("freeMs", 0),
            )
        }
    }

    fun addHistory(r: DayRecord) {
        val arr = JSONArray(sp.getString("history", "[]"))
        arr.put(
            JSONObject()
                .put("date", r.date)
                .put("screenMs", r.screenMs)
                .put("countedMs", r.countedMs)
                .put("lost", r.pointsLost)
                .put("left", r.pointsLeft)
                .put("bonus", r.bonus)
                .put("freeMs", r.freeMs)
                .put("apps", JSONArray().also { apps ->
                    r.topApps.forEach {
                        apps.put(
                            JSONObject().put("pkg", it.pkg).put("label", it.label)
                                .put("ms", it.ms).put("lost", it.pointsLost).put("mult", it.mult)
                        )
                    }
                })
        )
        sp.edit().putString("history", arr.toString()).apply()
    }

    fun rewards(): List<Reward> {
        val raw = sp.getString("rewards", null) ?: return defaultRewards().also { saveRewards(it) }
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Reward(o.getString("id"), o.getString("name"), o.getInt("cost"))
        }
    }

    fun saveRewards(list: List<Reward>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("cost", it.cost)) }
        val editor = sp.edit().putString("rewards", arr.toString())
        val pinned = pinnedRewardId
        if (pinned != null && list.none { it.id == pinned }) editor.remove("pinnedRewardId")
        editor.apply()
    }

    fun redemptions(): List<Redemption> {
        val arr = JSONArray(sp.getString("redemptions", "[]"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Redemption(o.getString("name"), o.getInt("cost"), o.getLong("ts"))
        }
    }

    /** Spends bank points on a reward. Returns false if the bank cannot cover it. */
    @Synchronized
    fun redeem(reward: Reward): Boolean {
        if (bank < reward.cost) return false
        val arr = JSONArray(sp.getString("redemptions", "[]"))
        arr.put(
            JSONObject().put("name", reward.name).put("cost", reward.cost)
                .put("ts", System.currentTimeMillis())
        )
        sp.edit()
            .putInt("bank", bank - reward.cost)
            .putString("redemptions", arr.toString())
            .apply()
        return true
    }

    private fun defaultRewards() = listOf(
        Reward(UUID.randomUUID().toString(), "Favorite snack", 1500),
        Reward(UUID.randomUUID().toString(), "Movie night", 4000),
        Reward(UUID.randomUUID().toString(), "Something from my wishlist", 15000),
    )
}
