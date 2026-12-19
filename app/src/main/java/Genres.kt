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
import kotlinx.coroutines.*
import java.net.URL
import javax.net.ssl.HttpsURLConnection

fun primaryGenre(body:String):String {
    val genres=JsonParser.parseString(body).asJsonObject.getAsJsonArray("genres")
    return genres.map { it.asJsonObject }
        .filter { it["count"].asInt>0 && it["name"].asString.isNotBlank() }
        .maxByOrNull { it["count"].asInt }?.get("name")?.asString.orEmpty().trim().lowercase()
}

fun genreChart(rows:List<Play>,labels:Map<String,String>)=
    rows.mapNotNull { labels[it.artist]?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }

private val mbid=Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")

private class BusyService:java.io.IOException()

private fun lookup(id:String):String {
    require(id.matches(mbid))
    val c=URL("https://musicbrainz.org/ws/2/artist/$id?inc=genres&fmt=json").openConnection() as HttpsURLConnection
    try {
        c.setRequestProperty("User-Agent","FractalMusic/${BuildConfig.VERSION_NAME} (https://github.com/fractalxg/fractal-music-android)")
        c.readTimeout=12000
        c.connectTimeout=10000
        when(c.responseCode){
            404 -> return ""
            429,503 -> throw BusyService()
        }
        return c.inputStream.bufferedReader().use { primaryGenre(it.readText()) }
    } finally { c.disconnect() }
}

@Composable
fun Genres(rows:List<Play>,history:List<Play>){
    val context=LocalContext.current
    val prefs=remember { context.getSharedPreferences("genres",Context.MODE_PRIVATE) }
    var labels by remember { mutableStateOf(prefs.all.mapValues { it.value.toString() }) }
    val ids=remember(history) { history.filter { it.artistId.matches(mbid) }
        .groupBy { it.artist }.mapValues { (_,plays)->plays.map { it.artistId }.distinct().singleOrNull() } }
    val artists=remember(rows){ rows.groupingBy { it.artist }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    val chart=remember(rows,labels){genreChart(rows,labels)}
    val count=chart.sumOf { it.value }
    var editing by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    var info by remember { mutableStateOf("") }
    fun save(artist:String,value:String){
        prefs.edit().putString(artist,value).apply()
        labels=labels+(artist to value)
    }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("$count de ${rows.size} reproduções classificadas",style=MaterialTheme.typography.titleMedium)
        Text("Estimativa pelo gênero principal de cada artista. A busca envia apenas os identificadores ao MusicBrainz e salva os resultados neste celular.",style=MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Button({
                if(job!=null) { job?.cancel(); info="Busca interrompida" }
                else {
                    val pending=artists.filter { it !in labels && ids[it]!=null }
                    if(pending.isEmpty()) info="Sem novos identificadores. Use Editar para classificar manualmente."
                    else job=scope.launch {
                        try {
                            pending.forEachIndexed { index,artist ->
                                info="Buscando ${index+1} de ${pending.size} • $artist"
                                delay(1100)
                                val id=requireNotNull(ids[artist])
                                val result=try {
                                    withContext(Dispatchers.IO){lookup(id)}
                                } catch(e:BusyService) {
                                    info="MusicBrainz ocupado. Nova tentativa em 10 segundos…"
                                    delay(10000)
                                    withContext(Dispatchers.IO){lookup(id)}
                                }
                                save(artist,result)
                            }
                            info="Busca concluída. Artistas sem gênero podem ser editados."
                        } catch(e:CancellationException){throw e}
                        catch(e:Exception){info="MusicBrainz indisponível. Toque em Buscar para continuar."}
                        finally {job=null}
                    }
                }
            }){Text(if(job==null)"Buscar gêneros" else "Parar")}
            OutlinedButton({editing=true},enabled=job==null){Text("Editar")}
        }
        if(info.isNotBlank()) Text(info)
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
                labels=labels-selected
            } else save(selected,genre.trim())
            selected=""
        }){Text("Salvar")}},
        dismissButton={TextButton({editing=false;selected=""}){Text("Fechar")}}
    )
}
