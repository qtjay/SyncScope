package com.qtjay.syncscope.data

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * 文件通道「预置配置」池：收录曾经连接成功过的通道配置，供下次给别的文件夹配置时直接套用。
 *
 * 与 [ProfileStore] 分开存，因为那边的一份 ACTION 配置归属于某个具体文件夹，
 * 删掉该文件夹的通道不应该把"这台设备的连接信息"也一起忘掉。
 *
 * 只保留连接信息（地址、端口、账号、共享名、域、HTTPS、本地目录授权），
 * 不存 path —— 每个 Syncthing 文件夹的路径本来就不同，套用旧路径是误导。
 * 最多 [MAX] 条，按最近使用排序，**相同配置名只留最新一份**。
 */
object ChannelPresetStore {

    const val MAX = 10

    private const val PREFS = "syncscope_channel_presets"
    private const val KEY = "presets"

    fun load(context: Context): List<ClientProfile> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<ClientProfile>>() {}.type
            Gson().fromJson<List<ClientProfile>>(raw, type)
                ?.take(MAX)
                ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** 连接成功后调用：同名配置只保留最新一份并提到最前，超出条目数则淘汰最旧的。 */
    fun record(context: Context, profile: ClientProfile) {
        val current = load(context)
        val cleaned = profile.copy(path = "", folderId = "", linkedTo = "")
        val key = cleaned.name.trim()
        val next = listOf(cleaned) +
            current.filterNot { it.name.trim().equals(key, ignoreCase = true) }
        save(context, next.take(MAX))
    }

    /** 删除一条预置配置（下拉项上的删除图标用）。 */
    fun remove(context: Context, id: String) {
        save(context, load(context).filterNot { it.id == id })
    }

    /**
     * 把 SAF 的 treeUri 转成可读的本地路径，例如
     * `content://.../tree/primary%3ADownload%2Ffoo` → `/storage/emulated/0/Download/foo`。
     * 用于本地目录配置的名称与下拉项展示，便于区分不同目录。
     */
    fun localPathLabel(treeUri: String): String {
        if (treeUri.isBlank()) return ""
        val decoded = runCatching { Uri.decode(treeUri) }.getOrDefault(treeUri)
        val raw = decoded.substringAfter("/tree/", decoded)
            .substringBefore("/document/")
            .substringBefore('?')
        val path = when {
            raw.startsWith("primary:") -> "/storage/emulated/0/" + raw.removePrefix("primary:")
            raw.contains(':') -> raw.substringAfter(':')
            else -> raw
        }.trim().trim('/')
        return if (path.isEmpty()) "/" else "/$path"
    }

    private fun save(context: Context, list: List<ClientProfile>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, Gson().toJson(list))
            .apply()
    }
}
