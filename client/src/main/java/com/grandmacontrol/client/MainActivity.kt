package com.grandmacontrol.client
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.OutputStreamWriter
import java.util.UUID
import java.util.concurrent.Executors

class MainActivity:Activity(){
 private val io=Executors.newSingleThreadExecutor();private val h=Handler(Looper.getMainLooper())
 private val prefs by lazy{getSharedPreferences("client_session",MODE_PRIVATE)}
 private var token="";private var refresh="";private var owner="";private var deviceId=""
 private var polling=false;private var ringtone:Ringtone?=null;private var soundUri:String?=null
 private lateinit var status:TextView
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
 private fun page()=LinearLayout(this).apply{orientation=1;gravity=Gravity.CENTER_HORIZONTAL;setPadding(dp(22),dp(24),dp(22),dp(24));setBackgroundColor(Color.rgb(12,12,16))}
 private fun label(s:String,n:Float=16f)=TextView(this).apply{text=s;textSize=n;setTextColor(-1);gravity=Gravity.CENTER;setPadding(0,dp(8),0,dp(8))}
 private fun button(s:String,f:()->Unit)=Button(this).apply{text=s;setOnClickListener{f()}}
 private val pollTask=object:Runnable{override fun run(){if(polling)poll()}}
 private val beatTask=object:Runnable{override fun run(){if(polling){setOnline(true);h.postDelayed(this,15000)}}}
 private val sessionTask=object:Runnable{override fun run(){if(polling){io.execute{try{restore()}catch(t:Throwable){runOnUiThread{if(polling&&::status.isInitialized)status.text="Сессия истекла. Переподключитесь: "+t.message}}};h.postDelayed(this,45*60*1000L)}}}
 override fun onCreate(b:Bundle?){super.onCreate(b);window.statusBarColor=Color.rgb(12,12,16);window.navigationBarColor=Color.rgb(12,12,16)
  if(BuildConfig.SUPABASE_URL.isBlank()||BuildConfig.SUPABASE_ANON_KEY.isBlank()){message("Supabase не настроен. Проверьте GitHub Actions Secrets.");return}
  refresh=prefs.getString("refresh","")?:"";deviceId=prefs.getString("device","")?:"";soundUri=prefs.getString("sound",null)
  if(refresh.isNotBlank()){message("Восстанавливаем подключение...");io.execute{try{restore();ensureDevice();runOnUiThread{connected()}}catch(_:Throwable){prefs.edit().clear().apply();runOnUiThread{login()}}}}else login()
 }
 private fun message(s:String){val p=page();p.addView(label("GRANDMA CLIENT",24f).apply{setTextColor(Color.rgb(180,120,255))});p.addView(label(s));setContentView(p)}
 private fun login(){val p=page();p.addView(label("GRANDMA CLIENT",24f).apply{setTextColor(Color.rgb(180,120,255))});p.addView(label("Войдите в тот же аккаунт Supabase, что и на Admin.",14f))
  val email=EditText(this).apply{hint="Email";setSingleLine();setTextColor(-1);setHintTextColor(-3355444)};val pass=EditText(this).apply{hint="Пароль";setSingleLine();inputType=129;setTextColor(-1);setHintTextColor(-3355444)};val msg=label("")
  p.addView(email);p.addView(pass);p.addView(button("ПОДКЛЮЧИТЬ УСТРОЙСТВО"){val e=email.text.toString().trim();val pw=pass.text.toString();if(e.isBlank()||pw.isBlank()){msg.text="Введите email и пароль";return@button};msg.text="Подключаемся..."
   io.execute{try{save(request("/auth/v1/token?grant_type=password","POST",JSONObject().put("email",e).put("password",pw),null));ensureDevice();runOnUiThread{connected()}}catch(t:Throwable){runOnUiThread{msg.text="Ошибка: "+t.message}}}
  });p.addView(msg);p.addView(label("Оставьте приложение открытым, чтобы получать запросы.",12f));setContentView(p)
 }
 private fun save(a:JSONObject){token=a.getString("access_token");refresh=a.optString("refresh_token","");owner=a.getJSONObject("user").getString("id");prefs.edit().putString("refresh",refresh).apply()}
 private fun restore(){save(request("/auth/v1/token?grant_type=refresh_token","POST",JSONObject().put("refresh_token",refresh),null))}
 private fun ensureDevice(){if(deviceId.isNotBlank()){val a=array("/rest/v1/devices?select=id&id=eq."+deviceId,"GET",null,token);if(a.length()>0){setOnline(true);return};deviceId=""}
  var install=prefs.getString("install","")?:"";if(install.isBlank()){install=UUID.randomUUID().toString();prefs.edit().putString("install",install).apply()}
  val name=android.os.Build.MANUFACTURER+" "+android.os.Build.MODEL+" ("+install.take(6)+")"
  val a=array("/rest/v1/devices?select=id","POST",JSONObject().put("owner_id",owner).put("device_name",name).put("online",true),token)
  deviceId=a.getJSONObject(0).getString("id");prefs.edit().putString("device",deviceId).apply()
 }
 private fun connected(){val p=page();p.addView(label("GRANDMA CLIENT",24f).apply{setTextColor(Color.rgb(180,120,255))});p.addView(label("Устройство подключено",18f))
  status=label("Связь с Supabase установлена. Ожидаем запросы.");p.addView(status)
  p.addView(label("Для удалённого управления приложение должно быть открыто. Любой запуск звука подтверждается на этом телефоне.",13f))
  p.addView(button("ВЫБРАТЬ ЗВУК"){chooseSound()});p.addView(button("ПРОСЛУШАТЬ ЗВУК"){playSound()});p.addView(button("ОСТАНОВИТЬ ЗВУК"){stopSound();status.text="Звук остановлен локально."});p.addView(button("ОТКЛЮЧИТЬ УСТРОЙСТВО"){disconnect()})
  val sc=ScrollView(this);sc.addView(p);setContentView(sc);polling=true;setOnline(true);poll();h.removeCallbacks(beatTask);h.postDelayed(beatTask,15000);h.removeCallbacks(sessionTask);h.postDelayed(sessionTask,45*60*1000L)
 }
 private fun chooseSound(){val i=Intent(RingtoneManager.ACTION_RINGTONE_PICKER);i.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,RingtoneManager.TYPE_ALL);i.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE,"Выберите звуковой эффект");i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,false);if(soundUri!=null)i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,Uri.parse(soundUri));startActivityForResult(i,77)}
 @Deprecated("Deprecated Android callback")
 override fun onActivityResult(r:Int,c:Int,d:Intent?){super.onActivityResult(r,c,d);if(r==77&&c==RESULT_OK){val u=d?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);soundUri=u?.toString();prefs.edit().putString("sound",soundUri).apply();if(::status.isInitialized)status.text="Звук выбран."}}
 private fun playSound(){stopSound();try{val uri=soundUri?.let{Uri.parse(it)}?:RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);ringtone=RingtoneManager.getRingtone(this,uri);if(ringtone==null)throw Exception("Звук недоступен");ringtone?.play();if(::status.isInitialized)status.text="Звук воспроизводится."}catch(t:Throwable){if(::status.isInitialized)status.text="Ошибка звука: "+t.message}}
 private fun stopSound(){try{ringtone?.stop()}catch(_:Throwable){};ringtone=null}
 private fun poll(){if(!polling||deviceId.isBlank())return;io.execute{try{
  val a=array("/rest/v1/commands?select=id,command_type&device_id=eq."+deviceId+"&order=created_at.desc&limit=30","GET",null,token)
  val seen=prefs.getStringSet("handled",emptySet())?.toMutableSet()?:mutableSetOf();val fresh=mutableListOf<String>()
  for(i in a.length()-1 downTo 0){val x=a.getJSONObject(i);val id=x.getString("id");if(!seen.contains(id)){fresh.add(x.optString("command_type"));seen.add(id)}}
  while(seen.size>100)seen.remove(seen.first())
  prefs.edit().putStringSet("handled",seen).apply()
  runOnUiThread{if(polling){for(t in fresh){if(t=="START")ask();if(t=="STOP"){stopSound();status.text="Admin остановил звук."}};if(fresh.isNotEmpty())status.text="Получено команд: "+fresh.size}}
 }catch(t:Throwable){runOnUiThread{if(polling&&::status.isInitialized)status.text="Нет связи: "+t.message}}
 if(polling)h.postDelayed(pollTask,3000)
 }}
 private fun ask(){if(isFinishing)return;AlertDialog.Builder(this).setTitle("Запрос на воспроизведение").setMessage("Admin просит включить выбранный звук. Разрешить?").setPositiveButton("РАЗРЕШИТЬ"){_,_->playSound()}.setNegativeButton("ОТКЛОНИТЬ"){_,_->status.text="Запрос отклонён."}.setCancelable(true).show()}
 private fun setOnline(v:Boolean){val id=deviceId;val tok=token;if(id.isBlank()||tok.isBlank())return;io.execute{try{request("/rest/v1/rpc/set_device_online","POST",JSONObject().put("p_device_id",id).put("p_online",v),tok)}catch(_:Throwable){}}}
 private fun disconnect(){polling=false;h.removeCallbacks(pollTask);h.removeCallbacks(beatTask);h.removeCallbacks(sessionTask);setOnline(false);stopSound();prefs.edit().remove("refresh").remove("device").apply();token="";refresh="";owner="";deviceId="";login()}
 private fun request(path:String,method:String,body:JSONObject?,bearer:String?,prefer:String?=null):JSONObject{val c=URL(BuildConfig.SUPABASE_URL.trimEnd('/')+path).openConnection() as HttpURLConnection;try{c.requestMethod=method;c.connectTimeout=15000;c.readTimeout=15000;c.setRequestProperty("apikey",BuildConfig.SUPABASE_ANON_KEY);c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Accept","application/json");if(!bearer.isNullOrBlank())c.setRequestProperty("Authorization","Bearer "+bearer);if(prefer!=null)c.setRequestProperty("Prefer",prefer);if(body!=null){c.doOutput=true;OutputStreamWriter(c.outputStream,Charsets.UTF_8).use{it.write(body.toString())}};val code=c.responseCode;val st=if(code in 200..299)c.inputStream else c.errorStream;val out=st?.bufferedReader()?.use{it.readText()}?:"";if(code !in 200..299)throw Exception("HTTP "+code+": "+out);return if(out.isBlank())JSONObject()else JSONObject(out)}finally{c.disconnect()}}
 private fun array(path:String,method:String,body:JSONObject?,bearer:String):JSONArray{val c=URL(BuildConfig.SUPABASE_URL.trimEnd('/')+path).openConnection() as HttpURLConnection;try{c.requestMethod=method;c.connectTimeout=15000;c.readTimeout=15000;c.setRequestProperty("apikey",BuildConfig.SUPABASE_ANON_KEY);c.setRequestProperty("Authorization","Bearer "+bearer);c.setRequestProperty("Accept","application/json");if(body!=null){c.doOutput=true;c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Prefer","return=representation");OutputStreamWriter(c.outputStream,Charsets.UTF_8).use{it.write(body.toString())}};val code=c.responseCode;val st=if(code in 200..299)c.inputStream else c.errorStream;val out=st?.bufferedReader()?.use{it.readText()}?:"";if(code !in 200..299)throw Exception("HTTP "+code+": "+out);return JSONArray(out)}finally{c.disconnect()}}
 override fun onResume(){super.onResume();if(token.isNotBlank()&&deviceId.isNotBlank()&&!polling){polling=true;setOnline(true);poll();h.postDelayed(beatTask,15000);h.removeCallbacks(sessionTask);h.postDelayed(sessionTask,45*60*1000L)}}
 override fun onPause(){super.onPause();polling=false;h.removeCallbacks(pollTask);h.removeCallbacks(beatTask);h.removeCallbacks(sessionTask);stopSound();setOnline(false)}
 override fun onDestroy(){super.onDestroy();polling=false;h.removeCallbacksAndMessages(null);stopSound();io.shutdownNow()}
}
