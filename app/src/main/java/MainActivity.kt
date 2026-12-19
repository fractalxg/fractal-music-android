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
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.time.*
import java.time.format.DateTimeFormatter

private val mint=Color(0xFF8DF2CE)
private val night=Color(0xFF101419)
class MainActivity:ComponentActivity(){
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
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
        var settings by remember { mutableStateOf(false) }
        var tab by remember { mutableIntStateOf(0) }
        var days by remember { mutableIntStateOf(0) }
        val importFile:(Uri?)->Unit={ uri ->
            if(uri!=null) scope.launch {
                busy=true
                message="Importando histórico…"
                message=withContext(Dispatchers.IO){
                    importDocument(uri,db){ message=it }
                }
                busy=false
            }
        }
        val picker=rememberLauncherForActivityResult(OpenDocument(),importFile)
        val alternate=rememberLauncherForActivityResult(GetContent(),importFile)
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
        val rows=remember(history,days){
            val cutoff=Instant.now().epochSecond-days*86400L
            history.filter { days==0 || it.time>=cutoff }
        }
        val rankings=remember(rows,tab){
            rows.filter { tab!=2 || it.album.isNotBlank() }.groupingBy {
                when(tab){
                    0 -> it.artist
                    1 -> it.title+" · "+it.artist
                    else -> it.album+" · "+it.artist
                }
            }.eachCount().entries.sortedByDescending { it.value }
        }
        Column(Modifier.safeDrawingPadding().padding(horizontal=18.dp)){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                Text("Fractal Music",fontWeight=FontWeight.Bold,fontSize=24.sp,modifier=Modifier.padding(vertical=10.dp))
                TextButton({settings=!settings}){Text(if(settings)"Voltar" else "Configurações")}
            }
            if(message.isNotBlank()) Text(message,color=mint)
            LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)){
                item {
                    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(mint,Color(0xFF88A8F6))),RoundedCornerShape(24.dp)).padding(22.dp)){
                        Text(if(days==0)"TODO O HISTÓRICO" else "ÚLTIMOS $days DIAS",color=night,letterSpacing=2.sp,fontSize=11.sp)
                        Text("%,d".format(rows.size),color=night,fontSize=46.sp,fontWeight=FontWeight.Black)
                        Text("reproduções  /  "+remember(rows){rows.map { it.artist }.distinct().size}+" artistas",color=night)
                    }
                }
                if(settings || history.isEmpty()) item{
                    Column {
                    Button({picker.launch(arrayOf("application/json","text/*","application/octet-stream"))},enabled=!busy){Text("Importar JSON do Last.fm")}
                    TextButton({alternate.launch("*/*")}, enabled=!busy){Text("Usar outro seletor de arquivos")}
                    }
                }
                if(settings){
                    item {
                        Text("Registro automático",fontSize=21.sp)
                        Text("Escolha os players e autorize o acesso às notificações. O app consulta as sessões de mídia e salva o histórico neste celular.")
                        TextButton({startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}){Text("Acesso às notificações")}
                        val prefs=getSharedPreferences("players",0)
                        for((name,id) in mapOf("YouTube Music" to "com.google.android.apps.youtube.music","Spotify" to "com.spotify.music","YouTube" to "com.google.android.youtube","Poweramp" to "com.maxmpz.audioplayer","VLC" to "org.videolan.vlc")){
                            var on by remember(id){ mutableStateOf(prefs.getBoolean(id,false)) }
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                                Text(name,Modifier.padding(top=10.dp))
                                Switch(on,{on=it;prefs.edit().putBoolean(id,it).apply()})
                            }
                        }
                        if(!BuildConfig.DEBUG) OutlinedButton({scope.launch { checkVersion(true) }}){Text("Verificar atualizações")}
                    }
                } else if(history.isNotEmpty()){
                    item {
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            for(n in listOf(0,7,30,365)) FilterChip(days==n,{days=n},{Text(if(n==0)"Tudo" else "$n d")})
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState())){
                            listOf("Artistas","Músicas","Álbuns","Histórico").forEachIndexed { i,label ->
                                TextButton({tab=i}){Text(label,color=if(tab==i)mint else Color.LightGray)}
                            }
                        }
                    }
                    if(tab==3) items(rows){ p ->
                        Text(p.title,fontWeight=FontWeight.Bold)
                        Text(p.artist+" • "+Instant.ofEpochSecond(p.time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM/yy HH:mm")),color=mint)
                    } else itemsIndexed(rankings){i,entry ->
                        Row(Modifier.fillMaxWidth()){
                            Text("%02d".format(i+1),color=mint,modifier=Modifier.width(42.dp))
                            Text(entry.key,Modifier.weight(1f))
                            Text(entry.value.toString(),fontWeight=FontWeight.Bold)
                        }
                        LinearProgressIndicator(progress={entry.value.toFloat()/rankings.first().value},modifier=Modifier.fillMaxWidth().padding(top=6.dp))
                    }
                }
            }
            TextButton(enabled=release!=null && !busy,onClick={
                val r=release ?: return@TextButton
                scope.launch {
                    busy=true
                    runCatching {
                        withContext(Dispatchers.IO){ download(r){message="Baixando $it%"} }
                        message=""
                        if(packageManager.canRequestPackageInstalls()) install()
                        else permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:$packageName")))
                    }.onFailure {message="Atualização falhou. Tente novamente."}
                    busy=false
                }
            }){Text("v"+BuildConfig.VERSION_NAME+ (release?.let {"   •   Atualizar para "+it.name} ?: if(BuildConfig.DEBUG)" • teste" else ""))}
        }
    }
}
