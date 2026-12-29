package com.grandmacontrol.admin
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.OutputStreamWriter
import java.util.concurrent.Executors

class MainActivity:Activity(){
 private val io=Executors.newSingleThreadExecutor()
 private val h=Handler(Looper.getMainLooper())
 private val prefs by lazy{getSharedPreferences("admin_session",MODE_PRIVATE)}
 private var token="";private var refresh="";private var owner=""
 private var active=false
 private lateinit var status:TextView;private lateinit var devices:LinearLayout
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
 private fun page()=LinearLayout(this).apply{orientation=1;gravity=Gravity.CENTER_HORIZONTAL;setPadding(dp(22),dp(24),dp(22),dp(24));setBackgroundColor(Color.rgb(12,12,16))}
 private fun label(s:String,n:Float=16f)=TextView(this).apply{text=s;textSize=n;setTextColor(Color.WHITE);gravity=Gravity.CENTER;setPadding(0,dp(8),0,dp(8))}
 private fun button(s:String,f:()->Unit)=Button(this).apply{text=s;setOnClickListener{f()}}
 private val refreshTask=object:Runnable{override fun run(){if(active){loadDevices();h.postDelayed(this,10000)}}}
 private val sessionTask=object:Runnable{override fun run(){if(active){io.execute{try{restore()}catch(t:Throwable){runOnUiThread{if(active)status.text="Нужно переподключиться: "+t.message}}};h.postDelayed(this,45*60*1000L)}}}
 override fun onCreate(b:Bundle?){super.onCreate(b);window.statusBarColor=Color.rgb(12,12,16);window.navigationBarColor=Color.rgb(12,12,16)
  if(BuildConfig.SUPABASE_URL.isBlank()||BuildConfig.SUPABASE_ANON_KEY.isBlank()){message("Supabase не настроен. Проверьте Secrets в GitHub.");return}
  refresh=prefs.getString("refresh","")?:""
  if(refresh.isNotBlank()){message("Восстанавливаем подключение...");io.execute{try{restore();runOnUiThread{dashboard()}}catch(_:Throwable){prefs.edit().clear().apply();runOnUiThread{login()}}}}else login()
 }
 private fun message(s:String){val p=page();p.addView(label("GRANDMA CONTROL PRO",24f).apply{setTextColor(Color.rgb(180,120,255))});p.addView(label(s));setContentView(p)}
 private fun login(){
  val p=page();p.addView(label("GRANDMA CONTROL PRO",24f).apply{setTextColor(Color.rgb(180,120,255))})
  p.addView(label("Войдите в тот же Supabase-аккаунт, что и на Client.",14f))
  val email=EditText(this).apply{hint="Email";setSingleLine();setTextColor(-1);setHintTextColor(-3355444)}
  val pass=EditText(this).apply{hint="Пароль";setSingleLine();inputType=129;setTextColor(-1);setHintTextColor(-3355444)}
  val msg=label("");p.addView(email);p.addView(pass)
  p.addView(button("ПОДКЛЮЧИТЬСЯ"){val e=email.text.toString().trim();val pw=pass.text.toString();if(e.isBlank()||pw.isBlank()){msg.text="Заполните поля";return@button};msg.text="Подключение..."
   io.execute{try{save(request("/auth/v1/token?grant_type=password","POST",JSONObject().put("email",e).put("password",pw),null));runOnUiThread{dashboard()}}catch(t:Throwable){runOnUiThread{msg.text="Ошибка: "+t.message}}}
  });p.addView(msg);p.addView(label("Пароль отправляется только в Supabase по HTTPS.",12f));setContentView(p)
 }
 private fun save(a:JSONObject){token=a.getString("access_token");refresh=a.optString("refresh_token","");owner=a.getJSONObject("user").getString("id");prefs.edit().putString("refresh",refresh).apply()}
 private fun restore(){save(request("/auth/v1/token?grant_type=refresh_token","POST",JSONObject().put("refresh_token",refresh),null))}
 private fun dashboard(){
  active=true;val p=page();p.addView(label("GRANDMA CONTROL PRO",24f).apply{setTextColor(Color.rgb(180,120,255))})
  status=label("Supabase подключён");p.addView(status);p.addView(label("Устройства",19f))
  devices=LinearLayout(this).apply{orientation=1};p.addView(devices)
  p.addView(button("ОБНОВИТЬ"){loadDevices()});p.addView(button("ВЫЙТИ"){logout()})
  p.addView(label("Запуск требует подтверждения на Client. STOP отправляется сразу.",13f))
  val sc=ScrollView(this);sc.addView(p);setContentView(sc);loadDevices();h.removeCallbacks(refreshTask);h.postDelayed(refreshTask,10000);h.removeCallbacks(sessionTask);h.postDelayed(sessionTask,45*60*1000L)
 }
 private fun loadDevices(){if(!active)return;io.execute{try{val a=array("/rest/v1/devices?select=id,device_name,online&order=created_at.desc","GET",null,token);runOnUiThread{if(!active)return@runOnUiThread;devices.removeAllViews();if(a.length()==0)devices.addView(label("Устройств пока нет. Откройте Client и подключите его."));for(i in 0 until a.length()){val d=a.getJSONObject(i);val id=d.getString("id");val name=d.optString("device_name","Android");val online=d.optBoolean("online");val box=LinearLayout(this).apply{orientation=1};box.addView(label(name+" • "+if(online)"В СЕТИ" else "НЕ В СЕТИ"));box.addView(button("ЗАПРОСИТЬ ЗВУК"){send(id,"START")});box.addView(button("ОСТАНОВИТЬ ЗВУК"){send(id,"STOP")});devices.addView(box)};status.text="Подключено • устройств: "+a.length()}}catch(t:Throwable){runOnUiThread{if(active)status.text="Ошибка связи: "+t.message}}}}
 private fun send(id:String,type:String){status.text="Отправка...";io.execute{try{request("/rest/v1/commands","POST",JSONObject().put("owner_id",owner).put("device_id",id).put("command_type",type).put("payload",JSONObject()),token,"return=minimal");runOnUiThread{if(active)status.text=if(type=="START")"Запрос отправлен. Ожидаем подтверждение на Client." else "Команда STOP отправлена."}}catch(t:Throwable){runOnUiThread{if(active)status.text="Ошибка: "+t.message}}}}
 private fun logout(){active=false;h.removeCallbacks(refreshTask);prefs.edit().clear().apply();token="";refresh="";owner="";login()}
 private fun request(path:String,method:String,body:JSONObject?,bearer:String?,prefer:String?=null):JSONObject{val c=URL(BuildConfig.SUPABASE_URL.trimEnd('/')+path).openConnection() as HttpURLConnection;try{c.requestMethod=method;c.connectTimeout=15000;c.readTimeout=15000;c.setRequestProperty("apikey",BuildConfig.SUPABASE_ANON_KEY);c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Accept","application/json");if(!bearer.isNullOrBlank())c.setRequestProperty("Authorization","Bearer "+bearer);if(prefer!=null)c.setRequestProperty("Prefer",prefer);if(body!=null){c.doOutput=true;OutputStreamWriter(c.outputStream,Charsets.UTF_8).use{it.write(body.toString())}};val code=c.responseCode;val st=if(code in 200..299)c.inputStream else c.errorStream;val out=st?.bufferedReader()?.use{it.readText()}?:"";if(code !in 200..299)throw Exception("HTTP "+code+": "+out);return if(out.isBlank())JSONObject()else JSONObject(out)}finally{c.disconnect()}}
 private fun array(path:String,method:String,body:JSONObject?,bearer:String):JSONArray{val c=URL(BuildConfig.SUPABASE_URL.trimEnd('/')+path).openConnection() as HttpURLConnection;try{c.requestMethod=method;c.connectTimeout=15000;c.readTimeout=15000;c.setRequestProperty("apikey",BuildConfig.SUPABASE_ANON_KEY);c.setRequestProperty("Authorization","Bearer "+bearer);c.setRequestProperty("Accept","application/json");if(body!=null){c.doOutput=true;c.setRequestProperty("Content-Type","application/json");OutputStreamWriter(c.outputStream,Charsets.UTF_8).use{it.write(body.toString())}};val code=c.responseCode;val st=if(code in 200..299)c.inputStream else c.errorStream;val out=st?.bufferedReader()?.use{it.readText()}?:"";if(code !in 200..299)throw Exception("HTTP "+code+": "+out);return JSONArray(out)}finally{c.disconnect()}}
 override fun onResume(){super.onResume();if(token.isNotBlank()){active=true;loadDevices();h.removeCallbacks(refreshTask);h.postDelayed(refreshTask,10000);h.removeCallbacks(sessionTask);h.postDelayed(sessionTask,45*60*1000L)}}
 override fun onPause(){super.onPause();active=false;h.removeCallbacks(refreshTask);h.removeCallbacks(sessionTask)}
 override fun onDestroy(){super.onDestroy();active=false;h.removeCallbacksAndMessages(null);io.shutdownNow()}
}
