package io.github.fractalxg.music

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.material3.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.*

data class Tile(val url:String,val ref:Ref,val plays:Int,val latest:Long)

fun mosaic(rows:List<Play>,catalog:Catalog):List<Tile>{
    val byImage=mutableMapOf<String,Tile>()
    for(p in rows){
        val url=catalog.cover(p) ?: continue
        val key=coverIdentity(url)
        val previous=byImage[key]
        val album=p.ref(Kind.ALBUM)
        val target=if(p.album.isNotBlank() && catalog.cover(album)==url) album else p.ref(Kind.SONG)
        byImage[key]=if(previous==null) Tile(url,target,1,p.time)
            else previous.copy(plays=previous.plays+1,latest=maxOf(previous.latest,p.time))
    }
    return byImage.values.sortedWith(compareByDescending<Tile> { it.plays }.thenByDescending { it.latest }.thenBy { it.url })
}

data class WallSettings(val lines:Int=3,val columns:Int=4,val limit:Int=0){
    fun shown(count:Int)=if(limit==0) count else minOf(limit,count)
    fun rows(count:Int)=(shown(count)/columns).coerceIn(1,lines)
}
fun recapSettings(flags:Map<String,*>)=WallSettings(
    (flags["storyRows"] as? Int ?: 2).coerceIn(1,5),
    (flags["storyColumns"] as? Int ?: 4).coerceIn(1,8),
    (flags["storyLimit"] as? Int ?: 8).coerceAtLeast(0)
)
fun wallSettings(flags:Map<String,*>)=WallSettings(
    (flags["wallRows"] as? Int ?: 3).coerceIn(1,5),
    (flags["wallColumns"] as? Int ?: 4).coerceIn(1,8),
    (flags["wallLimit"] as? Int ?: 0).coerceAtLeast(0)
)

@Composable fun WallOptions(prefs:android.content.SharedPreferences,settings:WallSettings,story:Boolean=false,onEdit:()->Unit={}){
    val prefix=if(story)"story" else "wall"
    val title=if(story)"Configurar retrospectiva" else "Configurar mural"
    var editing by remember {mutableStateOf(false)}
    val total=if(settings.limit==0)"Todas as capas" else "Até ${settings.limit} capas"
    OutlinedButton({onEdit();editing=true}){ Text(title) }
    Text("$total · até ${settings.lines} linhas · ${settings.columns} colunas",style=MaterialTheme.typography.bodySmall)
    if(!editing) return
    var lines by remember {mutableIntStateOf(settings.lines)}
    var columns by remember {mutableIntStateOf(settings.columns)}
    var limit by remember {mutableStateOf(if(settings.limit==0) "" else settings.limit.toString())}
    val valid=limit.isBlank() || (limit.toIntOrNull() ?: 0)>0
    AlertDialog(onDismissRequest={editing=false},title={Text(title)},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text("Máximo de linhas • $lines")
            Slider(lines.toFloat(),{lines=kotlin.math.round(it).toInt()},valueRange=1f..5f,steps=3)
            Text("Colunas visíveis • $columns")
            Slider(columns.toFloat(),{columns=kotlin.math.round(it).toInt()},valueRange=1f..8f,steps=6)
            OutlinedTextField(limit,{if(it.length<=9 && it.all(Char::isDigit)) limit=it},
                label={Text("Limite de capas")},placeholder={Text("Todas")},singleLine=true,
                isError=!valid,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            Text(if(story)"Deixe em branco para incluir todas as capas. Use as setas do mural para ver outras páginas. O compartilhamento inclui só a página visível." else "Deixe em branco para exibir todas. Cada linha adicional exige mais $columns capas. Deslize para ver as demais.")
            TextButton({lines=if(story)2 else 3;columns=4;limit=if(story)"8" else ""}){Text("Restaurar padrão")}
        }
    },confirmButton={TextButton({
        prefs.edit().putInt(prefix+"Rows",lines).putInt(prefix+"Columns",columns)
            .putInt(prefix+"Limit",limit.toIntOrNull() ?: 0).apply()
        editing=false
    },enabled=valid){Text("Salvar")}},dismissButton={TextButton({editing=false}){Text("Cancelar")}})
}

@Composable
fun CoverMosaic(rows:List<Play>,catalog:Catalog,open:(Ref)->Unit,settings:WallSettings){
    val tiles by produceState(emptyList<Tile>(),rows,catalog){
        value=withContext(Dispatchers.Default){mosaic(rows,catalog)}
    }
    val visible=tiles.subList(0,settings.shown(tiles.size))
    if(visible.isEmpty()) return
    BoxWithConstraints(Modifier.testTag("cover-wall").fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF1C232C)).padding(6.dp)){
        val lines=settings.rows(visible.size)
        val count=(visible.size+lines-1)/lines
        val columns=minOf(count,settings.columns).toFloat()
        val side=((maxWidth-4.dp*(columns-1f))/columns).coerceAtMost(220.dp)
        LazyHorizontalGrid(state=remember(settings,lines) { LazyGridState() },rows=GridCells.Fixed(lines),
            modifier=Modifier.height(side*lines+4.dp*(lines-1)).fillMaxWidth(),
            horizontalArrangement=Arrangement.spacedBy(4.dp,androidx.compose.ui.Alignment.CenterHorizontally),
            verticalArrangement=Arrangement.spacedBy(4.dp)){
            items(visible,key={it.url}){ tile ->
                Box(Modifier.testTag("cover-cell").size(side).clip(RoundedCornerShape(7.dp)).background(Color(0xFF29333F))
                    .clickable {open(tile.ref)},contentAlignment=androidx.compose.ui.Alignment.Center){
                    var loading by remember(tile.url){mutableStateOf(true)}
                    if(!loading) Text(tile.ref.name.take(1).uppercase(),color=Color.LightGray)
                    SmartArt(tile.ref,tile.url,Modifier.fillMaxSize(),"${tile.ref.name} · ${tile.ref.artist}",
                        loadingChanged={loading=it})
                    if(loading) CircularProgressIndicator(Modifier.size((side*.32f).coerceAtMost(32.dp)),strokeWidth=2.dp)
                }
            }
        }
    }
}
