package io.github.fractalxg.music

import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

fun suggestions(rows:List<Play>,history:List<Play>,labels:Map<String,String>,now:Long):List<Pair<String,List<Entry>>>{
    val genres=genreChart(rows,labels).take(3).map { it.key }
    val leaders=rank(rows,Kind.ARTIST).take(5).map { it.ref.artist }
    fun matches(name:String)=labels[name]?.trim()?.lowercase() in genres
    val artists=rank(history,Kind.ARTIST).filter { it.ref.artist !in leaders && matches(it.ref.artist) }
    val albums=rank(history,Kind.ALBUM).filter { it.ref.artist in leaders || matches(it.ref.artist) }
    val forgotten=history.groupBy { it.ref(Kind.SONG) }.filterValues { group ->
        group.maxOf { it.time }<=now-90*86400L
    }.map { Entry(it.key,it.value.size) }.sortedByDescending { it.count }
    return listOf("Artistas dos seus gêneros" to artists.take(5),
        "Álbuns para revisitar" to albums.take(5),"Há pelo menos 90 dias sem ouvir" to forgotten.take(5))
}

@Composable fun Streaming(ref:Ref){
    val browser=LocalUriHandler.current
    val text=Uri.encode(if(ref.kind==Kind.ARTIST) ref.artist else ref.artist+" "+ref.name)
    Row(Modifier.horizontalScroll(rememberScrollState())){
        for((name,url) in listOf("Spotify" to "https://open.spotify.com/search/",
            "YouTube Music" to "https://music.youtube.com/search?q=","Deezer" to "https://www.deezer.com/search/")){
            TextButton({runCatching { browser.openUri(url+text) }}){Text("$name ↗")}
        }
    }
}

private suspend fun findNew(tag:String,known:Set<String>):List<Ref>{
    val term=tag.take(80).replace("\\","\\\\").replace("\"","\\\"")
    val query=Uri.encode("tag:\"$term\" AND primarytype:album")
    val data=musicBrainz("?query=$query&fmt=json&limit=50","release-group") ?: return emptyList()
    return data.getAsJsonArray("release-groups").mapNotNull {
        val group=it.asJsonObject
        val artist=group.getAsJsonArray("artist-credit")?.firstOrNull()?.asJsonObject?.get("artist")?.asJsonObject?.get("name")?.asString
        if(artist==null || artist.lowercase() in known || artist=="Various Artists") null
        else Ref(Kind.ALBUM,artist,group["title"].asString)
    }.distinctBy { it.artist }.take(6)
}

@Composable fun Discover(rows:List<Play>,catalog:Catalog,labels:Map<String,String>,open:(Ref)->Unit){
    val local by produceState<List<Pair<String,List<Entry>>>?>(null,rows,catalog,labels){
        value=withContext(Dispatchers.Default){suggestions(rows,catalog.history,labels,java.time.Instant.now().epochSecond)}
    }
    val tags=remember(rows,labels){genreChart(rows,labels).take(5).map { it.key }}
    val known=remember(catalog.history){catalog.history.mapTo(hashSetOf()){it.artist.lowercase()}}
    var tag by remember(tags){mutableStateOf(tags.firstOrNull())}
    var result by remember {mutableStateOf<List<Ref>>(emptyList())}
    var status by remember {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    LazyColumn(verticalArrangement=Arrangement.spacedBy(14.dp)){
        item {
            Panel("Fora da sua biblioteca"){
                Text("Busque novos artistas e álbuns pelo gênero do período. Só o gênero é enviado ao MusicBrainz.")
                if(tags.isEmpty()) Text("Selecione um período com gêneros classificados.")
                else {
                    Row(Modifier.horizontalScroll(rememberScrollState())){
                        tags.forEach { t->FilterChip(tag==t,{tag=t;result=emptyList();status=""},{Text(t)},enabled=!busy) }
                    }
                    OutlinedButton({
                        busy=true
                        status=""
                        val selected=tag.orEmpty()
                        scope.launch {
                            try {
                                result=withContext(Dispatchers.IO){findNew(selected,known)}
                                if(result.isEmpty()) status="Sem sugestões novas. Tente outro gênero."
                            } catch(e:CancellationException){throw e}
                            catch(e:Exception){status="MusicBrainz indisponível. Tente novamente."}
                            finally {busy=false}
                        }
                    },enabled=!busy){Text("Buscar sugestões")}
                    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(status.isNotEmpty()) Text(status)
                    val offline=if(result.isEmpty()) offlinePicks(tag.orEmpty(),known) else emptyList()
                    if(offline.isNotEmpty()) Text("Seleção offline • estilos próximos",color=MaterialTheme.colorScheme.primary)
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        items(result+offline){ref ->
                            Column(Modifier.width(174.dp)){
                                DiscoverCard(ref,null,0,null)
                                Streaming(ref)
                            }
                        }
                    }
                }
            }
        }
        if(local==null) item {LinearProgressIndicator(Modifier.fillMaxWidth())}
        local.orEmpty().forEach { (title,entries)->
            if(entries.isNotEmpty()) item {
                Panel(title){
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        items(entries){entry->
                            val ref=entry.ref
                            val url=remember(ref,catalog){
                                if(ref.kind==Kind.ARTIST) catalog.plays(ref).firstNotNullOfOrNull {catalog.cover(it)}
                                else catalog.cover(ref)
                            }
                            DiscoverCard(ref,url,entry.count,open)
                        }
                    }
                }
            }
        }
        item {Text("Sugestões locais usam o período escolhido e o histórico completo. Os números mostram reproduções totais.")}
    }
}

// Small offline selection when the public search is unavailable.
fun offlinePicks(tag:String,known:Set<String>):List<Ref>{
    val pairs=when {
        "metal" in tag -> listOf("Gojira" to "Magma","Alcest" to "Écailles de lune","Baroness" to "Purple")
        "punk" in tag -> listOf("Fugazi" to "Repeater","Amyl and the Sniffers" to "Comfort to Me")
        "rock" in tag || "indie" in tag -> listOf("Slowdive" to "Souvlaki","Foals" to "Total Life Forever","Boogarins" to "Manual")
        "jazz" in tag -> listOf("Nubya Garcia" to "Source","BADBADNOTGOOD" to "IV","Yussef Dayes" to "Black Classical Music")
        "rap" in tag || "hip hop" in tag || "hip-hop" in tag -> listOf("Emicida" to "AmarElo","Little Simz" to "Sometimes I Might Be Introvert")
        "samba" in tag || "mpb" in tag || "bossa" in tag -> listOf("Cartola" to "Cartola","Lô Borges" to "A Via Láctea","Céu" to "Tropix")
        "house" in tag || "techno" in tag || "electro" in tag || "ambient" in tag || "trance" in tag ->
            listOf("Bonobo" to "Migration","Jon Hopkins" to "Immunity","Bicep" to "Isles")
        "pop" in tag -> listOf("Caroline Polachek" to "Pang","Rina Sawayama" to "SAWAYAMA","Jessie Ware" to "What's Your Pleasure?")
        "soul" in tag || "r&b" in tag -> listOf("Cleo Sol" to "Mother","Michael Kiwanuka" to "Kiwanuka")
        "folk" in tag || "country" in tag -> listOf("Adrianne Lenker" to "songs","Nick Drake" to "Pink Moon")
        else -> emptyList()
    }
    return pairs.filterNot { it.first.lowercase() in known }.map {Ref(Kind.ALBUM,it.first,it.second)}
}

@Composable private fun DiscoverCard(ref:Ref,url:String?,count:Int,open:((Ref)->Unit)?){
    Box(Modifier.size(174.dp).clip(RoundedCornerShape(14.dp))
        .then(if(open!=null) Modifier.clickable {open(ref)} else Modifier)){
        Artwork(ref,url,174.dp,square=true,discover=open==null)
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.2f),Color(0xF5091016))))
            .padding(10.dp),verticalArrangement=Arrangement.Bottom){
            Text(ref.name,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium,color=Color.White)
            if(ref.kind!=Kind.ARTIST) Text(ref.artist,maxLines=1,overflow=TextOverflow.Ellipsis,color=Color.White)
            if(count>0) Text(if(count==1)"1 reprodução" else "$count reproduções",style=MaterialTheme.typography.labelMedium,color=Color(0xFF8DF2CE))
        }
    }
}
