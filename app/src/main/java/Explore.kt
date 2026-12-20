package io.github.fractalxg.music

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.GetContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.*
import java.io.File
import java.time.*
import java.time.format.DateTimeFormatter
import android.net.Uri

private val privateName=Regex("private-[0-9-]+[.]img")
fun isPrivatePhoto(name:String)=privateName.matches(name)
private val accent=Color(0xFF8DF2CE)
private val stamp=DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm")
fun atTime(seconds:Long)=Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()).format(stamp)
val Portraits=compositionLocalOf<Map<String,String>> { emptyMap() }
val LoadImages=compositionLocalOf { true }

@Composable fun Artwork(ref:Ref,cover:String?,size:Dp=50.dp){
    val artist=ref.kind==Kind.ARTIST
    val photo=if(artist) Portraits.current[ref.artist] else null
    val ctx=LocalContext.current
    val local=photo!=null && isPrivatePhoto(photo)
    val model=when {
        local -> File(ctx.filesDir,requireNotNull(photo))
        !LoadImages.current -> null
        photo!=null -> photoUrl(photo)
        else -> cover
    }
    val shape=if(artist) CircleShape else RoundedCornerShape(12.dp)
    var failed by remember(model){mutableStateOf(false)}
    Box(Modifier.size(size).clip(shape).background(Brush.linearGradient(listOf(Color(0xFF314B53),Color(0xFF352E56)))),
        contentAlignment=Alignment.Center){
        Text(ref.name.take(1).uppercase(),color=accent,fontWeight=FontWeight.Bold,fontSize=(size.value*.39f).sp)
        if(model!=null) AsyncImage(
            model=remember(model){ImageRequest.Builder(ctx).data(model)
                .addHeader("User-Agent","FractalMusic/${BuildConfig.VERSION_NAME} (https://github.com/fractalxg/fractal-music-android)").build()},
            contentDescription=null,modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Crop,
            onError={failed=true},onSuccess={failed=false})
    }
    if(failed && size>100.dp) Text("Imagem indisponível",style=MaterialTheme.typography.bodySmall)
}

@Composable fun EntryRow(entry:Entry,catalog:Catalog,open:(Ref)->Unit,position:Int?=null,subtitle:String?=null,cover:String?=null){
    val ref=entry.ref
    Row(Modifier.fillMaxWidth().clickable { open(ref) }.padding(vertical=4.dp),
        horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
        if(position!=null) Text(position.toString(),color=accent,fontSize=13.sp)
        Artwork(ref,cover ?: catalog.cover(ref))
        Column(Modifier.weight(1f)){
            Text(ref.name,maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.SemiBold)
            Text(subtitle ?: if(ref.kind==Kind.ARTIST) "Artista" else "${ref.kind.label} · ${ref.artist}",
                color=Color.LightGray,fontSize=13.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
        }
        if(entry.count>0) Text(entry.count.toString(),color=accent)
    }
}

@Composable private fun ArtistButtons(name:String,id:String?,change:(String?)->Unit){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val photo=Portraits.current[name]
    val browser=LocalUriHandler.current
    val picker=rememberLauncherForActivityResult(GetContent()){ uri ->
        if(uri!=null) scope.launch {
            busy=true
            status=runCatching {
                val path=withContext(Dispatchers.IO){
                    val file=File.createTempFile("private-",".img",ctx.filesDir)
                    try {
                        requireNotNull(ctx.contentResolver.openInputStream(uri)).use { src ->
                            file.outputStream().use { out ->
                                val buffer=ByteArray(65536)
                                var bytes=0
                                while(true){
                                    val n=src.read(buffer)
                                    if(n<0) break
                                    bytes+=n
                                    require(bytes<=20*1024*1024)
                                    out.write(buffer,0,n)
                                }
                            }
                        }
                        val options=android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds=true }
                        android.graphics.BitmapFactory.decodeFile(file.path,options)
                        require(options.outWidth>0 && options.outHeight>0)
                        file.name
                    } catch(e:Exception){file.delete();throw e}
                }
                change(path)
                ""
            }.getOrDefault("Escolha uma imagem válida de até 20 MB.")
            busy=false
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedButton({picker.launch("image/*")},enabled=!busy){Text("Escolher foto")}
        if(id!=null && LoadImages.current) OutlinedButton({
            scope.launch {
                busy=true
                status="Consultando MusicBrainz e Wikidata…"
                status=runCatching {
                    val file=withContext(Dispatchers.IO){photoFile(id)}
                    if(file==null) "Nenhuma foto encontrada." else {change(file);"Foto do Wikimedia Commons"}
                }.getOrDefault("Busca indisponível. Tente novamente.")
                busy=false
            }
        },enabled=!busy){Text("Buscar foto")}
        if(photo!=null) TextButton({change(null);status=""},enabled=!busy){Text("Remover")}
    }
    if(photo!=null && !isPrivatePhoto(photo)) TextButton({
        runCatching { browser.openUri("https://commons.wikimedia.org/wiki/File:"+Uri.encode(photo)) }
    }){Text("Wikimedia Commons • créditos e licença")}
    if(status.isNotEmpty()) Text(status)
}

@Composable fun Explore(catalog:Catalog,initial:Ref?,change:(String,String?)->Unit,close:()->Unit){
    var stack by remember { mutableStateOf(listOfNotNull(initial)) }
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<Kind?>(null) }
    val ref=stack.lastOrNull()
    val open:(Ref)->Unit={next ->
        val index=stack.indexOf(next)
        stack=if(index>=0) stack.take(index+1) else stack+next
    }
    val back:()->Unit={if(stack.size>1 || (initial==null && stack.isNotEmpty())) stack=stack.dropLast(1) else close()}
    val results by produceState(emptyList<Entry>(),catalog,query,kind){
        val text=query
        val filter=kind
        value=withContext(Dispatchers.Default){catalog.search(text,filter)}
    }
    val searchScroll=rememberLazyListState()
    LaunchedEffect(query,kind){searchScroll.scrollToItem(0)}
    Dialog(onDismissRequest=back,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)){
        Surface(Modifier.fillMaxSize()){
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal=18.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    TextButton(back){Text("‹ Voltar")}
                    Text(ref?.kind?.label ?: "Pesquisar",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                    TextButton(close){Text("Fechar")}
                }
                if(ref==null){
                    OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,
                        placeholder={Text("Artista, música ou álbum")},shape=RoundedCornerShape(16.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        (listOf(null)+Kind.entries).forEach { k -> FilterChip(kind==k,{kind=k},{Text(k?.label ?: "Tudo")}) }
                    }
                    Text("${results.size} resultados • todo o histórico",color=accent)
                    LazyColumn(state=searchScroll){
                        items(results){EntryRow(it,catalog,open)}
                    }
                } else key(ref){ Details(ref,catalog,open,change) }
            }
        }
    }
}

@Composable private fun Details(ref:Ref,catalog:Catalog,open:(Ref)->Unit,change:(String,String?)->Unit){
    val rows=remember(catalog,ref){catalog.plays(ref)}
    if(rows.isEmpty()){Text("Aguardando biblioteca…");return}
    val stats=remember(rows){statistics(rows,0,LocalDate.now(),ZoneId.systemDefault())}
    val labels=labelsFor(LocalContext.current.getSharedPreferences("genres",0))
    val genre=labels[ref.artist].orEmpty()
    val info by produceState<Profile?>(null,catalog,labels){
        value=withContext(Dispatchers.Default){profile(ref,catalog,labels)}
    }
    val artistId=catalog.artistId(ref.artist) ?: labelsFor(LocalContext.current.getSharedPreferences("resolved",0))[ref.artist]
    val related=remember(rows){Kind.entries.filter { it!=ref.kind }.associateWith {rank(rows,it)}}
    var expanded by remember { mutableStateOf<Set<Kind>>(emptySet()) }
    val biography=if(ref.kind==Kind.ARTIST) biographyPanel(ref.artist,artistId) else null
    LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)){
        item {
            Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,
                verticalArrangement=Arrangement.spacedBy(6.dp)){
                Artwork(ref,catalog.cover(ref),144.dp)
                Text(ref.name,fontSize=24.sp,fontWeight=FontWeight.Bold)
                if(ref.kind==Kind.ARTIST) ArtistButtons(ref.artist,artistId){change(ref.artist,it)}
                else TextButton({open(rows.first().ref(Kind.ARTIST))}){Text(ref.artist)}
                if(genre.isNotBlank()) Text(genre,color=accent)
                Text("${rows.size} reproduções • ${stats.daily.size} dias ativos",color=accent)
                Text("Primeira • "+atTime(rows.last().time),fontSize=13.sp)
                Text("Última • "+atTime(rows.first().time),fontSize=13.sp)
            }
        }
        item { Streaming(ref) }
        item { ProfileSummary(ref,stats,info) }
        if(biography!=null) item { biography() }
        item { Trend(stats) }
        related.forEach { (type,list) ->
            if(type!=Kind.ARTIST && list.isNotEmpty()){
                item {
                    Row(verticalAlignment=Alignment.CenterVertically){
                        val heading=when {
                            type==Kind.SONG && ref.kind==Kind.ARTIST -> "Músicas favoritas"
                            type==Kind.SONG -> "Faixas mais ouvidas"
                            ref.kind==Kind.ARTIST -> "Discografia ouvida"
                            else -> "Álbuns com esta faixa"
                        }
                        Text(heading,Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=19.sp)
                        if(list.size>5) TextButton({expanded=if(type in expanded)expanded-type else expanded+type}){
                            Text(if(type in expanded)"Recolher" else "Ver mais (${list.size})")
                        }
                    }
                }
                itemsIndexed(if(type in expanded) list else list.take(5)){i,entry ->
                    EntryRow(entry,catalog,open,position=i+1)
                }
            }
        }
        if(ref.kind==Kind.ARTIST && !info?.peers.isNullOrEmpty()){
            item { Text("Também em $genre",style=MaterialTheme.typography.titleLarge) }
            items(info?.peers.orEmpty()){EntryRow(it,catalog,open)}
        }
        item { Text("Histórico completo",fontWeight=FontWeight.Bold,fontSize=19.sp) }
        items(rows){ p ->
            Text(p.title+"  ·  "+atTime(p.time),Modifier.fillMaxWidth().clickable { open(p.ref(Kind.SONG)) }.padding(vertical=6.dp))
        }
    }
}
