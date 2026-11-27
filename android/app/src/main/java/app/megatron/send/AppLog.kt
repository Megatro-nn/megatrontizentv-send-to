package app.megatron.send

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small on-device log so a problem can be sent to the developer. Never stores the pairing code or links. */
object AppLog {
    private const val KEY = "log"
    private const val MAX = 300
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    @Synchronized
    fun add(ctx: Context, line: String) {
        val p = ctx.applicationContext.getSharedPreferences("megatron_send_log", Context.MODE_PRIVATE)
        val lines = (p.getString(KEY, "") ?: "").split('\n').filter { it.isNotEmpty() }.toMutableList()
        lines.add(fmt.format(Date()) + "  " + line.replace('\n', ' '))
        while (lines.size > MAX) lines.removeAt(0)
        p.edit().putString(KEY, lines.joinToString("\n")).apply()
    }

    @Synchronized
    fun text(ctx: Context): String {
        val p = ctx.applicationContext.getSharedPreferences("megatron_send_log", Context.MODE_PRIVATE)
        val head = "Megatron Send log\n" +
            "App " + BuildConfig.VERSION_NAME + ", Android " + android.os.Build.VERSION.RELEASE +
            " (API " + android.os.Build.VERSION.SDK_INT + "), " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + "\n\n"
        return head + (p.getString(KEY, "") ?: "")
    }
}
