package com.grandmacontrol.client

import android.app.Activity
import android.app.AlertDialog
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private var token = ""
    private var ownerId = ""
    private var deviceId = ""
    private var lastSeen = ""
    private var ringtone: Ringtone? = null
    private var polling = false
    private lateinit var status: TextView
    private lateinit var root: LinearLayout
    private val prefs by lazy { getSharedPreferences("grandma_client", MODE_PRIVATE) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(12,12,16); window.navigationBarColor = Color.rgb(12,12,16)
        showLogin()
    }

    private fun baseLayout() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        setPadding(dp(24), dp(28), dp(24), dp(24)); setBackgroundColor(Color.rgb(12,12,16))
    }
    private fun label(t: String, size: Float = 16f) = TextView(this).apply {
        text=t; textSize=size; setTextColor(Color.WHITE); gravity=Gravity.CENTER; setPadding(0,dp(10),0,dp(10))
    }
    private fun button(t: String, action: () -> Unit) = Button(this).apply { text=t; setOnClickListener { action() } }

    private fun showLogin() {
        root = baseLayout()
        root.addView(label("GRANDMA CLIENT", 24f).apply { setTextColor(Color.rgb(180,120,255)) })
        root.addView(label("Войдите в тот же аккаунт, что и на Admin"))
        val email = EditText(this).apply { hint="Email"; setSingleLine(); setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY) }
        val pass = EditText(this).apply { hint="Пароль"; setSingleLine(); inputType=129; setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY) }
        root.addView(email); root.addView(pass)
        val msg = label("")
        root.addView(button("ВОЙТИ И ПОДКЛЮЧИТЬ УСТРОЙСТВО") {
            val e=email.text.toString().trim(); val p=pass.text.toString()
            if (e.isBlank() || p.isBlank()) { msg.text="Введите email и пароль"; return@button }
            msg.text="Подключение..."
            io.execute {
                try {
                    val auth = request("/auth/v1/token?grant_type=password", "POST",
                        JSONObject().put("email",e).put("password",p), null)
                    token=auth.getString("access_token"); ownerId=auth.getJSONObject("user").getString("id")
                    val deviceName = android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                    val created = requestArray("/rest/v1/devices?select=id&device_name=eq." + java.net.URLEncoder.encode(deviceName,"UTF-8"), "GET", null, token)
                    if (created.length()>0) deviceId=created.getJSONObject(0).getString("id")
                    else {
                        val body=JSONObject().put("owner_id",ownerId).put("device_name",deviceName).put("online",true)
                        val result=requestArray("/rest/v1/devices?select=id","POST",body,token)
                        deviceId=result.getJSONObject(0).getString("id")
                    }
                    lastSeen=prefs.getString("last_seen","") ?: ""
                    runOnUiThread { showConnected() }
                } catch(t:Throwable) { runOnUiThread { msg.text="Ошибка: ${t.message}" } }
            }
        })
        root.addView(msg)
        setContentView(root)
    }

    private fun showConnected() {
        root=baseLayout()
        root.addView(label("GRANDMA CLIENT",24f).apply { setTextColor(Color.rgb(180,120,255)) })
        status=label("Устройство подключено. Ожидание запросов.")
        root.addView(status)
        root.addView(label("Приложение проверяет команды только пока этот экран открыт. Запуск звука требует подтверждения.",13f))
        root.addView(button("ОСТАНОВИТЬ ЗВУК") { stopSound(); status.text="Звук остановлен локально." })
        root.addView(button("ОТКЛЮЧИТЬ УСТРОЙСТВО") {
            polling=false; stopSound(); token=""; deviceId=""; showLogin()
        })
        setContentView(root)
        polling=true
        pollNext()
    }

    private fun pollNext() {
        if (!polling || isFinishing) return
        io.execute {
            try {
                val filter = if (lastSeen.isBlank()) "" else "&created_at=gt." + java.net.URLEncoder.encode(lastSeen,"UTF-8")
                val arr=requestArray("/rest/v1/commands?select=id,command_type,created_at&device_id=eq.$deviceId$filter&order=created_at.asc&limit=20","GET",null,token)
                for(i in 0 until arr.length()) {
                    val cmd=arr.getJSONObject(i)
                    val created=cmd.optString("created_at","")
                    if (created.isNotBlank()) { lastSeen=created; prefs.edit().putString("last_seen",lastSeen).apply() }
                    val type=cmd.optString("command_type")
                    runOnUiThread {
                        if (type=="STOP") { stopSound(); status.text="Получена команда остановки." }
                        else if (type=="START") askPermission()
                    }
                }
            } catch(t:Throwable) {
                runOnUiThread { if (::status.isInitialized) status.text="Нет связи: ${t.message}" }
            }
            if (polling) { try { Thread.sleep(3000) } catch (_:InterruptedException) {} ; runOnUiThread { pollNext() } }
        }
    }

    private fun askPermission() {
        if (isFinishing) return
        AlertDialog.Builder(this)
            .setTitle("Запрос на воспроизведение")
            .setMessage("Admin просит включить звуковой эффект. Разрешить воспроизведение?")
            .setPositiveButton("РАЗРЕШИТЬ") { _,_ -> playSound(); status.text="Звуковой эффект включён. Нажмите STOP для остановки." }
            .setNegativeButton("ОТКЛОНИТЬ") { _,_ -> status.text="Запрос отклонён." }
            .setCancelable(false).show()
    }

    private fun playSound() {
        stopSound()
        try {
            val uri=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone=RingtoneManager.getRingtone(this,uri)
            ringtone?.play()
        } catch(t:Throwable) { status.text="Не удалось воспроизвести звук: ${t.message}" }
    }
    private fun stopSound() { try { ringtone?.stop() } catch (_:Throwable) {}; ringtone=null }

    private fun request(path:String,method:String,body:JSONObject?,bearer:String?):JSONObject {
        val c= (URL(BuildConfig.SUPABASE_URL.trimEnd('/')+path).openConnection() as HttpURLConnection)
        try {
            c.requestMethod=method; c.connectTimeout=12000; c.readTimeout=12000
            c.setRequestProperty("apikey",BuildConfig.SUPABASE_ANON_KEY); c.setRequestProperty("Content-Type","application/json")
            c.setRequestProperty("Accept","application/json")
            if(!bearer.isNullOrBlank()) c.setRequestProperty("Authorization","Bearer $bearer")
            if(body!=null) { c.doOutput=true; c.setRequestProperty("Prefer","return=representation"); c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) } }
            val code=c.responseCode; val stream=if(code in 200..299)c.inputStream else c.errorStream
            val text=stream?.bufferedReader()?.use{it.readText()}?:""
            if(code !in 200..299) throw Exception("HTTP $code: $text")
            return if(text.isBlank()) JSONObject() else JSONObject(text)
        } finally { c.disconnect() }
    }

    private fun requestArray(path:String,method:String,body:JSONObject?,bearer:String):JSONArray {
        val c=(URL(BuildConfig.SUPABASE_URL.trimEnd('/')+path).openConnection() as HttpURLConnection)
        try {
            c.requestMethod=method; c.connectTimeout=12000; c.readTimeout=12000
            c.setRequestProperty("apikey",BuildConfig.SUPABASE_ANON_KEY); c.setRequestProperty("Authorization","Bearer $bearer")
            c.setRequestProperty("Accept","application/json")
            if(body!=null) { c.doOutput=true; c.setRequestProperty("Content-Type","application/json"); c.setRequestProperty("Prefer","return=representation"); c.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))} }
            val code=c.responseCode; val stream=if(code in 200..299)c.inputStream else c.errorStream
            val text=stream?.bufferedReader()?.use{it.readText()}?:""
            if(code !in 200..299) throw Exception("HTTP $code: $text")
            return JSONArray(text)
        } finally { c.disconnect() }
    }

    override fun onResume() { super.onResume(); if (::status.isInitialized && token.isNotBlank() && !polling) { polling=true; pollNext() } }
    override fun onPause() { super.onPause(); polling=false; stopSound() }
    override fun onDestroy() { super.onDestroy(); polling=false; stopSound(); io.shutdownNow() }
}
