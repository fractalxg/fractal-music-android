package io.github.fractalxg.music

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.time.*

data class Slide(val heading:String,val big:String,val caption:String,val focus:Ref?=null,val art:List<Ref> = emptyList())
data class Recap(val dates:String,val slides:List<Slide>,val genre:String="")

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
    val dominant=genreChart(rows,labels).firstOrNull()
    dominant?.let {slides+=Slide("Gênero em destaque",it.key,"${it.value} reproduções classificadas nesse gênero",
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
    return Recap(dates,slides,dominant?.key.orEmpty())
}

@Composable fun Story(history:List<Play>,labels:Map<String,String>,today:LocalDate,catalog:Catalog){
    var mode by remember {mutableIntStateOf(1)}
    var offset by remember {mutableLongStateOf(0L)}
    val ctx=LocalContext.current
    val prefs=remember {ctx.getSharedPreferences("options",0)}
    val flags=observePrefs(prefs)
    val settings=recapSettings(flags)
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
                var share by remember { mutableStateOf<ShareCard?>(null) }
                val slide=report.slides[index]
                val portraits=Portraits.current
                val online=LoadImages.current
                val single=slide.focus!=null
                val wall=if(!single) settings else null
                val all=remember(slide,catalog,portraits,online,settings){
                    storyImages(slide,catalog,portraits,online,ctx.filesDir,
                        if(single) 8 else if(settings.limit==0) Int.MAX_VALUE else settings.limit)
                }
                val capacity=if(single)8 else settings.columns*settings.rows(all.size)
                val pages=((all.size+capacity-1)/capacity).coerceAtLeast(1)
                var page by remember(index,settings,pages){mutableIntStateOf(0)}
                val sources=remember(all,capacity,page){all.drop(page*capacity).take(capacity)}
                var art by remember(index,sources){mutableStateOf<List<Bitmap>>(emptyList())}
                var loading by remember(index,sources){mutableStateOf(sources.isNotEmpty())}
                LaunchedEffect(index,sources){
                    ctx.loadStoryArt(sources,slide.focus!=null){art=it}
                    loading=false
                }
                LaunchedEffect(index,auto,loading){
                    if(auto){
                        delay(if(loading)8500 else 5500)
                        if(index<report.slides.lastIndex) index++ else auto=false
                    }
                }
                LinearProgressIndicator(progress={(index+1f)/report.slides.size},modifier=Modifier.fillMaxWidth())
                StoryPoster(report,index,art,loading,wall)
                if(pages>1) Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween,androidx.compose.ui.Alignment.CenterVertically){
                    TextButton({auto=false;page--},enabled=page>0){Text("‹ Capas")}
                    Text("${page+1} / $pages")
                    TextButton({auto=false;page++},enabled=page<pages-1){Text("Capas ›")}
                }
                Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween){
                    TextButton({auto=false;index--},enabled=index>0){Text("Voltar")}
                    Button({if(!auto && index==report.slides.lastIndex)index=0;auto=!auto}){Text(if(auto)"Pausar" else "Reproduzir")}
                    TextButton({auto=false;index++},enabled=index<report.slides.lastIndex){Text("Avançar")}
                }
                OutlinedButton({
                    auto=false
                    share=ShareCard(report.dates,slide,art,report.genre,wall)
                },enabled=!loading || art.isNotEmpty()){Text("Compartilhar card")}
                WallOptions(prefs,settings,true){auto=false}
                share?.let { request->ShareDialog(request,prefs){share=null} }
            }
        }
    }
}
