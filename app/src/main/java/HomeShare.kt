package io.github.fractalxg.music

import android.content.SharedPreferences
import android.graphics.*
import android.text.TextPaint
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal data class HomeSnapshot(val period:String,val count:Int,val artists:Int,
    val tiles:List<Tile>,val lines:Int,val columns:Int){
    val gap=8f
    val side=(1210f-gap*(columns-1))/columns
    val height=if(tiles.isEmpty()) 274 else (334+lines*side+(lines-1)*gap).toInt()
}
internal fun snapshotOfWall(period:String,stats:Stats,tiles:List<Tile>,first:Int,settings:WallSettings):HomeSnapshot {
    val count=settings.shown(tiles.size)
    val lines=settings.rows(count)
    val columns=minOf(settings.columns,(count+lines-1)/lines).coerceAtLeast(1)
    val start=(first/lines*lines).coerceIn(0,((count+lines-1)/lines-columns).coerceAtLeast(0)*lines)
    return HomeSnapshot(period,stats.rows.size,stats.artists,tiles.subList(start,minOf(count,start+columns*lines)).toList(),lines,columns)
}

internal fun homeImage(home:HomeSnapshot,images:List<Bitmap?>,format:CardFormat?):Bitmap{
    val width=format?.width ?: 1280
    val height=format?.height ?: home.height.coerceAtMost(2400)
    val bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(bitmap)
    canvas.drawColor(0xff101116.toInt())
    val scale=minOf(width/1280f,height.toFloat()/home.height)
    canvas.translate((width-1280*scale)/2,(height-home.height*scale)/2)
    canvas.scale(scale,scale)
    val paint=TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    paint.shader=LinearGradient(25f,17f,1255f,257f,0xff8df2ce.toInt(),0xff88a8f6.toInt(),Shader.TileMode.CLAMP)
    canvas.drawRoundRect(25f,17f,1255f,257f,38f,38f,paint)
    paint.shader=null
    paint.color=0xff101419.toInt()
    paint.textSize=21f
    paint.letterSpacing=.16f
    canvas.drawText(home.period,60f,80f,paint)
    paint.letterSpacing=0f
    paint.typeface=Typeface.create("sans-serif-black",Typeface.NORMAL)
    paint.textSize=72f
    canvas.drawText("%,d".format(home.count),58f,161f,paint)
    paint.typeface=Typeface.DEFAULT
    paint.textSize=28f
    canvas.drawText("reproduções  /  ${home.artists} artistas",60f,212f,paint)
    if(home.tiles.isEmpty()) return bitmap
    paint.color=0xff1c232c.toInt()
    canvas.drawRoundRect(25f,289f,1255f,home.height-25f,32f,32f,paint)
    val side=home.side
    home.tiles.forEachIndexed {i,tile->
        val x=35f+i/home.lines*(side+home.gap)
        val y=299f+i%home.lines*(side+home.gap)
        val dst=RectF(x,y,x+side,y+side)
        canvas.save()
        canvas.clipPath(Path().apply {addRoundRect(dst,15f,15f,Path.Direction.CW)})
        val image=images.getOrNull(i)
        if(image!=null){
            val edge=minOf(image.width,image.height)
            val a=(image.width-edge)/2
            val b=(image.height-edge)/2
            canvas.drawBitmap(image,Rect(a,b,a+edge,b+edge),dst,paint)
        } else {
            canvas.drawColor(0xff29333f.toInt())
            paint.color=0xffc1d3db.toInt()
            paint.textSize=side*.24f
            paint.textAlign=Paint.Align.CENTER
            canvas.drawText(tile.ref.name.take(1).uppercase(),x+side/2,y+side*.58f,paint)
        }
        canvas.restore()
    }
    return bitmap
}

@Composable internal fun HomeShare(home:HomeSnapshot,prefs:SharedPreferences,close:()->Unit){
    val ctx=LocalContext.current
    var images by remember(home){mutableStateOf<List<Bitmap?>?>(null)}
    var done by remember(home){mutableIntStateOf(0)}
    LaunchedEffect(home){
        val limit=Semaphore(3)
        images=home.tiles.map { tile->async {
            val image=limit.withPermit {
                try {
                    withTimeoutOrNull(10000){
                        withContext(Dispatchers.IO){
                            val link=sessionLinks.get(tile.ref) ?: tile.url
                            ctx.storyBitmap(StoryImage(tile.ref,link),home.side.toInt().coerceIn(250,620))
                        }
                    }
                } catch(e:CancellationException){throw e}
                catch(e:Exception){null}
            }
            done++
            image
        }}.awaitAll()
    }
    val loaded=images
    if(loaded==null) AlertDialog(onDismissRequest=close,title={Text("Preparando mural")},text={
        Column {
            Text("$done de ${home.tiles.size} capas")
            LinearProgressIndicator()
        }
    },confirmButton={TextButton(close){Text("Cancelar")}})
    else FormatDialog(prefs,true,loaded.count {it==null},close){format->homeImage(home,loaded,format)}
}
