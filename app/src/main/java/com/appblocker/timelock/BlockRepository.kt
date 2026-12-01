package com.appblocker.timelock

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

data class Schedule(
    val startMinute: Int,
    val endMinute: Int,
    val startDate: Long = 0L,
    val endDate: Long = 0L
) {
    fun contains(nowMinute: Int): Boolean {
        return if (startMinute <= endMinute) {
            nowMinute in startMinute..endMinute
        } else {
            nowMinute >= startMinute || nowMinute <= endMinute
        }
    }

    fun isActiveToday(): Boolean {
        val now = System.currentTimeMillis()
        if (startDate != 0L) {
            val cal = Calendar.getInstance()
            cal.timeInMillis = startDate
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            if (now < cal.timeInMillis) return false
        }
        if (endDate != 0L) {
            val cal = Calendar.getInstance()
            cal.timeInMillis = endDate
            cal.set(Calendar.HOUR_OF_DAY, 23)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            if (now > cal.timeInMillis) return false
        }
        return true
    }

    fun format(): String {
        fun fmtTime(m: Int) = String.format("%02d:%02d", m / 60, m % 60)
        val sdf = SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
        val timePart = "${fmtTime(startMinute)} - ${fmtTime(endMinute)}"
        val datePart = when {
            startDate != 0L && endDate != 0L ->
                " | ${sdf.format(Date(startDate))} to ${sdf.format(Date(endDate))}"
            startDate != 0L -> " | From ${sdf.format(Date(startDate))}"
            endDate != 0L -> " | Until ${sdf.format(Date(endDate))}"
            else -> ""
        }
        return timePart + datePart
    }
}

object BlockRepository {

    private const val PREFS = "app_blocker_prefs"
    private const val KEY_ALWAYS = "always_blocked"
    private const val KEY_SCHEDULES = "schedules"
    private const val KEY_PREVENT_REINSTALL = "prevent_reinstall"
    private const val KEY_MASTER_PIN = "master_pin"
    private const val KEY_PIN_LOCK_ENABLED = "pin_lock_enabled"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getAlwaysBlocked(context: Context): MutableSet<String> {
        val raw = prefs(context).getString(KEY_ALWAYS, "[]") ?: "[]"
        val arr = JSONArray(raw)
        val set = mutableSetOf<String>()
        for (i in 0 until arr.length()) set.add(arr.getString(i))
        return set
    }

    fun setAlwaysBlocked(context: Context, pkg: String, blocked: Boolean) {
        val set = getAlwaysBlocked(context)
        if (blocked) set.add(pkg) else set.remove(pkg)
        val arr = JSONArray()
        set.forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_ALWAYS, arr.toString()).apply()
    }

    fun getSchedules(context: Context): MutableMap<String, Schedule> {
        val raw = prefs(context).getString(KEY_SCHEDULES, "{}") ?: "{}"
        val obj = JSONObject(raw)
        val map = mutableMapOf<String, Schedule>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val pkg = keys.next()
            val entry = obj.getJSONObject(pkg)
            map[pkg] = Schedule(
                startMinute = entry.getInt("start"),
                endMinute = entry.getInt("end"),
                startDate = entry.optLong("startDate", 0L),
                endDate = entry.optLong("endDate", 0L)
            )
        }
        return map
    }

    fun setSchedule(context: Context, pkg: String, schedule: Schedule?) {
        val map = getSchedules(context)
        if (schedule == null) {
            map.remove(pkg)
        } else {
            map[pkg] = schedule
            getOrCreatePin(context)
        }
        val obj = JSONObject()
        map.forEach { (p, s) ->
            val entry = JSONObject()
            entry.put("start", s.startMinute)
            entry.put("end", s.endMinute)
            entry.put("startDate", s.startDate)
            entry.put("endDate", s.endDate)
            obj.put(p, entry)
        }
        prefs(context).edit().putString(KEY_SCHEDULES, obj.toString()).apply()
    }

    fun getPreventReinstall(context: Context): MutableSet<String> {
        val raw = prefs(context).getString(KEY_PREVENT_REINSTALL, "[]") ?: "[]"
        val arr = JSONArray(raw)
        val set = mutableSetOf<String>()
        for (i in 0 until arr.length()) set.add(arr.getString(i))
        return set
    }

    fun setPreventReinstall(context: Context, pkg: String, prevent: Boolean) {
        val set = getPreventReinstall(context)
        if (prevent) set.add(pkg) else set.remove(pkg)
        val arr = JSONArray()
        set.forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_PREVENT_REINSTALL, arr.toString()).apply()
    }

    fun shouldPreventReinstall(context: Context, pkg: String): Boolean =
        getPreventReinstall(context).contains(pkg)

    fun getOrCreatePin(context: Context): String {
        val p = prefs(context)
        var pin = p.getString(KEY_MASTER_PIN, null)
        if (pin == null) {
            pin = (100000..999999).random().toString()
            p.edit().putString(KEY_MASTER_PIN, pin).apply()
        }
        return pin
    }

    fun getPinIfAllExpired(context: Context): String? {
        if (getAlwaysBlocked(context).isNotEmpty()) return null
        val schedules = getSchedules(context)
        if (schedules.isEmpty()) return null
        val now = System.currentTimeMillis()
        for ((_, schedule) in schedules) {
            if (schedule.endDate == 0L || schedule.endDate > now) return null
        }
        return prefs(context).getString(KEY_MASTER_PIN, null)
    }

    fun hasAnyActiveBlock(context: Context): Boolean {
        if (getAlwaysBlocked(context).isNotEmpty()) return true
        val now = System.currentTimeMillis()
        return getSchedules(context).any { (_, s) -> s.endDate == 0L || s.endDate > now }
    }

    fun clearPin(context: Context) {
        prefs(context).edit().remove(KEY_MASTER_PIN).apply()
    }

    fun isPinLockEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PIN_LOCK_ENABLED, false)

    // Enable PIN lock — generates PIN automatically
    fun enablePinLock(context: Context) {
        getOrCreatePin(context)
        prefs(context).edit().putBoolean(KEY_PIN_LOCK_ENABLED, true).apply()
    }

    // Disable only allowed when all blocks expired
    fun disablePinLockIfExpired(context: Context): Boolean {
        if (hasAnyActiveBlock(context)) return false
        prefs(context).edit()
            .putBoolean(KEY_PIN_LOCK_ENABLED, false)
            .remove(KEY_MASTER_PIN)
            .apply()
        return true
    }

    fun isBlockedNow(context: Context, pkg: String): Boolean {
        if (getAlwaysBlocked(context).contains(pkg)) return true
        val schedule = getSchedules(context)[pkg] ?: return false
        if (!schedule.isActiveToday()) return false
        val cal = Calendar.getInstance()
        val nowMinute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return schedule.contains(nowMinute)
    }
}
