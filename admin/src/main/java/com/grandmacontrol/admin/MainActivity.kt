package com.grandmacontrol.admin

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.io.OutputStreamWriter
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private var token = ""
    private var ownerId = ""
    private val purple = Color.rgb(180, 120, 255)
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var devicesBox: LinearLayout
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(12,12,16)
        window.navigationBarColor = Color.rgb(12,12,16)
        showLogin()
    }

    private fun baseLayout(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(24), dp(28), dp(24), dp(24))
        setBackgroundColor(Color.rgb(12,12,16))
    }

    private fun label(text: String, size: Float = 16f) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(Color.WHITE)
        gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(10))
    }

    private fun button(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text; setOnClickListener { action() }
    }

    private fun showLogin() {
        root = baseLayout()
        root.addView(label("GRANDMA CONTROL PRO", 24f).apply { setTextColor(purple) })
        root.addView(label("Войдите в один и тот же аккаунт на обоих телефонах"))
        val email = EditText(this).apply { hint = "Email"; setSingleLine(); setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY) }
        val pass = EditText(this).apply { hint = "Пароль"; setSingleLine(); inputType = 129; setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY) }
        root.addView(email); root.addView(pass)
        val message = label("")
        root.addView(button("ВОЙТИ") {
            val e = email.text.toString().trim(); val p = pass.text.toString()
            if (e.isBlank() || p.isBlank()) { message.text = "Введите email и пароль"; return@button }
            message.text = "Подключение..."
            io.execute {
                try {
                    val auth = request("/auth/v1/token?grant_type=password", "POST",
                        JSONObject().put("email", e).put("password", p), null)
                    token = auth.getString("access_token")
                    ownerId = auth.getJSONObject("user").getString("id")
                    runOnUiThread { showDashboard() }
                } catch (t: Throwable) {
                    runOnUiThread { message.text = "Ошибка входа: ${t.message ?: "проверьте данные"}" }
                }
            }
        })
        root.addView(message)
        root.addView(label("Для работы нужны SUPABASE_URL и SUPABASE_ANON_KEY в GitHub Actions Secrets", 12f))
        setContentView(root)
    }

    private fun showDashboard() {
        root = baseLayout()
        root.addView(label("GRANDMA CONTROL PRO", 24f).apply { setTextColor(purple) })
        status = label("Подключено к Supabase")
        root.addView(status)
        root.addView(label("Устройства"))
        devicesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(devicesBox)
        root.addView(button("ОБНОВИТЬ СПИСОК") { refreshDevices() })
        root.addView(button("ВЫЙТИ") { token = ""; ownerId = ""; showLogin() })
        root.addView(label("Команда запуска отправит запрос на Client. Звук начнётся только после подтверждения там.", 13f))
        setContentView(root)
        refreshDevices()
    }

    private fun refreshDevices() {
        status.text = "Загрузка устройств..."
        io.execute {
            try {
                val arr = requestArray("/rest/v1/devices?select=id,device_name,online,created_at&order=created_at.desc", "GET", null, token)
                runOnUiThread {
                    devicesBox.removeAllViews()
                    if (arr.length() == 0) devicesBox.addView(label("Пока нет устройств. Откройте Client и войдите в этот же аккаунт."))
                    for (i in 0 until arr.length()) {
                        val d = arr.getJSONObject(i)
                        val id = d.getString("id")
                        val name = d.optString("device_name", "Android")
                        val item = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
                        item.addView(label("$name  •  ${if (d.optBoolean("online")) "в сети" else "не в сети"}"))
                        item.addView(button("ОТПРАВИТЬ ЗАПРОС НА ЗАПУСК") { sendCommand(id, "START") })
                        item.addView(button("ОСТАНОВИТЬ ЗВУК") { sendCommand(id, "STOP") })
                        devicesBox.addView(item)
                    }
                    status.text = "Обновлено. Устройств: ${arr.length()}"
                }
            } catch (t: Throwable) {
                runOnUiThread { status.text = "Ошибка: ${t.message}" }
            }
        }
    }

    private fun sendCommand(deviceId: String, type: String) {
        status.text = "Отправка команды..."
        io.execute {
            try {
                request("/rest/v1/commands", "POST",
                    JSONObject().put("owner_id", ownerId).put("device_id", deviceId)
                        .put("command_type", type).put("payload", JSONObject()), token,
                    "return=minimal")
                runOnUiThread { status.text = if (type == "START") "Запрос отправлен. Подтвердите его на Client." else "Команда остановки отправлена." }
            } catch (t: Throwable) {
                runOnUiThread { status.text = "Не удалось отправить: ${t.message}" }
            }
        }
    }

    private fun request(path: String, method: String, body: JSONObject?, bearer: String?, prefer: String? = null): JSONObject {
        val c = (URL(BuildConfig.SUPABASE_URL.trimEnd('/') + path).openConnection() as HttpURLConnection)
        try {
            c.requestMethod = method; c.connectTimeout = 12000; c.readTimeout = 12000
            c.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", "application/json")
            if (!bearer.isNullOrBlank()) c.setRequestProperty("Authorization", "Bearer $bearer")
            if (prefer != null) c.setRequestProperty("Prefer", prefer)
            if (body != null) { c.doOutput = true; OutputStreamWriter(c.outputStream, Charsets.UTF_8).use { it.write(body.toString()) } }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw Exception("HTTP $code: $text")
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally { c.disconnect() }
    }

    private fun requestArray(path: String, method: String, body: JSONObject?, bearer: String): JSONArray {
        val c = (URL(BuildConfig.SUPABASE_URL.trimEnd('/') + path).openConnection() as HttpURLConnection)
        try {
            c.requestMethod = method; c.connectTimeout = 12000; c.readTimeout = 12000
            c.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            c.setRequestProperty("Authorization", "Bearer $bearer")
            c.setRequestProperty("Accept", "application/json")
            if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); OutputStreamWriter(c.outputStream).use { it.write(body.toString()) } }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw Exception("HTTP $code: $text")
            return JSONArray(text)
        } finally { c.disconnect() }
    }

    override fun onDestroy() { super.onDestroy(); io.shutdownNow() }
}
