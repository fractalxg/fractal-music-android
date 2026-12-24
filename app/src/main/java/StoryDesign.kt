package io.github.fractalxg.music

import android.graphics.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as Ink
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

internal enum class StoryPalette(val base:Long,val wash:Long,val accent:Long,val second:Long){
    NIGHT(0xff101c24,0xff173855,0xff8fffd9,0xff9784ff),
    BASS(0xff19141e,0xff482032,0xffd8ff54,0xffff653d),
    ROCK(0xff19181d,0xff46212a,0xffff9168,0xffeb424c),
    CLUB(0xff10102a,0xff27265c,0xff53faff,0xffaa6aff),
    POP(0xff23132d,0xff572465,0xffffa3db,0xffb391ff),
    SOUL(0xff1c1915,0xff433120,0xffffce73,0xffef794e),
    ROOTS(0xff0e211f,0xff15483e,0xffffdc74,0xff52dfaf)
}
internal fun palette(genre:String):StoryPalette{
    val key=genre.lowercase().replace("hiphop","hip hop")
    fun has(vararg keywords:String)=keywords.any {it in key}
    return when {
        has("trap","hip hop","hip-hop","rap","funk brasileiro","funk carioca","drill","funk")->StoryPalette.BASS
        has("rock","metal","punk","grunge")->StoryPalette.ROCK
        has("electro","eletr","techno","house","dance","trance","edm","drum and bass")->StoryPalette.CLUB
        has("jazz","soul","r&b","blues","classical","folk","country")->StoryPalette.SOUL
        has("samba","pagode","mpb","bossa","brazilian","sertanejo","forró","reggae","latin")->StoryPalette.ROOTS
        has("pop","indie","k-pop")->StoryPalette.POP
        else->StoryPalette.NIGHT
    }
}

private fun phase(progress:Float,delay:Float):Float {
    val t=((progress-delay)/.52f).coerceIn(0f,1f)
    return 1f-(1f-t)*(1f-t)*(1f-t)
}

// All art, including the entrance transforms, stays inside a 960 × 480 viewport.
internal fun drawSleeves(canvas:android.graphics.Canvas,images:List<Bitmap>,theme:StoryPalette,progress:Float,wall:WallSettings?=null){
    canvas.save()
    canvas.clipRect(0,0,960,480)
    val pen=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    pen.shader=LinearGradient(0f,480f,960f,0f,theme.wash.toInt(),theme.base.toInt(),Shader.TileMode.CLAMP)
    canvas.drawRect(0f,0f,960f,480f,pen)
    pen.shader=null
    pen.style=Paint.Style.STROKE
    for(i in 0..25){
        pen.color=if(i%4==0)theme.accent.toInt() else theme.second.toInt()
        pen.alpha=if(images.isEmpty())185 else 100
        pen.strokeWidth=if(i%4==0)5f else 2f
        val y=15f*i
        val curve=Path()
        when(theme){
            StoryPalette.ROCK,StoryPalette.BASS->{
                curve.moveTo(-40f,360f+y)
                curve.lineTo(440f,y-180f)
                curve.lineTo(380f,y+140f)
                curve.lineTo(1020f,y-115f)
            }
            StoryPalette.CLUB,StoryPalette.POP->curve.addOval(RectF(80f-y,80f-y,880f+y,400f+y),Path.Direction.CW)
            else->{
                curve.moveTo(-20f,y+190f)
                curve.cubicTo(380f,y-490f,600f,y+560f,980f,y-20f)
            }
        }
        canvas.drawPath(curve,pen)
    }
    pen.style=Paint.Style.FILL
    pen.alpha=255
    fun sleeve(index:Int,left:Float,top:Float,side:Float,angle:Float){
        val b=images[index]
        val t=phase(progress,.40f*index/(images.size-1).coerceAtLeast(1))
        val cx=left+side/2
        val cy=top+side/2
        canvas.save()
        canvas.translate(0f,(1f-t)*if(index%2==0)90f else -70f)
        canvas.rotate(angle-(1f-t)*10f,cx,cy)
        canvas.scale(.85f+.15f*t,.85f+.15f*t,cx,cy)
        val box=RectF(left,top,left+side,top+side)
        pen.color=0xff000000.toInt()
        pen.alpha=(105*t).toInt()
        canvas.drawRoundRect(left-3,top+6,left+side+4,top+side+12,17f,17f,pen)
        canvas.clipPath(Path().apply {addRoundRect(box,13f,13f,Path.Direction.CW)})
        val crop=minOf(b.width,b.height)
        val x=(b.width-crop)/2
        val y=(b.height-crop)/2
        pen.alpha=(255*t).toInt()
        canvas.drawBitmap(b,Rect(x,y,x+crop,y+crop),box,pen)
        canvas.restore()
    }
    if(wall!=null && images.size>1 && !(images.size==8 && wall.columns==4)){
        val cols=minOf(wall.columns,images.size)
        val rows=(images.size+cols-1)/cols
        val step=minOf(940f/cols,460f/rows)
        images.indices.forEach { i ->
            val row=i/cols
            val rowSize=minOf(cols,images.size-row*cols)
            sleeve(i,(960f-step*rowSize)/2+step*(i%cols)+4,
                (480f-step*rows)/2+step*row+4,step-8,0f)
        }
    } else when(images.size){
        0,1->{
            val x=if(images.isEmpty())480f else 470f+155f*phase(progress,.1f)
            pen.color=0xff101018.toInt()
            canvas.drawCircle(x,240f,196f,pen)
            pen.style=Paint.Style.STROKE
            pen.strokeWidth=2f
            for(i in 0..19){
                pen.color=if(i%4==0)0xff41414d.toInt() else 0xff282834.toInt()
                canvas.drawCircle(x,240f,186f-5*i,pen)
            }
            pen.style=Paint.Style.FILL
            pen.color=theme.accent.toInt()
            canvas.drawCircle(x,240f,75f,pen)
            pen.color=theme.base.toInt()
            canvas.drawCircle(x,240f,12f,pen)
            if(images.isNotEmpty()) sleeve(0,144f,32f,416f,-3f)
        }
        2->{
            sleeve(1,493f,58f,396f,4f)
            sleeve(0,82f,28f,408f,-3f)
        }
        3->{
            sleeve(2,625f,124f,292f,6f)
            sleeve(1,46f,67f,316f,-6f)
            sleeve(0,290f,39f,402f,-1f)
        }
        4,5->{
            for(i in 1 until images.size) sleeve(i,480f+((i-1)%2)*222,22f+((i-1)/2)*222,210f,0f)
            sleeve(0,36f,28f,424f,-2f)
        }
        else->{
            val cols=(images.size+1)/2
            for(i in images.indices){
                val row=i/cols
                val col=i%cols
                val n=if(row==0)cols else images.size-cols
                sleeve(i,(960f-n*226)/2+col*226+6,12f+row*222+(col%2)*16,212f,if(col%2==0)-1f else 1f)
            }
        }
    }
    canvas.restore()
}

@Composable private fun entrance(key:Any):State<Float>{
    val anim=remember(key){Animatable(0f)}
    LaunchedEffect(anim){anim.animateTo(1f,tween(1050,easing=LinearEasing))}
    return anim.asState()
}

@Composable internal fun StoryPoster(report:Recap,index:Int,art:List<Bitmap>,loading:Boolean,wall:WallSettings?){
    val slide=report.slides[index]
    val theme=palette(report.genre)
    val accent=Ink(theme.accent)
    val words=entrance(index)
    val covers=entrance(index to art.isNotEmpty())
    fun reveal(delay:Float)=Modifier.graphicsLayer {
        val t=phase(words.value,delay)
        alpha=t
        translationY=18.dp.toPx()*(1f-t)
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(Ink(theme.wash),Ink(theme.base),Ink(theme.base))))
        .padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Text("FRACTAL",Modifier.weight(1f),color=accent,fontWeight=FontWeight.Black,letterSpacing=2.sp,fontSize=14.sp)
            Text(report.dates,color=Ink.White,fontSize=12.sp)
        }
        Canvas(Modifier.fillMaxWidth().aspectRatio(2f).clip(RoundedCornerShape(14.dp))
            .semantics {contentDescription=if(art.isEmpty())"Disco ilustrado" else "Arte da retrospectiva"}){
            val canvas=drawContext.canvas.nativeCanvas
            canvas.save()
            canvas.scale(size.width/960f,size.height/480f)
            drawSleeves(canvas,art,theme,covers.value,wall)
            canvas.restore()
        }
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp),color=accent)
        Column(Modifier.fillMaxWidth().clipToBounds().testTag("story-copy"),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text(slide.heading,modifier=reveal(.08f),color=accent,fontSize=15.sp,fontWeight=FontWeight.Bold)
            Text(slide.big,modifier=reveal(.19f).drawWithContent {
                val visible=phase(words.value,.21f)
                clipRect(right=size.width*visible){ this@drawWithContent.drawContent() }
            },color=Ink.White,
                fontSize=if(slide.big.length>25)26.sp else 32.sp,lineHeight=36.sp,
                fontWeight=FontWeight.Black,letterSpacing=(-.7).sp)
            Text(slide.caption,modifier=reveal(.34f),fontSize=15.sp,lineHeight=21.sp,color=Ink(0xffe2e5ef))
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Text(report.genre.ifBlank {"Fractal Music"}.uppercase(),Modifier.weight(1f),color=accent,
                fontFamily=FontFamily.Monospace,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text("${index+1}  /  ${report.slides.size}",color=Ink.White,fontFamily=FontFamily.Monospace,fontSize=12.sp)
        }
    }
}
