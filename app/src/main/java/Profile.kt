package io.github.fractalxg.music

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import kotlinx.coroutines.*
import java.time.format.DateTimeFormatter

data class Profile(val position:Int,val peers:List<Entry>,val artistTotal:Int)

fun profile(ref:Ref,catalog:Catalog,labels:Map<String,String>):Profile {
    val entries=catalog.entries
    val artists=entries.filter { it.ref.kind==Kind.ARTIST }
    val genre=labels[ref.artist]?.trim().orEmpty()
    val peers=if(genre.isBlank()) emptyList() else artists.filter {
        it.ref.artist!=ref.artist && genre.equals(labels[it.ref.artist]?.trim(),true)
    }.take(5)
    val count=entries.firstOrNull { it.ref==ref }?.count ?: 0
    val position=1+entries.count { it.ref.kind==ref.kind && it.count>count }
    return Profile(position,peers,artists.firstOrNull { it.ref.artist==ref.artist }?.count ?: 0)
}

@Composable fun ProfileSummary(ref:Ref,stats:Stats,info:Profile?){
    val best=remember(stats){stats.daily.maxByOrNull { it.value }}
    Panel("No seu histórico"){
        if(info!=null){
            val category=when(ref.kind){
                Kind.ARTIST -> "artistas"
                Kind.ALBUM -> "álbuns"
                Kind.SONG -> "músicas"
            }
            Text("#${info.position} no ranking de $category",color=MaterialTheme.colorScheme.primary,
                style=MaterialTheme.typography.titleLarge)
            if(ref.kind!=Kind.ARTIST && info.artistTotal>0){
                val part=stats.rows.size.toFloat()/info.artistTotal
                LinearProgressIndicator(progress={part},modifier=Modifier.fillMaxWidth())
                Text("%.1f%% das suas escutas de %s".format(part*100,ref.artist))
            }
        }
        if(best!=null) Text("Recorde diário • ${best.value} em "+best.key.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")))
        if(ref.kind==Kind.ARTIST) Text("${stats.tracks} músicas · ${stats.albums} álbuns")
    }
}

internal fun wikiTitle(data:JsonObject,id:String):String? =
    data["entities"]?.asJsonObject?.get(id)?.asJsonObject?.get("sitelinks")?.asJsonObject
        ?.get("ptwiki")?.asJsonObject?.get("title")?.asString?.takeIf { it.isNotBlank() }

internal fun intro(data:JsonObject):String? {
    val page=data["query"]?.asJsonObject?.getAsJsonArray("pages")?.firstOrNull()?.asJsonObject ?: return null
    if(page.has("missing") || page["pageprops"]?.asJsonObject?.has("disambiguation")==true) return null
    return page["extract"]?.asString?.trim()?.takeIf { it.isNotEmpty() }
}

private suspend fun loadBio(name:String,id:String?):Pair<String,String>? {
    val artist=id?.takeIf { it.matches(mbid) } ?: resolveArtist(name) ?: return null
    val entity=artistInfo(artist)?.let(::wikiEntity) ?: return null
    val data=fetchJson("https://www.wikidata.org/wiki/Special:EntityData/$entity.json") ?: return null
    val title=wikiTitle(data,entity) ?: return null
    val url="https://pt.wikipedia.org/w/api.php?action=query&format=json&formatversion=2"+
        "&prop=extracts%7Cpageprops&exintro=1&explaintext=1&exchars=650&redirects=1&titles="+Uri.encode(title)
    val result=fetchJson(url) ?: return null
    if(result.has("error")) throw java.io.IOException()
    return title to (intro(result) ?: return null)
}

@Composable fun biographyPanel(name:String,id:String?): @Composable () -> Unit {
    val ctx=LocalContext.current
    val prefs=remember { ctx.getSharedPreferences("biographies",0) }
    val browser=LocalUriHandler.current
    val scope=rememberCoroutineScope()
    val key="artist:$name"
    var bio by remember(key){mutableStateOf(prefs.getString(key,null))}
    var title by remember(key){mutableStateOf(prefs.getString("title:$key",null))}
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    return { Panel("Sobre o artista"){
        if(bio!=null){
            Text(bio!!)
            TextButton({runCatching { browser.openUri("https://pt.wikipedia.org/wiki/"+Uri.encode(title.orEmpty())) }}){
                Text("Wikipédia · artigo e autores ↗")
            }
            TextButton({runCatching { browser.openUri("https://creativecommons.org/licenses/by-sa/4.0/") }}){
                Text("Trecho · CC BY-SA 4.0")
            }
        } else Text("Consulta online no MusicBrainz, Wikidata e Wikipédia em português.",
            style=MaterialTheme.typography.bodySmall)
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(message.isNotEmpty()) Text(message)
        OutlinedButton({
            busy=true
            message=""
            scope.launch {
                try {
                    val result=withContext(Dispatchers.IO){loadBio(name,id)}
                    if(result==null) message="Biografia em português não encontrada."
                    else {
                        title=result.first
                        bio=result.second
                        prefs.edit().putString(key,result.second).putString("title:$key",result.first).apply()
                    }
                } catch(e:CancellationException){throw e}
                catch(e:Exception){message="Consulta indisponível. Tente novamente mais tarde."}
                finally {busy=false}
            }
        },enabled=!busy){Text(if(bio==null)"Buscar biografia" else "Atualizar biografia")}
    }
} }
