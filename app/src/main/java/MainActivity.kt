package io.github.fractalxg.music

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.List as ListIcon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.time.*
import java.time.format.DateTimeFormatter

val players=mapOf("YouTube Music" to "com.google.android.apps.youtube.music","Spotify" to "com.spotify.music","YouTube" to "com.google.android.youtube","Poweramp" to "com.maxmpz.audioplayer","VLC" to "org.videolan.vlc")
private val mint=Color(0xFF8DF2CE)
private val night=Color(0xFF101419)
class MainActivity:ComponentActivity(){
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        val restart=!syncPrefs().getBoolean("batch102",false)
        if(restart) getSharedPreferences("coverMisses",0).edit().clear().apply()
        scheduleMetadata(restart=restart)
        if(restart) syncPrefs().edit().putBoolean("batch102",true).apply()
        setContent {
            MaterialTheme(colorScheme=darkColorScheme(primary=mint,background=night)){
                Surface(Modifier.fillMaxSize()){ Dashboard() }
            }
        }
    }

    @Composable fun Dashboard(){
        val db=remember { MusicDb.get(this) }
        val history by remember { db.library().history() }.collectAsState(emptyList())
        val scope=rememberCoroutineScope()
        var message by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var release by remember { mutableStateOf<Release?>(null) }
        var page by rememberSaveable { mutableIntStateOf(0) }
        val settings=page==4
        androidx.activity.compose.BackHandler(page!=0){page=0}
        var tab by rememberSaveable { mutableIntStateOf(0) }
        var days by rememberSaveable { mutableIntStateOf(LAST_24_HOURS) }
        var fromDay by rememberSaveable {mutableLongStateOf(LocalDate.now().minusDays(6).toEpochDay())}
        var toDay by rememberSaveable {mutableLongStateOf(LocalDate.now().toEpochDay())}
        var feature by rememberSaveable {mutableStateOf("")}
        val importFile:(Uri?)->Unit={ uri ->
            if(uri!=null) scope.launch {
                busy=true
                message="Importando histórico…"
                message=withContext(Dispatchers.IO){
                    importDocument(uri,db){ message=it }
                }
                busy=false
                scheduleMetadata(true)
                scheduleCovers()
            }
        }
        val picker=rememberLauncherForActivityResult(GetContent(),importFile)
        val permission=rememberLauncherForActivityResult(StartActivityForResult()){
            if(packageManager.canRequestPackageInstalls()) runCatching { validate(); install() }
                .onFailure { message="Falha ao validar o APK" }
            else message="Instalação não autorizada"
        }
        suspend fun checkVersion(manual:Boolean){
            runCatching { withContext(Dispatchers.IO){latest()} }
                .onSuccess { release=it; if(manual) message=if(it==null) "Versão atual" else "Atualização disponível" }
                .onFailure { if(manual) message="Não foi possível consultar a versão" }
        }
        LaunchedEffect(Unit){ if(!BuildConfig.DEBUG) checkVersion(false) }
        val backup=rememberLauncherForActivityResult(CreateDocument("application/json")){ uri ->
            if(uri!=null) scope.launch {
                busy=true
                message="Salvando backup…"
                message=withContext(Dispatchers.IO){
                    runCatching {
                        val snapshot=db.library().snapshot()
                        val labels=getSharedPreferences("genres",0).all.mapValues { it.value.toString() }
                        requireNotNull(contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use {
                            writeBackup(snapshot,labels,it)
                        }
                        "Backup salvo • ${snapshot.size} reproduções"
                    }.getOrDefault("Não foi possível salvar. Descarte a cópia incompleta e tente novamente.")
                }
                busy=false
            }
        }
        val restore=rememberLauncherForActivityResult(GetContent()){ uri ->
            if(uri!=null) scope.launch {
                busy=true
                message="Restaurando backup…"
                message=withContext(Dispatchers.IO){
                    runCatching {
                        val result=requireNotNull(contentResolver.openInputStream(uri)).bufferedReader().use { db.restoreBackup(it) }
                        val prefs=getSharedPreferences("genres",0)
                        val edit=prefs.edit()
                        result.genres.forEach { (name,value) -> if(prefs.getString(name,"").isNullOrBlank()) edit.putString(name,value) }
                        if(edit.commit()) "Restaurado • ${result.added} novas reproduções"
                        else "Histórico recuperado. Tente restaurar os gêneros novamente."
                    }.getOrDefault("Falha na restauração. Selecione um backup JSON do Fractal Music.")
                }
                busy=false
                scheduleMetadata(true)
                scheduleCovers()
            }
        }
        var today by remember { mutableStateOf(LocalDate.now()) }
        LaunchedEffect(Unit){while(true){delay(60000);today=LocalDate.now()}}
        val zone=ZoneId.systemDefault()
        val period=if(days<0) (toDay-fromDay+1).toInt() else days
        val end=if(days<0) LocalDate.ofEpochDay(toDay) else today
        val filterKey=Triple(days,fromDay,toDay)
        val stats=key(filterKey){ produceState(statistics(emptyList(),period,end,zone,calendar=days<0),history,days,today,zone,if(days==LAST_24_HOURS) page else 0){
            do {
                value=withContext(Dispatchers.Default){ statistics(history,period,end,zone,calendar=days<0) }
                if(days!=LAST_24_HOURS) break
                delay(30000)
            } while(isActive)
        }.value }
        val rows=stats.rows
        val category=if(page==1 && tab<3) tab else -1
        val chart=key(filterKey,category){ produceState(emptyList<Entry>(),rows,category){
            value=emptyList()
            if(category>=0) value=withContext(Dispatchers.Default){rank(rows,Kind.entries[category])}
        }.value }
        val rankings=chart
        val coverIds=observePrefs(remember { getSharedPreferences("coverIds",0) })
        val catalog by produceState(remember { Catalog(emptyList()) },history,coverIds){
            value=withContext(Dispatchers.Default){Catalog(history,coverIds)}
        }
        var explore by remember { mutableStateOf(false) }
        var initial by remember { mutableStateOf<Ref?>(null) }
        val open:(Ref)->Unit={initial=it;explore=true}
        val photos=remember { getSharedPreferences("portraits",0) }
        val portraits=labelsFor(photos)
        val options=remember { getSharedPreferences("options",0) }
        val flags=observePrefs(options)
        val labels=labelsFor(remember {getSharedPreferences("genres",0)})
        LaunchedEffect(history.size){if(history.isNotEmpty()) withContext(Dispatchers.IO){runCatching {refreshWidgets()}}}
        var images by remember { mutableStateOf(options.getBoolean("art",true)) }
        CompositionLocalProvider(Portraits provides portraits,LoadImages provides images){
        if(feature.isNotEmpty()) androidx.compose.ui.window.Dialog(onDismissRequest={feature=""},
            properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)){
            Surface(Modifier.fillMaxSize()){
                Column(Modifier.safeDrawingPadding().padding(16.dp)){
                    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                        Text(feature,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                        TextButton({feature=""}){Text("Fechar")}
                    }
                    if(feature=="Descobrir") Discover(rows,catalog,labels){feature="";open(it)}
                    else Story(history,labels,today,catalog)
                }
            }
        }
        if(explore) Explore(catalog,initial,{artist,file ->
            val previous=portraits[artist]
            photos.edit().putString(artist,file).apply()
            val missing=getSharedPreferences("missingPhotos",0).edit()
            if(file==null) missing.putBoolean(artist,true) else missing.remove(artist)
            missing.apply()
            if(previous!=null && isPrivatePhoto(previous) && previous!=file) java.io.File(filesDir,previous).delete()
        },{explore=false})
        Column(Modifier.fillMaxSize().safeDrawingPadding()){
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),horizontalArrangement=Arrangement.SpaceBetween){
                Text("Fractal Music",fontWeight=FontWeight.Bold,fontSize=24.sp,modifier=Modifier.padding(vertical=10.dp))
                IconButton({initial=null;explore=true}){Icon(Icons.Filled.Search,"Pesquisar biblioteca",tint=mint)}
            }
            if(message.isNotBlank()) Text(message,color=mint,modifier=Modifier.padding(horizontal=16.dp).clickable { if(!busy) message="" })
            Box(Modifier.fillMaxWidth().padding(horizontal=16.dp)){
                NowPlaying(catalog,flags["colors"]!=false){ page=4 }
            }
            val wall=wallSettings(flags)
            val tiles=key(filterKey){
                produceState(emptyList<Tile>(),rows,catalog,images,flags["mosaic"]){
                    value=if(images && flags["mosaic"]!=false) withContext(Dispatchers.Default){mosaic(rows,catalog)} else emptyList()
                }.value
            }
            val grid=remember(filterKey,wall,wall.rows(tiles.size)){androidx.compose.foundation.lazy.grid.LazyGridState()}
            var sharing by remember {mutableStateOf<HomeSnapshot?>(null)}
            sharing?.let { HomeShare(it,options){sharing=null} }
            val scroll=rememberLazyListState()
            LaunchedEffect(page,tab,filterKey){scroll.scrollToItem(0)}
            LazyColumn(Modifier.weight(1f).testTag("feed"),state=scroll,contentPadding=PaddingValues(horizontal=16.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                if(!settings) item {
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        for(n in listOf(0,LAST_24_HOURS,7,30,90,180,365)) FilterChip(days==n,{days=n},{Text(when(n){0->"Tudo"; LAST_24_HOURS->"24 h"; else->"$n d"})})
                        DateFilter(LocalDate.ofEpochDay(fromDay),LocalDate.ofEpochDay(toDay),days<0){a,b->
                            fromDay=a.toEpochDay()
                            toDay=b.toEpochDay()
                            days=-1
                        }
                    }
                }
                if(page==0) item {
                    val periodLabel=when(days){-1->LocalDate.ofEpochDay(fromDay).format(shortDate)+" – "+end.format(shortDate);0->"TODO O HISTÓRICO"; LAST_24_HOURS->"ÚLTIMAS 24 HORAS"; else->"ÚLTIMOS $days DIAS"}
                    Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(mint,Color(0xFF88A8F6))),RoundedCornerShape(24.dp))){
                        Column(Modifier.padding(start=22.dp,top=22.dp,end=60.dp,bottom=22.dp)){
                            Text(periodLabel,color=night,letterSpacing=2.sp,fontSize=11.sp)
                            Text("%,d".format(rows.size),color=night,fontSize=46.sp,fontWeight=FontWeight.Black)
                            Text("reproduções  /  "+stats.artists+" artistas",color=night)
                        }
                        IconButton({
                            sharing=snapshotOfWall(periodLabel,stats,tiles,grid.firstVisibleItemIndex,wall,flags["summary"]!=false)
                        },Modifier.align(androidx.compose.ui.Alignment.CenterEnd).padding(6.dp),enabled=rows.isNotEmpty()){
                            Icon(Icons.Filled.Share,"Compartilhar resumo e mural",tint=night)
                        }
                    }
                }
                if(page==0 && history.isNotEmpty()) item {
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        if(flags["suggest"]!=false) OutlinedButton({feature="Descobrir"}){Text("Descobrir")}
                        if(flags["recap"]!=false) OutlinedButton({feature="Retrospectiva"}){Text("Retrospectiva")}
                    }
                }
                if(settings || history.isEmpty()) item{
                    Button({picker.launch("*/*")},enabled=!busy){Text("Importar JSON do Last.fm")}
                }
                if(settings){
                    item {
                        Diagnostics()
                        Text("Imagens",fontSize=21.sp)
                        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                            Text("Carregar imagens online",Modifier.weight(1f))
                            Switch(images,{images=it;options.edit().putBoolean("art",it).apply();if(it) scheduleMetadata(true);scheduleCovers()})
                        }
                        Text("Capas do Last.fm e fotos do Wikimedia Commons. Fotos escolhidas no celular ficam fora do backup.",fontSize=13.sp)
                        Spacer(Modifier.height(16.dp))
                        SyncPanel()
                        Text("Backup manual",fontSize=21.sp)
                        Text("Salva histórico e gêneros em JSON sem senha. Restaurar mantém os registros e classificações atuais.")
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            OutlinedButton({backup.launch("Fractal-Music-$today.json")},enabled=!busy){Text("Salvar backup")}
                            OutlinedButton({restore.launch("*/*")},enabled=!busy){Text("Restaurar")}
                        }
                        Spacer(Modifier.height(16.dp))
                        Text("Registro automático",fontSize=21.sp)
                        Text("Escolha os players e autorize o acesso às notificações. O app consulta as sessões de mídia e salva o histórico neste celular.")
                        TextButton({startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}){Text("Acesso às notificações")}
                        val prefs=getSharedPreferences("players",0)
                        for((name,id) in players){
                            var on by remember(id){ mutableStateOf(prefs.getBoolean(id,false)) }
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                                Text(name,Modifier.padding(top=10.dp))
                                Switch(on,{on=it;prefs.edit().putBoolean(id,it).apply()})
                            }
                        }
                        AutoBackup()
                        Customize(options,flags)
                        if(!BuildConfig.DEBUG) OutlinedButton({scope.launch { checkVersion(true) }}){Text("Verificar atualizações")}
                    }
                } else if(rows.isEmpty()){
                    item { Text("Nenhuma reprodução neste período.") }
                    if(page==2 && (stats.previous ?: 0)>0) item(key="insights-$filterKey"){ Insights(history,stats,catalog,open) }
                } else if(page==0){
                    if(flags["summary"]!=false) item { Summary(stats) }
                    if(images && flags["mosaic"]!=false) item(key="covers-$filterKey"){ CoverMosaic(tiles,open,wall,grid) }
                    if(flags["chart"]!=false) item { ActivityChart(stats) }
                } else if(page==2){
                    item(key="insights-$filterKey"){ Insights(history,stats,catalog,open) }
                    item { Records(stats) }
                    item { CalendarChart(stats) }
                    item { Hours(stats) }
                    item { Trend(stats) }
                    item { GenreRing(stats) }
                    item(key="genre-$filterKey"){ GenreHistory(stats,labels) }
                } else {
                    if(page==1) item {
                        Row(Modifier.horizontalScroll(rememberScrollState())){
                            listOf("Artistas","Músicas","Álbuns","Gêneros").forEachIndexed { i,label ->
                                TextButton({tab=i}){Text(label,color=if(tab==i)mint else Color.LightGray)}
                            }
                        }
                    }
                    if(page==1 && tab==3) item { Genres(rows) } else if(page==3) items(rows){ p ->
                        EntryRow(Entry(p.ref(Kind.SONG),0),catalog,open,
                            subtitle=p.artist+" • "+atTime(p.time),cover=catalog.cover(p))
                    } else itemsIndexed(rankings){i,entry ->
                        EntryRow(entry,catalog,open,position=i+1)
                        LinearProgressIndicator(progress={entry.count.toFloat()/rankings.first().count},modifier=Modifier.fillMaxWidth().padding(top=6.dp))
                    }
                }
            }
            if(page==0 || settings || release!=null) TextButton(enabled=release!=null && !busy,onClick={
                val r=release ?: return@TextButton
                scope.launch {
                    busy=true
                    runCatching {
                        withContext(Dispatchers.IO){ download(r){message="Baixando $it%"} };audit("update","Download concluído")
                        message=""
                        if(packageManager.canRequestPackageInstalls()) install()
                        else permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:$packageName")))
                    }.onFailure {audit("update","Falha ao baixar, validar ou abrir o APK");message="Atualização falhou. Tente novamente."}
                    busy=false
                }
            }){Text("v"+BuildConfig.VERSION_NAME+ (release?.let {"   •   Atualizar para "+it.name} ?: if(BuildConfig.DEBUG)" • teste" else ""))}
            NavigationBar(Modifier.fillMaxWidth(),windowInsets=WindowInsets(0)){
                listOf("Início","Rankings","Análises","Histórico","Ajustes").forEachIndexed { i,name ->
                    NavigationBarItem(selected=page==i,onClick={page=i},
                        icon={Icon(with(Icons.Filled){listOf(Home,Star,DateRange,Icons.AutoMirrored.Filled.ListIcon,Settings)[i]},null)},
                        label={Text(name,fontSize=10.sp,maxLines=1,softWrap=false)})
                }
            }
        }
    }
    }
}
