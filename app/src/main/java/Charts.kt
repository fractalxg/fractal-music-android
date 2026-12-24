package io.github.fractalxg.music

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val green=Color(0xFF8DF2CE)
private val blue=Color(0xFF91B7FF)
private val br=Locale.forLanguageTag("pt-BR")
private val dateFmt=DateTimeFormatter.ofPattern("dd/MM/yy")
private val monthFmt=DateTimeFormatter.ofPattern("MMMM yyyy",br)

@Composable internal fun Panel(title:String,block:@Composable ColumnScope.()->Unit){
    Surface(color=Color(0xFF1C232C),shape=RoundedCornerShape(20.dp)){
        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text(title,fontWeight=FontWeight.Bold,fontSize=18.sp)
            block()
        }
    }
}

internal data class Rhythm(val metrics:List<Pair<String,Any>>,val record:String?,val comparison:String?)
internal fun rhythm(s:Stats):Rhythm {
    val minutes=estimatedMinutes(s.rows)
    val metrics=listOf("Músicas" to s.tracks,"Álbuns" to s.albums,
        "Média diária" to "%.1f".format(br,s.rows.size.toDouble()/s.span.coerceAtLeast(1)),
        "Sequência" to "${s.streak} dias", "Tempo estimado" to "${minutes/60}h ${minutes%60}min",
        "Dias ativos" to s.daily.size)
    val record=s.daily.maxByOrNull { it.value }?.let { "Recorde no período • ${it.value} em ${it.key.format(dateFmt)}" }
    val comparison=s.previous?.let { old ->
        val delta=if(old>0) "%+.1f%%".format(br,(s.rows.size-old)*100.0/old) else "Sem base percentual"
        "$delta • $old no período anterior"
    }
    return Rhythm(metrics,record,comparison)
}

@Composable fun Summary(s:Stats){
    val (metrics,record,comparison)=remember(s){rhythm(s)}
    Panel("Seu ritmo"){
        metrics.chunked(2).forEach { pair ->
            Row { pair.forEach { (label,n) ->
                Column(Modifier.weight(1f)){
                    Text(label,color=Color.LightGray,fontSize=13.sp)
                    Text(n.toString(),fontWeight=FontWeight.Bold,fontSize=21.sp,color=green)
                }
            } }
        }
        HorizontalDivider()
        record?.let { Text(it) }
        comparison?.let { Text(it,color=blue) }
        Text("Duração das faixas do player ou 3min30 quando desconhecida. A sequência vai até o fim do período ou a véspera.",fontSize=12.sp,color=Color.LightGray)
    }
}

@Composable fun ActivityChart(s:Stats){
    var offset by remember(s.start,s.end){mutableIntStateOf(0)}
    val end=s.end.minusDays(offset.toLong())
    val dates=(13 downTo 0).map { end.minusDays(it.toLong()) }.filter { it>=s.start }
    var pick by remember(dates){mutableStateOf(dates.last())}
    val peak=dates.maxOf { s.daily[it] ?: 0 }.coerceAtLeast(1)
    Panel("Atividade diária"){
        Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween,Alignment.CenterVertically){
            TextButton({offset+=14},enabled=dates.first()>s.start){Text("Anterior")}
            Text(pick.format(dateFmt),color=green)
            TextButton({offset-=14},enabled=offset>0){Text("Próximo")}
        }
        Row(Modifier.height(120.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            dates.forEach { day ->
                val n=s.daily[day] ?: 0
                Box(Modifier.weight(1f).fillMaxHeight().clickable { pick=day },contentAlignment=Alignment.BottomCenter){
                    Box(Modifier.fillMaxWidth().height((3+110*n/peak).dp).background(
                        if(day==pick) green else blue.copy(alpha=if(n==0)0.2f else 0.65f),RoundedCornerShape(5.dp)))
                }
            }
        }
        Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween){
            Text(dates.first().format(dateFmt));Text(end.format(dateFmt))
        }
        Text("${s.daily[pick] ?: 0} reproduções em ${pick.format(dateFmt)}",color=green)
    }
}

@Composable fun CalendarChart(s:Stats){
    var month by remember(s.start,s.end){mutableStateOf(YearMonth.from(s.end))}
    var selected by remember(month){mutableStateOf(minOf(month.atEndOfMonth(),s.end))}
    val first=month.atDay(1).dayOfWeek.value-1
    val peak=s.daily.values.maxOrNull() ?: 1
    Panel("Calendário"){
        Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween,Alignment.CenterVertically){
            TextButton({month=month.minusMonths(1)},enabled=month>YearMonth.from(s.start)){Text("‹",fontSize=26.sp)}
            Text(month.format(monthFmt))
            TextButton({month=month.plusMonths(1)},enabled=month<YearMonth.from(s.end)){Text("›",fontSize=26.sp)}
        }
        Row { "STQQSSD".forEach { Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Text(it.toString())} } }
        repeat((first+month.lengthOfMonth()+6)/7){ week ->
            Row {
                repeat(7){index ->
                    val d=month.atDay(1).plusDays((week*7+index-first).toLong())
                    val n=s.daily[d] ?: 0
                    Box(Modifier.weight(1f).padding(2.dp).aspectRatio(1f)){
                        if(YearMonth.from(d)==month && d in s.start..s.end){
                            val shape=RoundedCornerShape(7.dp)
                            Box(Modifier.fillMaxSize().background(green.copy(alpha=.06f+.8f*n/peak),shape)
                                .then(if(selected==d) Modifier.border(2.dp,Color.White,shape) else Modifier)
                                .clickable {selected=d},contentAlignment=Alignment.Center){
                                Text(d.dayOfMonth.toString(),color=if(n*2>peak)Color.Black else Color.White)
                            }
                        }
                    }
                }
            }
        }
        Text("${selected.format(dateFmt)} • ${s.daily[selected] ?: 0} reproduções")
    }
}

@Composable fun Hours(s:Stats){
    var hour by remember(s){mutableIntStateOf((0..23).maxBy { h -> s.hours.sumOf { it[h] } })}
    val peak=s.hours.maxOf { it.max() }.coerceAtLeast(1)
    Panel("Horários de escuta"){
        Text("Toque numa coluna para consultar a hora.",fontSize=13.sp)
        Row { Spacer(Modifier.width(36.dp)); repeat(6){ Text("%02dh".format(it*4),Modifier.weight(1f),fontSize=12.sp) } }
        s.hours.forEachIndexed { i,line ->
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(listOf("Seg","Ter","Qua","Qui","Sex","Sáb","Dom")[i],Modifier.width(36.dp),fontSize=12.sp)
                line.forEachIndexed { h,n ->
                    Box(Modifier.weight(1f).height(20.dp).padding(horizontal=0.6.dp)
                        .background((if(hour==h) green else blue).copy(alpha=.1f+.9f*n/peak))
                        .clickable {hour=h})
                }
            }
        }
        Text("%02dh • %d reproduções".format(hour,s.hours.sumOf { it[hour] }),color=green)
    }
}

@Composable fun Trend(s:Stats){
    var annual by remember {mutableStateOf(false)}
    val data=remember(s,annual){
        val m=sortedMapOf<String,Int>()
        var cursor=YearMonth.from(s.start)
        while(cursor<=YearMonth.from(s.end) && m.size<3000){
            m[if(annual) cursor.year.toString() else cursor.toString()]=0
            cursor=cursor.plusMonths(if(annual)12 else 1)
            if(annual) cursor=cursor.withMonth(1)
        }
        s.daily.forEach { (d,n) ->
            val key=if(annual)d.year.toString() else YearMonth.from(d).toString()
            m[key]=(m[key] ?: 0)+n
        }
        m.entries.toList()
    }
    if(data.isEmpty()) return
    var index by remember(data){mutableIntStateOf(data.lastIndex)}
    Panel("Evolução"){
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            FilterChip(!annual,{annual=false},{Text("Mensal")})
            FilterChip(annual,{annual=true},{Text("Anual")})
        }
        Canvas(Modifier.fillMaxWidth().height(106.dp).padding(6.dp)){
            val peak=data.maxOf { it.value }.coerceAtLeast(1)
            fun point(i:Int)=Offset(if(data.size==1) size.width/2 else size.width*i/data.lastIndex,
                size.height*(1f-data[i].value.toFloat()/peak))
            for(i in 1..data.lastIndex) drawLine(blue,point(i-1),point(i),3.dp.toPx())
            drawCircle(green,6.dp.toPx(),point(index))
        }
        if(data.size>1) Slider(index.toFloat(),{index=it.roundToInt()},valueRange=0f..data.lastIndex.toFloat())
        Text("${data[index].key} • ${data[index].value} reproduções",color=green)
    }
}

@Composable fun GenreRing(s:Stats){
    val prefs=LocalContext.current.getSharedPreferences("genres",0)
    val labels=labelsFor(prefs)
    val chart=remember(s,labels){genreChart(s.rows,labels)}
    val total=chart.sumOf { it.value }
    val colors=listOf(green,blue,Color(0xFFFFBC81),Color(0xFFD1A4FF),Color(0xFFFF94AB),Color.Gray)
    Panel("Distribuição de gêneros"){
        if(total==0) Text("Use Rankings → Gêneros para classificar artistas.")
        else {
            val slices=chart.take(5).map { it.key to it.value }+
                if(chart.size>5) listOf("Outros" to chart.drop(5).sumOf { it.value }) else emptyList()
            Box(Modifier.align(Alignment.CenterHorizontally).size(148.dp),contentAlignment=Alignment.Center){
                Canvas(Modifier.size(122.dp)){
                    var start=-90f
                    slices.forEachIndexed { i,(_,n) ->
                        val angle=360f*n/total
                        drawArc(colors[i],start,angle,false,style=Stroke(18.dp.toPx()))
                        start+=angle
                    }
                }
                Text("$total",fontWeight=FontWeight.Bold)
            }
            slices.forEachIndexed { i,(name,n) ->
                Row { Text(name,Modifier.weight(1f),color=colors[i]);Text("%.1f%%".format(br,100.0*n/total)) }
            }
            Text("Base de $total reproduções classificadas.",fontSize=12.sp)
        }
    }
}
