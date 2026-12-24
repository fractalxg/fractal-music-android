package io.github.fractalxg.music

import android.content.SharedPreferences
import android.graphics.*
import android.text.TextPaint
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal data class HomeSnapshot(val period:String,val count:Int,val artists:Int,
    val tiles:List<Tile>,val lines:Int,val columns:Int,val summary:Rhythm?=null){
    val gap=8f
    val side=(1210f-gap*(columns-1))/columns
    val height=(if(tiles.isEmpty()) 274 else (334+lines*side+(lines-1)*gap).toInt()) + if(summary==null) 0 else 320
}
internal fun snapshotOfWall(period:String,stats:Stats,tiles:List<Tile>,first:Int,settings:WallSettings,showSummary:Boolean=false):HomeSnapshot {
    val count=settings.shown(tiles.size)
    val lines=settings.rows(count)
    val columns=minOf(settings.columns,(count+lines-1)/lines).coerceAtLeast(1)
    val start=(first/lines*lines).coerceIn(0,((count+lines-1)/lines-columns).coerceAtLeast(0)*lines)
    return HomeSnapshot(period,stats.rows.size,stats.artists,tiles.subList(start,minOf(count,start+columns*lines)).toList(),lines,columns,if(showSummary) rhythm(stats) else null)
}

internal fun homeImage(home:HomeSnapshot,images:List<Bitmap?>,format:CardFormat?):Bitmap{
    val width=format?.width ?: 1280
    val height=format?.height ?: home.height.coerceAtMost(2400)
    val bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(bitmap)
    val wide=format==CardFormat.DESKTOP
    val empty=home.tiles.isEmpty()
    val header=when(format){
        CardFormat.PHONE -> 324f
        CardFormat.FEED -> 250f
        else -> 274f
    }
    val top=if(empty) height.toFloat() else header+when {
        home.summary==null || wide -> 0f
        format==CardFormat.PHONE -> 396f
        else -> 320f
    }
    val split=wide && home.summary!=null
    val right=if(split) 780f else width.toFloat()
    val bottom=when {
        split || home.summary==null -> top
        empty -> top*.42f
        else -> header
    }
    val paint=TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    paint.shader=LinearGradient(0f,0f,right,bottom,0xff8df2ce.toInt(),0xff88a8f6.toInt(),Shader.TileMode.CLAMP)
    canvas.drawRect(0f,0f,right,bottom,paint)
    paint.shader=null
    fun label(text:String,x:Float,y:Float,size:Float,max:Float,color:Int,bold:Boolean=false){
        paint.color=color
        paint.typeface=if(bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        paint.textSize=size
        val length=paint.measureText(text)
        if(length>max) paint.textSize*=max/length
        canvas.drawText(text,x,y,paint)
    }
    val ink=0xff101419.toInt()
    val unit=minOf(bottom/274f,right/600f)
    val left=right*.05f
    val center=bottom/2
    paint.letterSpacing=.13f
    label(home.period,left,center-65*unit,25*unit,right*.9f,ink)
    paint.letterSpacing=0f
    label("%,d".format(home.count),left,center+32*unit,94*unit,right*.9f,ink,true)
    label("reproduções  /  ${home.artists} artistas",left,center+92*unit,34*unit,right*.9f,ink)
    home.summary?.let { summary ->
        val x=if(split) right else 0f
        val y=if(split) 0f else bottom
        val w=width-x
        paint.color=0xff1c232c.toInt()
        canvas.drawRect(x,y,width.toFloat(),top,paint)
        val u=minOf((top-y)/320f,w/810f)
        val base=y+(top-y-320*u)/2
        val mint=0xff8df2ce.toInt()
        label("Seu ritmo",x+w*.05f,base+43*u,34*u,w*.9f,Color.WHITE,true)
        summary.metrics.forEachIndexed { i,(name,value) ->
            val a=x+w*(.05f+i%3*.31f)
            val b=base+(87+i/3*90)*u
            label(name,a,b,23*u,w*.28f,Color.LTGRAY)
            label(value.toString(),a,b+42*u,38*u,w*.28f,mint,true)
        }
        summary.record?.let { label(it,x+w*.05f,base+283*u,23*u,w*.45f,Color.WHITE) }
        summary.comparison?.let { label(it,x+w*.52f,base+283*u,23*u,w*.44f,0xff91b7ff.toInt()) }
    }
    if(empty) return bitmap
    // Balance row lengths so even a partial page covers the entire canvas.
    val n=home.tiles.size
    val rows=if(format==null) minOf(home.lines,n) else
        kotlin.math.sqrt(n*(height-top)/width).roundToInt().coerceIn(1,n)
    val rowHeight=(height-top)/rows
    val order=if(format==null) home.tiles.indices.sortedBy { it%rows } else home.tiles.indices.toList()
    var index=0
    repeat(rows){r->
        val cols=n/rows+if(r<n%rows) 1 else 0
        val cell=width.toFloat()/cols
        repeat(cols){c->
            val i=order[index++]
            val dst=RectF(kotlin.math.round(c*cell),kotlin.math.round(top+r*rowHeight),
                kotlin.math.round((c+1)*cell),kotlin.math.round(top+(r+1)*rowHeight))
            val image=images.getOrNull(i)
            if(image!=null){
                val scale=maxOf(dst.width()/image.width,dst.height()/image.height)
                canvas.save()
                canvas.clipRect(dst)
                canvas.translate(dst.centerX(),dst.centerY())
                canvas.scale(scale,scale)
                paint.color=Color.WHITE
                canvas.drawBitmap(image,null,RectF(-image.width/2f,-image.height/2f,image.width/2f,image.height/2f),paint)
                canvas.restore()
            } else {
                paint.color=0xff29333f.toInt()
                canvas.drawRect(dst,paint)
                val size=minOf(cell,rowHeight)*.24f
                paint.textAlign=Paint.Align.CENTER
                label(home.tiles[i].ref.name.take(1).uppercase(),dst.centerX(),dst.centerY()+size*.35f,size,cell,0xffc1d3db.toInt())
                paint.textAlign=Paint.Align.LEFT
            }
        }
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
                            ctx.storyBitmap(StoryImage(tile.ref,link),(1800 / kotlin.math.sqrt(home.tiles.size.toDouble())).toInt().coerceIn(320,1080))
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
