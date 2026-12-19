package io.github.fractalxg.music

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.*

data class Tile(val url:String,val ref:Ref,val plays:Int,val latest:Long)

fun mosaic(rows:List<Play>,catalog:Catalog):List<Tile>{
    val byImage=mutableMapOf<String,Tile>()
    for(p in rows){
        val url=catalog.cover(p) ?: continue
        val key=url.substringAfterLast('/').substringBefore('.')
        val previous=byImage[key]
        val album=p.ref(Kind.ALBUM)
        val target=if(p.album.isNotBlank() && catalog.cover(album)==url) album else p.ref(Kind.SONG)
        byImage[key]=if(previous==null) Tile(url,target,1,p.time)
            else previous.copy(plays=previous.plays+1,latest=maxOf(previous.latest,p.time))
    }
    return byImage.values.sortedWith(compareByDescending<Tile> { it.plays }.thenByDescending { it.latest })
}

@Composable
fun CoverMosaic(rows:List<Play>,catalog:Catalog,open:(Ref)->Unit){
    val tiles by produceState(emptyList<Tile>(),rows,catalog){
        value=withContext(Dispatchers.Default){mosaic(rows,catalog)}
    }
    val missing=remember(tiles){mutableStateMapOf<String,Boolean>()}
    val visible by remember(tiles){derivedStateOf { tiles.filterNot { missing.containsKey(it.url) } }}
    if(visible.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF1C232C)).padding(6.dp)){
        val lines=if(visible.size>=8) 2 else 1
        val columns=if(visible.size<=4) visible.size.toFloat() else if(visible.size==8) 4f else 3.65f
        val side=((maxWidth-4.dp*(columns-1f))/columns).coerceAtMost(160.dp)
        LazyHorizontalGrid(rows=GridCells.Fixed(lines),
            modifier=Modifier.height(side*lines+4.dp*(lines-1)).fillMaxWidth(),
            horizontalArrangement=Arrangement.spacedBy(4.dp,androidx.compose.ui.Alignment.CenterHorizontally),
            verticalArrangement=Arrangement.spacedBy(4.dp)){
            items(visible,key={it.url}){ tile ->
                AsyncImage(model=tile.url,contentDescription="${tile.ref.name} · ${tile.ref.artist}",
                    contentScale=ContentScale.Crop,onError={missing[tile.url]=true},
                    modifier=Modifier.size(side).clip(RoundedCornerShape(7.dp))
                        .background(Color(0xFF29333F)).clickable {open(tile.ref)})
            }
        }
    }
}
