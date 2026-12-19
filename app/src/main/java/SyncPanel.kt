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
        Text("O MusicBrainz recebe o nome ou identificador do artista. Com imagens online, também recebe títulos de álbuns ou faixas sem capa. O app consulta Cover Art Archive, Wikidata e Wikimedia Commons.",style=MaterialTheme.typography.bodySmall)
        Text(state["status"] as? String ?: "Aguardando pesquisa automática",color=MaterialTheme.colorScheme.primary)
        if(enabled && ctx.coversEnabled()) Text(state["covers"] as? String ?: "Verificando capas…")
        if(enabled) OutlinedButton({
            ctx.getSharedPreferences("checked",0).edit().clear().apply()
            ctx.getSharedPreferences("coverMisses",0).edit().clear().apply()
            ctx.getSharedPreferences("lookupFailures",0).edit().clear().apply()
            ctx.syncPrefs().edit().putString("status","Verificando pendências…").apply()
            ctx.scheduleMetadata()
        }){ Text("Verificar pendências") }
    }
}
