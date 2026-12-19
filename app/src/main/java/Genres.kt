package io.github.fractalxg.music

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.gson.JsonParser

fun primaryGenre(body:String):String {
    val genres=JsonParser.parseString(body).asJsonObject.getAsJsonArray("genres") ?: return ""
    return genres.map { it.asJsonObject }
        .filter { it["count"].asInt>0 && it["name"].asString.isNotBlank() }
        .maxByOrNull { it["count"].asInt }?.get("name")?.asString.orEmpty().trim().lowercase()
}

fun genreChart(rows:List<Play>,labels:Map<String,String>)=
    rows.mapNotNull { labels[it.artist]?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }

@Composable
fun Genres(rows:List<Play>){
    val context=LocalContext.current
    val prefs=remember { context.getSharedPreferences("genres",Context.MODE_PRIVATE) }
    val labels=labelsFor(prefs)
    val artists=remember(rows){ rows.groupingBy { it.artist }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    val chart=remember(rows,labels){genreChart(rows,labels)}
    val count=chart.sumOf { it.value }
    var editing by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("$count de ${rows.size} reproduções classificadas",style=MaterialTheme.typography.titleMedium)
        val checked=observePrefs(context.getSharedPreferences("checked",0))
        val state=observePrefs(context.syncPrefs())
        val saved=artists.count { !labels[it].isNullOrBlank() }
        val pending=artists.count { it !in labels && it !in checked }
        val current=(state["artist"] as? String)?.takeIf {
            state["enabled"]!=false && it in artists && it !in labels && it !in checked
        }
        val detail=if(activeProgress(state,"status") && current!=null) " • Pesquisando $current" else ""
        Text("$saved artistas com gênero salvo • $pending pendentes • ${artists.size-saved-pending} sem resultado$detail",
            style=MaterialTheme.typography.bodySmall)
        OutlinedButton({editing=true}){Text("Editar gêneros")}
        chart.forEach { (name,n) ->
            Row {
                Text(name.replaceFirstChar { it.uppercase() },Modifier.weight(1f))
                Text("$n  ·  %.1f%%".format(100.0*n/count))
            }
            LinearProgressIndicator(progress={n.toFloat()/chart.first().value},modifier=Modifier.fillMaxWidth())
        }
        if(count>0) Text("Percentuais sobre as reproduções classificadas.",style=MaterialTheme.typography.bodySmall)
    }
    if(editing) AlertDialog(
        onDismissRequest={editing=false;selected=""},
        title={Text(selected.ifEmpty { "Escolha um artista" })},
        text={
            if(selected.isEmpty()) Column {
                OutlinedTextField(query,{query=it},label={Text("Filtrar artistas")},singleLine=true)
                LazyColumn(Modifier.heightIn(max=320.dp)){
                    items(artists.filter { it.contains(query,true) }){artist ->
                        TextButton({selected=artist;genre=labels[artist].orEmpty()}){
                            Text(artist+" · "+labels[artist].orEmpty().ifBlank { "Sem gênero" })
                        }
                    }
                }
            } else OutlinedTextField(genre,{genre=it.take(80)},label={Text("Gênero principal")},singleLine=true)
        },
        confirmButton={if(selected.isNotEmpty()) TextButton({
            if(genre.isBlank()){
                prefs.edit().remove(selected).apply()
                context.getSharedPreferences("checked",0).edit().remove(selected).apply()
                context.scheduleMetadata(true)
            } else prefs.edit().putString(selected,genre.trim()).apply()
            selected=""
        }){Text("Salvar")}},
        dismissButton={TextButton({editing=false;selected=""}){Text("Fechar")}}
    )
}
