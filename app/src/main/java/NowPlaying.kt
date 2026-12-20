package io.github.fractalxg.music

import coil.imageLoader
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

private fun clock(ms:Long)="%d:%02d".format(ms/60000,ms/1000%60)

@Composable
fun NowPlaying(catalog:Catalog,colors:Boolean=true,settings:()->Unit){
    val status by monitor.collectAsState()
    val live=status.track
    val accent=MaterialTheme.colorScheme.primary
    if(live==null){
        TextButton(onClick=settings){ Text(status.notice+"  ›") }
        return
    }
    val player=players.entries.firstOrNull { it.value==live.play.source }?.key ?: live.play.source
    val fraction=if(live.eligible) (live.heard.toFloat()/live.goal).coerceIn(0f,1f) else 0f
    val tint=if(live.playing) accent else Color(0xFFFFCA92)
    val label=when(live.registration){
        Registration.WRITING -> "Salvando…"
        Registration.SAVED -> "✓ Scrobble registrado"
        Registration.DUPLICATE -> "Já estava no histórico"
        Registration.ERROR -> "Falha ao salvar o scrobble"
        Registration.WAITING -> when {
            live.duration<=0 -> "Aguardando duração do player"
            live.duration<=30000 -> "Faixas de até 30 s não são registradas"
            !live.eligible -> "Aguardando título e artista"
            else -> "Meta do scrobble · ${clock(live.goal)}"
        }
    }
    val shape=RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(shape)
        .background(Brush.linearGradient(listOf(coverTone(if(colors && LoadImages.current) catalog.cover(live.play) else null),Color(0xFF1A2237))))
        .border(1.dp,Color.White.copy(alpha=.09f),shape).padding(14.dp),
        verticalArrangement=Arrangement.spacedBy(9.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(13.dp)){
            Artwork(live.play.ref(Kind.SONG),catalog.cover(live.play),72.dp)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(2.dp)){
                        for(h in if(live.playing) listOf(6,13,9,5) else listOf(10,10))
                            Box(Modifier.width(2.dp).height(h.dp).background(tint,RoundedCornerShape(1.dp)))
                    }
                    Text(if(live.playing)"Tocando agora" else "Em pausa",color=tint,
                        style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.Bold,maxLines=1)
                    Text("·  $player",color=Color(0xFFC0CFE2),fontSize=11.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                Text(live.play.title.ifBlank { "Título indisponível" },fontWeight=FontWeight.Bold,
                    fontSize=20.sp,lineHeight=24.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(live.play.artist.ifBlank { "Artista indisponível" },color=Color(0xFFCCD7DF),
                    fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        }
        if(live.eligible) LinearProgressIndicator(progress={fraction},color=tint,
            trackColor=Color.White.copy(alpha=.14f),modifier=Modifier.fillMaxWidth().height(5.dp))
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Text(label,Modifier.weight(1f),color=if(live.registration==Registration.ERROR) MaterialTheme.colorScheme.error else accent,
                style=MaterialTheme.typography.labelMedium)
            if(live.eligible) Text("${clock(live.heard)}  ·  ${(fraction*100).toInt()}%",
                style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.Bold)
        }
    }
}

@Composable private fun coverTone(url:String?):Color {
    val ctx=androidx.compose.ui.platform.LocalContext.current
    val fallback=Color(0xFF173A39)
    val tone by produceState(fallback,url){
        value=fallback
        if(url!=null) value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){
            val request=coil.request.ImageRequest.Builder(ctx).data(url).allowHardware(false).size(72).build()
            val bmp=(ctx.imageLoader.execute(request).drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                ?: return@withContext fallback
            var red=0
            var green=0
            var blue=0
            for(i in 0..7) for(j in 0..7){
                val pixel=bmp.getPixel(i*bmp.width/8,j*bmp.height/8)
                red+=android.graphics.Color.red(pixel)
                green+=android.graphics.Color.green(pixel)
                blue+=android.graphics.Color.blue(pixel)
            }
            Color(14+red/200,14+green/200,14+blue/200)
        }
    }
    return tone
}
