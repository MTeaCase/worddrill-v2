package com.worddrill.app.data.sync

import android.content.Context

class CloudSyncPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("worddrill_cloud_sync", Context.MODE_PRIVATE)

    var syncCode: String?
        get() = prefs.getString("syncCode", null)
        set(value) = prefs.edit().putString("syncCode", value).apply()

    var lastRevision: Int
        get() = prefs.getInt("lastRevision", 0)
        set(value) = prefs.edit().putInt("lastRevision", value).apply()

    var lastSyncedAt: Long
        get() = prefs.getLong("lastSyncedAt", 0L)
        set(value) = prefs.edit().putLong("lastSyncedAt", value).apply()

    var autoSyncEnabled: Boolean
        get() = prefs.getBoolean("autoSyncEnabled", true)
        set(value) = prefs.edit().putBoolean("autoSyncEnabled", value).apply()

    var wifiOnly: Boolean
        get() = prefs.getBoolean("wifiOnly", false)
        set(value) = prefs.edit().putBoolean("wifiOnly", value).apply()

    var dirty: Boolean
        get() = prefs.getBoolean("dirty", false)
        set(value) = prefs.edit().putBoolean("dirty", value).apply()

    var hasPrev: Boolean
        get() = prefs.getBoolean("hasPrev", false)
        set(value) = prefs.edit().putBoolean("hasPrev", value).apply()

    var prevUpdatedAt: Long
        get() = prefs.getLong("prevUpdatedAt", 0L)
        set(value) = prefs.edit().putLong("prevUpdatedAt", value).apply()

    var lastCheckAt: Long
        get() = prefs.getLong("lastCheckAt", 0L)
        set(value) = prefs.edit().putLong("lastCheckAt", value).apply()

    internal fun saveBinding(code: String, meta: CloudSyncMeta, now: Long, dirty: Boolean) {
        prefs.edit()
            .putString("syncCode", code)
            .putInt("lastRevision", meta.revision)
            .putLong("lastSyncedAt", now)
            .putLong("lastCheckAt", now)
            .putBoolean("hasPrev", meta.hasPrev)
            .putLong("prevUpdatedAt", meta.prevUpdatedAt ?: 0L)
            .putBoolean("dirty", dirty)
            .apply()
    }

    fun clearBinding() {
        prefs.edit()
            .remove("syncCode")
            .remove("lastRevision")
            .remove("lastSyncedAt")
            .remove("dirty")
            .remove("hasPrev")
            .remove("prevUpdatedAt")
            .remove("lastCheckAt")
            .apply()
    }
}
