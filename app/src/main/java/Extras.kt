package io.github.fractalxg.music

import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.net.Uri
import android.widget.RemoteViews
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.work.*
import java.time.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*

open class TodayWidget:AppWidgetProvider(){
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray){
        val pending=goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { context.applicationContext.refreshWidgets() } finally { pending?.finish() }
        }
    }
}
class LastWidget:TodayWidget()

fun Context.refreshWidgets(){
    val manager=AppWidgetManager.getInstance(this) ?: return
    for(type in listOf(TodayWidget::class.java,LastWidget::class.java)){
        val ids=manager.getAppWidgetIds(ComponentName(this,type))
        if(ids.isEmpty()) continue
        val db=MusicDb.get(this).library()
        val view=RemoteViews(packageName,R.layout.fractal_widget)
        val today=type==TodayWidget::class.java
        val last=db.latestPlay()
        val start=LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
        view.setTextViewText(R.id.widget_title,if(today)"FRACTAL  /  HOJE" else "FRACTAL  /  ÚLTIMA MÚSICA")
        view.setTextViewText(R.id.widget_main,if(today)"${db.countSince(start,Instant.now().epochSecond)} reproduções" else last?.title ?: "Sem escutas")
        view.setTextViewText(R.id.widget_detail,if(today)LocalDate.now().format(shortDate) else last?.artist.orEmpty())
        view.setOnClickPendingIntent(R.id.widget_root,PendingIntent.getActivity(this,0,
            Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        manager.updateAppWidget(ids,view)
    }
}

private const val AUTO="daily-backup"
class BackupWorker(ctx:Context,params:WorkerParameters):CoroutineWorker(ctx,params){
    override suspend fun doWork():Result=withContext(Dispatchers.IO){
        val ctx=applicationContext
        val prefs=ctx.getSharedPreferences(AUTO,0)
        val target=prefs.getString("uri",null) ?: return@withContext Result.success()
        try {
            val rows=MusicDb.get(ctx).library().snapshot()
            if(rows.isEmpty()) {
                prefs.edit().putString("status","Aguardando reproduções").apply()
                return@withContext Result.success()
            }
            val genres=ctx.getSharedPreferences("genres",0).all.mapValues { it.value.toString() }
            val file=java.io.File.createTempFile("daily",".json",ctx.cacheDir)
            try {
                file.bufferedWriter().use { writeBackup(rows,genres,it) }
                ensureActive()
                if(prefs.getString("uri",null)!=target) return@withContext Result.success()
                requireNotNull(ctx.contentResolver.openOutputStream(Uri.parse(target),"wt")).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                }
            } finally {file.delete()}
            prefs.edit().putString("status","Salvo em "+atTime(Instant.now().epochSecond)).apply()
            Result.success()
        } catch(e:CancellationException){throw e}
        catch(e:Exception){
            prefs.edit().putString("status","Falha no backup. Confira o acesso ao arquivo.").apply()
            if(runAttemptCount<2) Result.retry() else Result.success()
        }
    }
}

@Composable fun AutoBackup(){
    val ctx=LocalContext.current
    val prefs=remember {ctx.getSharedPreferences(AUTO,0)}
    val state=observePrefs(prefs)
    val uri=state["uri"] as? String
    val work=WorkManager.getInstance(ctx)
    val flag=Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    val create=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){target->
        if(target!=null) runCatching {
            ctx.contentResolver.takePersistableUriPermission(target,flag)
            prefs.edit().putString("uri",target.toString()).putString("status","Agendado").apply()
            work.enqueueUniquePeriodicWork(AUTO,ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
                PeriodicWorkRequestBuilder<BackupWorker>(1,TimeUnit.DAYS)
                    .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build()).build())
        }.onFailure {prefs.edit().remove("uri").putString("status","Escolha um destino com acesso permanente.").apply()}
    }
    Text("Backup diário",style=MaterialTheme.typography.titleMedium)
    Text("Atualiza o mesmo JSON sem senha com histórico e gêneros. Escolha uma pasta privada. O Android pode adiar a gravação.",style=MaterialTheme.typography.bodySmall)
    (state["status"] as? String)?.let { Text(it) }
    if(uri==null) OutlinedButton({create.launch("Fractal-diario.json")}){Text("Escolher arquivo e ativar")}
    else TextButton({
        work.cancelUniqueWork(AUTO)
        prefs.edit().clear().apply()
        runCatching {ctx.contentResolver.releasePersistableUriPermission(Uri.parse(uri),flag)}
    }){Text("Desativar backup diário")}
}

val homeOptions=linkedMapOf("summary" to "Seu ritmo","mosaic" to "Mosaico de capas",
    "chart" to "Gráfico de atividade","suggest" to "Descobrir","recap" to "Retrospectiva","colors" to "Cores da capa no player")
@Composable fun Customize(prefs:SharedPreferences,flags:Map<String,*>){
    Panel("Personalizar início"){
        homeOptions.forEach { (key,title)->
            Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                Text(title,Modifier.weight(1f))
                Switch(flags[key]!=false,{prefs.edit().putBoolean(key,it).apply()})
            }
            if(key=="recap" && flags[key]!=false) WallOptions(prefs,recapSettings(flags),true)
            if(key=="mosaic" && flags[key]!=false) WallOptions(prefs,wallSettings(flags))
        }
    }
}
