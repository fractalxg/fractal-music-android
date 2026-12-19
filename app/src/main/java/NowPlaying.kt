package io.github.fractalxg.music

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private fun clock(ms:Long)="%d:%02d".format(ms/60000,ms/1000%60)

@Composable
fun NowPlaying(settings:()->Unit){
    val status by monitor.collectAsState()
    val live=status.track
    val accent=MaterialTheme.colorScheme.primary
    if(live==null){
        TextButton(onClick=settings){ Text(status.notice+"  ›") }
        return
    }
    val player=players.entries.firstOrNull { it.value==live.play.source }?.key ?: live.play.source
    Card(Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text((if(live.playing) "●  Tocando agora" else "Ⅱ  Em pausa")+"  ·  "+player,
                color=accent,style=MaterialTheme.typography.labelLarge)
            Text(live.play.title.ifBlank { "Título indisponível" },fontWeight=FontWeight.Bold,
                style=MaterialTheme.typography.titleLarge,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text(live.play.artist.ifBlank { "Artista indisponível" },maxLines=2,overflow=TextOverflow.Ellipsis)
            if(live.eligible){
                val fraction=(live.heard.toFloat()/live.goal).coerceAtMost(1f)
                LinearProgressIndicator(progress={fraction},modifier=Modifier.fillMaxWidth().padding(vertical=4.dp))
                Text("${clock(live.heard)} ouvidos  ·  Meta ${clock(live.goal)}  ·  ${(fraction*100).toInt()}%",
                    style=MaterialTheme.typography.bodySmall)
            }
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
            Text(label,color=if(live.registration==Registration.ERROR) MaterialTheme.colorScheme.error else accent)
        }
    }
}
