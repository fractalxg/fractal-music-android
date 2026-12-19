package io.github.fractalxg.music

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private fun clock(ms:Long)="%d:%02d".format(ms/60000,ms/1000%60)

@Composable
fun NowPlaying(catalog:Catalog,page:Int,settings:()->Unit){
    val status by monitor.collectAsState()
    val live=status.track
    val accent=MaterialTheme.colorScheme.primary
    if(live==null){
        TextButton(onClick=settings){ Text(status.notice+"  ›") }
        return
    }
    val player=players.entries.firstOrNull { it.value==live.play.source }?.key ?: live.play.source
    val small=LocalConfiguration.current.screenHeightDp<640
    var expanded by remember(page,small){mutableStateOf(page==0 && !small)}
    val fraction=if(live.eligible) (live.heard.toFloat()/live.goal).coerceAtMost(1f) else 0f
    val state=if(live.playing) "● Tocando agora" else "Ⅱ Em pausa"
    val label=when(live.registration){
                Registration.WRITING -> "Salvando…"
                Registration.SAVED -> "✓ Scrobble registrado"
                Registration.DUPLICATE -> "Já estava no histórico"
                Registration.ERROR -> "Falha ao salvar o scrobble"
                Registration.WAITING -> when {
                    live.duration<=0 -> "Aguardando duração do player"
                    live.duration<=30000 -> "Faixas de até 30 s não são registradas"
                    !live.eligible -> "Aguardando título e artista"
                    else -> "Scrobbler ativo"
                }
            }
    Card(Modifier.fillMaxWidth().clickable(onClickLabel=if(expanded)"Recolher" else "Expandir"){
        expanded=!expanded
    }){
        Column(Modifier.padding(horizontal=12.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                if(!small || expanded) Artwork(live.play.ref(Kind.SONG),catalog.cover(live.play),if(expanded)64.dp else 44.dp)
                Column(Modifier.weight(1f)){
                    Text("$state · $player",color=accent,style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                    val title=live.play.title.ifBlank { "Título indisponível" }
                    val artist=live.play.artist.ifBlank { "Artista indisponível" }
                    Text(if(expanded) title else "$title · $artist",fontWeight=FontWeight.Bold,
                        style=if(expanded) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
                        maxLines=if(expanded)2 else 1,overflow=TextOverflow.Ellipsis)
                    if(expanded) Text(artist,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                Text(if(expanded)"⌃" else "⌄",color=accent)
            }
            if(live.eligible) LinearProgressIndicator(progress={fraction},modifier=Modifier.fillMaxWidth())
            if(expanded && live.eligible) Text("${clock(live.heard)} ouvidos  ·  Meta ${clock(live.goal)}  ·  ${(fraction*100).toInt()}%",
                style=MaterialTheme.typography.bodySmall)
            val compact=if(!expanded && live.eligible && live.registration==Registration.WAITING)
                "${clock(live.heard)} / ${clock(live.goal)} · ${(fraction*100).toInt()}%" else label
            Text(compact,color=if(live.registration==Registration.ERROR) MaterialTheme.colorScheme.error else accent,
                style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
    }
}
