package io.github.fractalxg.music

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import java.io.File
import java.time.*

data class Slide(val heading:String,val big:String,val caption:String,val focus:Ref?=null,val art:List<Ref> = emptyList())
data class Recap(val dates:String,val slides:List<Slide>)

fun recapStart(today:LocalDate,mode:Int,offset:Long):LocalDate=when(mode){
    0->today.with(java.time.DayOfWeek.MONDAY).minusWeeks(offset)
    1->today.withDayOfMonth(1).minusMonths(offset)
    else->today.withDayOfYear(1).minusYears(offset)
}
fun recap(history:List<Play>,labels:Map<String,String>,today:LocalDate,mode:Int,offset:Long,zone:ZoneId):Recap {
    val start=recapStart(today,mode,offset)
    val end=minOf(today,recapStart(today,mode,offset-1).minusDays(1))
    val dates=start.format(shortDate)+" – "+end.format(shortDate)
    val from=start.atStartOfDay(zone).toEpochSecond()
    val exclusiveEnd=end.plusDays(1).atStartOfDay(zone).toEpochSecond()
    val rows=history.filter { it.time in from until exclusiveEnd }
    if(rows.isEmpty()) return Recap(dates,emptyList())
    val artists=rank(rows,Kind.ARTIST)
    val songs=rank(rows,Kind.SONG)
    val top=artists.first()
    val minutes=estimatedMinutes(rows)
    val covers=recapRefs(rows)
    val song=songs.first().ref
    val slides=mutableListOf(
        Slide("Seu som em números",if(rows.size==1)"1 reprodução" else "${rows.size} reproduções","${artists.size} artistas · ${songs.size} músicas · cerca de ${minutes/60}h ${minutes%60}min",art=covers),
        Slide("Artista mais ouvido",top.ref.name,if(top.count==1)"1 reprodução" else "${top.count} reproduções",top.ref,covers.filter {it.artist==top.ref.artist}),
        Slide("Sua faixa favorita",songs.first().ref.name,"${songs.first().ref.artist} · ${songs.first().count} reproduções",song,
            (recapRefs(rows.filter {it.ref(Kind.SONG)==song})+song).distinct()))
    rank(rows,Kind.ALBUM).firstOrNull()?.let {slides+=Slide("Álbum favorito",it.ref.name,"${it.ref.artist} · ${it.count} reproduções",it.ref,listOf(it.ref))}
    genreChart(rows,labels).firstOrNull()?.let {slides+=Slide("Gênero em destaque",it.key,"${it.value} reproduções classificadas nesse gênero",
        art=covers.filter {ref->labels[ref.artist]?.trim()?.lowercase()==it.key})}
    val albums=covers.filter {it.kind==Kind.ALBUM}
    val singles=covers.filter {it.kind==Kind.SONG}
    if(albums.isNotEmpty()) slides+=Slide("Mural de álbuns",if(albums.size==1)"1 álbum" else "${albums.size} álbuns",
        "Capas disponíveis em ordem de reproduções.",art=albums)
    if(singles.isNotEmpty()) slides+=Slide("Singles e faixas sem álbum",if(singles.size==1)"1 faixa" else "${singles.size} faixas",
        "Escutas sem álbum informado no período.",art=singles)
    val unique=songs.size*100/rows.size
    slides+=(when {
        rows.size<5 -> Slide("Seu perfil","Primeiros acordes","Poucos registros para identificar um padrão.")
        top.count*2>=rows.size -> Slide("Seu perfil","Fã de carteirinha","Pelo menos metade das escutas foi de ${top.ref.name}.")
        unique>=70 -> Slide("Seu perfil","Explorador musical","A cada 100 escutas, cerca de $unique faixas diferentes.")
        else -> Slide("Seu perfil","No modo replay","${rows.size-songs.size} escutas foram repetições de faixas do período.")
    }).copy(art=covers)
    val earlier=start.minusYears(1).atStartOfDay(zone).toEpochSecond()
    val lastDay=if(mode!=0 && end.dayOfMonth==end.lengthOfMonth()) end.minusYears(1).withDayOfMonth(1).plusMonths(1)
        else end.minusYears(1).plusDays(1)
    val limit=lastDay.atStartOfDay(zone).toEpochSecond()
    val prior=history.filter { it.time in earlier until limit }
    val old=prior.size
    slides+=Slide("Um ano atrás","${rows.size} agora",if(old==0)"Sem registros nas mesmas datas do ano anterior."
        else "$old nas mesmas datas do ano anterior · diferença de %+d".format(rows.size-old),art=if(old==0)covers else recapRefs(prior))
    return Recap(dates,slides)
}

internal fun cardIntent(ctx:Context,date:String,slide:Slide,art:Bitmap?=null):Intent {
    val bitmap=Bitmap.createBitmap(1080,1350,Bitmap.Config.ARGB_8888)
    val canvas=android.graphics.Canvas(bitmap)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader=android.graphics.LinearGradient(0f,0f,1080f,1350f,0xff123b42.toInt(),0xff422969.toInt(),Shader.TileMode.CLAMP)
    canvas.drawPaint(paint)
    paint.shader=null
    paint.color=0xff98ffdc.toInt()
    paint.textSize=39f
    paint.isFakeBoldText=true
    canvas.drawText("FRACTAL   /   MUSIC",76f,120f,paint)
    canvas.drawText(date,76f,1280f,paint)
    if(art!=null) canvas.drawBitmap(art,(1080-art.width)/2f,170f+(458-art.height)/2f,null)
    canvas.drawText(slide.heading,76f,if(art==null)355f else 700f,paint)
    paint.color=android.graphics.Color.WHITE
    fun block(text:String,y:Float,size:Float,lines:Int){
        val style=android.text.TextPaint(paint).apply { textSize=size }
        val layout=android.text.StaticLayout.Builder.obtain(text,0,text.length,style,920)
            .setMaxLines(lines).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
        canvas.save()
        canvas.translate(76f,y)
        layout.draw(canvas)
        canvas.restore()
    }
    block(slide.big,if(art==null)410f else 730f,if(art==null)82f else 68f,3)
    paint.isFakeBoldText=false
    block(slide.caption,if(art==null)805f else 1000f,if(art==null)46f else 38f,4)
    val folder=File(ctx.cacheDir,"cards").apply {mkdirs()}
    folder.listFiles()?.filter {it.lastModified()<System.currentTimeMillis()-86400000}?.forEach { it.delete() }
    val file=File.createTempFile("fractal-",".png",folder)
    try {file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }} finally {bitmap.recycle()}
    val uri=FileProvider.getUriForFile(ctx,ctx.packageName+".updates",file)
    return Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM,uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

@Composable fun Story(history:List<Play>,labels:Map<String,String>,today:LocalDate,catalog:Catalog){
    var mode by remember {mutableIntStateOf(1)}
    var offset by remember {mutableLongStateOf(0L)}
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val zone=ZoneId.systemDefault()
    val earliest=remember(history){history.minOfOrNull {it.time} ?: 0L}
    Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Row(Modifier.horizontalScroll(rememberScrollState())){
            listOf("Semana","Mês","Ano").forEachIndexed {i,title ->
                FilterChip(mode==i,{mode=i;offset=0},{Text(title)})
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            TextButton({offset++},enabled=history.isNotEmpty() && recapStart(today,mode,offset).atStartOfDay(zone).toEpochSecond()>earliest){Text("‹ Anterior")}
            TextButton({offset--},enabled=offset>0){Text("Seguinte ›")}
        }
        key(mode,offset){
            val data by produceState<Recap?>(null,history,labels,today){
                value=withContext(Dispatchers.Default){recap(history,labels,today,mode,offset,zone)}
            }
            val report=data
            if(report==null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if(report.slides.isEmpty()) Text("${report.dates} • Sem registros")
            else key(report){
                var index by remember { mutableIntStateOf(0) }
                var auto by remember { mutableStateOf(false) }
                var error by remember { mutableStateOf(false) }
                var saving by remember { mutableStateOf(false) }
                val slide=report.slides[index]
                val portraits=Portraits.current
                val online=LoadImages.current
                val sources=remember(slide,catalog,portraits,online){
                    storyImages(slide,catalog,portraits,online,ctx.filesDir)
                }
                var art by remember(index,sources){mutableStateOf<Bitmap?>(null)}
                var loading by remember(index,sources){mutableStateOf(sources.isNotEmpty())}
                LaunchedEffect(index,sources){
                    ctx.loadStoryArt(sources,slide.focus!=null){art=it}
                    loading=false
                }
                val fade=remember(index){androidx.compose.animation.core.Animatable(0f)}
                LaunchedEffect(index){fade.animateTo(1f,androidx.compose.animation.core.tween(450))}
                LaunchedEffect(index,auto){
                    if(auto){
                        delay(5500)
                        if(index<report.slides.lastIndex) index++ else auto=false
                    }
                }
                LinearProgressIndicator(progress={(index+1f)/report.slides.size},modifier=Modifier.fillMaxWidth())
                Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF123B42),Color(0xFF422969))),RoundedCornerShape(24.dp))
                    .padding(24.dp),verticalArrangement=Arrangement.spacedBy(20.dp)){
                    Text("FRACTAL   /   ${report.dates}",color=Color(0xFF98FFDC))
                    Column(Modifier.graphicsLayer {alpha=fade.value;translationY=32*(1-fade.value)},verticalArrangement=Arrangement.spacedBy(12.dp)){
                        val image=art
                        if(image!=null) Image(image.asImageBitmap(),"Arte da retrospectiva",
                            Modifier.fillMaxWidth().heightIn(max=220.dp).aspectRatio(image.width.toFloat()/image.height))
                        else if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else Text(if(online)"Sem imagem disponível para este destaque" else "Imagens online desativadas em Ajustes",
                            style=MaterialTheme.typography.bodySmall)
                        Text(slide.heading)
                        Text(slide.big,fontSize=32.sp,lineHeight=37.sp,fontWeight=FontWeight.Bold)
                        Text(slide.caption)
                    }
                    Text("${index+1} / ${report.slides.size}")
                }
                Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween){
                    TextButton({auto=false;index--},enabled=index>0){Text("Voltar")}
                    Button({if(!auto && index==report.slides.lastIndex)index=0;auto=!auto}){Text(if(auto)"Pausar" else "Reproduzir")}
                    TextButton({auto=false;index++},enabled=index<report.slides.lastIndex){Text("Avançar")}
                }
                OutlinedButton({
                    auto=false
                    val sharedArt=art
                    saving=true
                    scope.launch {
                        try {
                            val intent=withContext(Dispatchers.IO){cardIntent(ctx,report.dates,slide,sharedArt)}
                            ctx.startActivity(Intent.createChooser(intent,"Compartilhar card"))
                        }catch(e:Exception){error=true}finally{saving=false}
                    }
                },enabled=!saving && (!loading || art!=null)){Text("Compartilhar card")}
                if(error) Text("Não foi possível compartilhar a imagem.")
            }
        }
    }
}
