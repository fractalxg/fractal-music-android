package io.github.fractalxg.music

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat

fun Context.audit(key:String,result:String){
    getSharedPreferences("health",0).edit().putString(key,result)
        .putLong(key+"At",System.currentTimeMillis()/1000).apply()
}

@Composable fun Diagnostics(){
    var show by remember { mutableStateOf(false) }
    OutlinedButton({show=true}){Text("Diagnóstico")}
    if(!show) return
    val ctx=LocalContext.current
    val events=observePrefs(ctx.getSharedPreferences("health",0))
    val sync=observePrefs(ctx.syncPrefs())
    val sources=observePrefs(ctx.getSharedPreferences("players",0))
    val backup=observePrefs(ctx.getSharedPreferences("daily-backup",0))
    val live by monitor.collectAsState()
    val permission=ctx.packageName in NotificationManagerCompat.getEnabledListenerPackages(ctx)
    fun event(key:String):String{
        val time=events[key+"At"] as? Long ?: return "Sem registro"
        return "${events[key]} · ${atTime(time)}"
    }
    AlertDialog(onDismissRequest={show=false},title={Text("Diagnóstico local")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text("Fractal Music ${BuildConfig.VERSION_NAME} · Android ${Build.VERSION.RELEASE}")
            Text(if(permission)"Acesso às notificações autorizado" else "Autorize o acesso às notificações para registrar músicas.")
            Text("Players habilitados • ${players.values.count { sources[it]==true }}")
            Text(live.track?.let { if(it.playing) "Sessão em reprodução" else "Sessão pausada" } ?: live.notice)
            Text("Último scrobble • "+event("write"))
            Text("Última falha de registro • "+event("writeError"))
            if(sync["enabled"]==false) Text("Pesquisa pausada")
            else {
                Text("Artistas • "+(sync["status"] ?: "Aguardando"))
                Text("Capas • "+if(ctx.coversEnabled()) (sync["covers"] ?: "Aguardando").toString() else "Desativadas")
            }
            Text("Última falha de metadados • "+event("metadata"))
            Text("Última falha de capas • "+event("cover"))
            Text("Atualização • "+event("update"))
            Text("Backup diário • "+(backup["status"] ?: "Desativado"))
            Text("Dados locais. Uma falha anterior pode já ter sido resolvida.",style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton({show=false}){Text("Fechar")}})
}
