package io.github.fractalxg.music

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable fun observePrefs(prefs:SharedPreferences):Map<String,*> {
    var data by remember(prefs){mutableStateOf(prefs.all)}
    DisposableEffect(prefs){
        val listener=SharedPreferences.OnSharedPreferenceChangeListener { source,_ -> data=source.all }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        data=prefs.all
        onDispose {prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    return data
}

@Composable fun labelsFor(prefs:SharedPreferences):Map<String,String>{
    val data=observePrefs(prefs)
    return remember(data){data.mapValues { it.value.toString() }}
}

@Composable fun SyncPanel(){
    val ctx=LocalContext.current
    val state=observePrefs(ctx.syncPrefs())
    val enabled=state["enabled"]!=false
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Text("Pesquisa em segundo plano",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            Switch(enabled,{ctx.setMetadataEnabled(it)})
        }
        Text("Gêneros e identificação • MusicBrainz recebe nomes ou IDs dos artistas.",style=MaterialTheme.typography.bodySmall)
        if(ctx.getSharedPreferences("options",0).getBoolean("art",true))
            Text("Fotos • Wikidata e Wikimedia Commons",style=MaterialTheme.typography.bodySmall)
        if(enabled) QueueStatus(state,"status")
        if(ctx.getSharedPreferences("options",0).getBoolean("art",true)){
            Text("Capas • Last.fm pelos links do histórico. MusicBrainz e Cover Art Archive para álbuns e singles. Se faltar uma capa, iTunes e Deezer podem receber artista e título. Imagens online carregadas sob demanda, com cache em memória.",style=MaterialTheme.typography.bodySmall)
            if(enabled) QueueStatus(state,"covers")
        }
        if(enabled) OutlinedButton({
            ctx.getSharedPreferences("checked",0).edit().clear().apply()
            ctx.getSharedPreferences("coverMisses",0).edit().clear().apply()
            ctx.getSharedPreferences("coverErrors",0).edit().clear().apply()
            ctx.getSharedPreferences("lookupFailures",0).edit().clear().apply()
            ctx.syncPrefs().edit().putString("status","Verificando pendências…").apply()
            ctx.scheduleMetadata(restart=true)
        }){ Text("Verificar pendências") }
    }
}

fun SharedPreferences.progress(key:String,text:String,done:Int,total:Int){
    edit().putString(key,text).putInt(key+"Done",done).putInt(key+"Total",total)
        .putLong(key+"Time",System.currentTimeMillis()).apply()
}

@Composable fun activeProgress(state:Map<String,*>,key:String):Boolean {
    val stamp=state[key+"Time"] as? Long ?: 0L
    val now by produceState(System.currentTimeMillis(),stamp){
        value=System.currentTimeMillis()
        kotlinx.coroutines.delay((stamp+60000-value).coerceIn(0L,60000L))
        value=System.currentTimeMillis()
    }
    return (state[key+"Done"] as? Int ?: -1)>=0 && now-stamp<60000
}

@Composable private fun QueueStatus(state:Map<String,*>,key:String){
    val done=state[key+"Done"] as? Int ?: -1
    val total=state[key+"Total"] as? Int ?: 0
    if(activeProgress(state,key) && total>0){
        Text("${state[key]} • $done/$total no lote",style=MaterialTheme.typography.bodySmall)
        LinearProgressIndicator(progress={done.toFloat()/total},modifier=Modifier.fillMaxWidth())
    } else Text(if(done>=0) "Aguardando retomada" else state[key] as? String ?: "Aguardando pesquisa",
        color=MaterialTheme.colorScheme.primary)
}
