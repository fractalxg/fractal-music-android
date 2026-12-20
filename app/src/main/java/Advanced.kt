package io.github.fractalxg.music

import android.app.DatePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.*

val shortDate:DateTimeFormatter=DateTimeFormatter.ofPattern("dd/MM/yy")
fun estimatedMinutes(rows:List<Play>)=(rows.sumOf { it.durationMs.takeIf { ms->ms>0 } ?: 210000L }+30000)/60000
fun longestRun(days:Collection<LocalDate>):Int {
    var best=0
    var current=0
    var previous:LocalDate?=null
    for(d in days.distinct().sorted()){
        current=if(previous?.plusDays(1)==d) current+1 else 1
        best=maxOf(current,best)
        previous=d
    }
    return best
}

@Composable fun DateFilter(start:LocalDate,end:LocalDate,active:Boolean,apply:(LocalDate,LocalDate)->Unit){
    val ctx=LocalContext.current
    val zone=ZoneId.systemDefault()
    fun pick(initial:LocalDate,min:LocalDate?,set:(LocalDate)->Unit){
        DatePickerDialog(ctx,{_,y,m,d->set(LocalDate.of(y,m+1,d))},
            initial.year,initial.monthValue-1,initial.dayOfMonth).apply {
            datePicker.maxDate=System.currentTimeMillis()
            if(min!=null) datePicker.minDate=min.atStartOfDay(zone).toInstant().toEpochMilli()
            setTitle(if(min==null)"Data inicial" else "Data final")
        }.show()
    }
    FilterChip(active,{pick(start,null){a->pick(maxOf(a,end),a){b->apply(a,b)}}},
        {Text(if(active)"${start.format(shortDate)} – ${end.format(shortDate)}" else "Personalizar")})
}

@Composable fun Records(s:Stats){
    val record=remember(s){longestRun(s.daily.keys)}
    var selected by remember(s){mutableStateOf(s.daily.maxByOrNull { it.value }?.key ?: s.end)}
    val first=s.start.minusDays(s.start.dayOfWeek.value-1L)
    val weeks=((s.end.toEpochDay()-first.toEpochDay())/7+1).toInt()
    val max=s.daily.values.maxOrNull() ?: 1
    val tone=MaterialTheme.colorScheme.primary
    Panel("Recordes do período"){
        Text("Maior sequência • $record dias seguidos")
        Text("Dia de pico • ${s.daily.maxByOrNull { it.value }?.key?.format(shortDate)} · $max reproduções")
        if(weeks>1){
            Text("Cada coluna vai de segunda a domingo.",style=MaterialTheme.typography.bodySmall)
            key(first,weeks){
                androidx.compose.foundation.lazy.LazyRow(state=androidx.compose.foundation.lazy.rememberLazyListState(maxOf(0,weeks-12))){
                    items(weeks){week->
                        Column {
                            repeat(7){i->
                                val date=first.plusDays(week*7L+i)
                                val n=s.daily[date] ?: 0
                                val valid=date in s.start..s.end
                                Box(Modifier.size(23.dp).padding(1.dp)
                                    .background(if(valid)tone.copy(alpha=.09f+.91f*n/max) else Color.Transparent,RoundedCornerShape(4.dp))
                                    .then(if(date==selected) Modifier.border(1.dp,Color.White) else Modifier)
                                    .clickable(enabled=valid){selected=date})
                            }
                        }
                    }
                }
            }
            Text("${selected.format(shortDate)} • ${s.daily[selected] ?: 0} reproduções",color=tone)
        }
    }
}

fun genreSeries(s:Stats,labels:Map<String,String>,zone:ZoneId):Map<String,Map<String,Int>>{
    val series=sortedMapOf<String,MutableMap<String,Int>>()
    for(p in s.rows){
        val genre=labels[p.artist]?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: continue
        val dt=Instant.ofEpochSecond(p.time).atZone(zone)
        val label=when {
            s.span<=1 -> dt.toLocalDate().toString()+" %02dh".format(dt.hour)
            s.span<=31 -> dt.toLocalDate().toString()
            else -> YearMonth.from(dt).toString()
        }
        val bucket=series.getOrPut(label){mutableMapOf()}
        bucket[genre]=(bucket[genre] ?: 0)+1
    }
    return series
}

@Composable fun GenreHistory(s:Stats,labels:Map<String,String>){
    val series by produceState<Map<String,Map<String,Int>>>(emptyMap(),s,labels){
        value=withContext(Dispatchers.Default){genreSeries(s,labels,ZoneId.systemDefault())}
    }
    if(series.isEmpty()) return
    val genres=remember(series){genreChart(s.rows,labels).take(10).map { it.key }}
    if(genres.isEmpty()) return
    var genre by remember(genres){mutableStateOf(genres.first())}
    Panel("Evolução por gênero"){
        Row(Modifier.horizontalScroll(rememberScrollState())){
            genres.forEach { g -> FilterChip(g==genre,{genre=g},{Text(g)}) }
        }
        Text("Participação nas escutas classificadas • mais recentes primeiro",style=MaterialTheme.typography.bodySmall)
        var offset by remember(series){mutableIntStateOf(0)}
        series.entries.toList().asReversed().drop(offset).take(6).forEach { (date,counts)->
            val n=counts[genre] ?: 0
            val fraction=n.toFloat()/counts.values.sum()
            Text("$date   ·   $n   ·   %.0f%%".format(fraction*100))
            LinearProgressIndicator(progress={fraction},modifier=Modifier.fillMaxWidth())
        }
        if(series.size>6) Row {
            TextButton({offset-=6},enabled=offset>0){Text("Mais recentes")}
            TextButton({offset+=6},enabled=offset+6<series.size){Text("Mais antigas")}
        }
    }
}
