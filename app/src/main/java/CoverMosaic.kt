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
import androidx.compose.material3.Text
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

fun mosaicLines(count:Int)=when { count>=3 -> 3; else -> count.coerceAtLeast(1) }

@Composable
fun CoverMosaic(rows:List<Play>,catalog:Catalog,open:(Ref)->Unit){
    val visible by produceState(emptyList<Tile>(),rows,catalog){
        value=withContext(Dispatchers.Default){mosaic(rows,catalog)}
    }
    if(visible.isEmpty()) return
    BoxWithConstraints(Modifier.testTag("cover-wall").fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF1C232C)).padding(6.dp)){
        val lines=mosaicLines(visible.size)
        val count=(visible.size+lines-1)/lines
        val columns=if(count<=4) count.toFloat() else 3.65f
        val side=((maxWidth-4.dp*(columns-1f))/columns).coerceAtMost(108.dp)
        LazyHorizontalGrid(state=remember { LazyGridState() },rows=GridCells.Fixed(lines),
            modifier=Modifier.height(side*lines+4.dp*(lines-1)).fillMaxWidth(),
            horizontalArrangement=Arrangement.spacedBy(4.dp,androidx.compose.ui.Alignment.CenterHorizontally),
            verticalArrangement=Arrangement.spacedBy(4.dp)){
            items(visible,key={it.url}){ tile ->
                Box(Modifier.testTag("cover-cell").size(side).clip(RoundedCornerShape(7.dp)).background(Color(0xFF29333F))
                    .clickable {open(tile.ref)},contentAlignment=androidx.compose.ui.Alignment.Center){
                    Text(tile.ref.name.take(1).uppercase(),color=Color.LightGray)
                    SmartArt(tile.ref,tile.url,Modifier.fillMaxSize(),"${tile.ref.name} · ${tile.ref.artist}")
                }
            }
        }
    }
}
