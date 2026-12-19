package io.github.fractalxg.music

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class Movement(val ref:Ref,val before:Int,val current:Int){
    val delta get()=current-before
}

data class ListeningReport(
    val summary:String,val diversity:Int?,val movements:List<Movement>,
    val discoveries:List<Entry>,val returns:List<Pair<Ref,Long>>
)

fun listeningReport(history:List<Play>,s:Stats):ListeningReport {
    val old=history.filter { it.time<s.from }
    val prior=old.filter { it.time>=s.priorFrom }
    val changes=mutableListOf<Movement>()
    val discoveries=mutableListOf<Entry>()
    var diversity:Int?=null
    for(kind in listOf(Kind.ARTIST,Kind.SONG)){
        val current=s.rows.groupingBy { it.ref(kind) }.eachCount()
        if(kind==Kind.ARTIST && s.rows.size>1){
            val n=s.rows.size.toDouble()
            val same=current.values.sumOf { it.toDouble()*(it-1) }
            diversity=(100*(1-same/(n*(n-1)))).roundToInt()
        }
        if(s.previous==null) continue
        val known=old.mapTo(hashSetOf()){it.ref(kind)}
        discoveries+=current.filterKeys { it !in known }.map { Entry(it.key,it.value) }
        if(prior.isEmpty()) continue
        val before=prior.groupingBy { it.ref(kind) }.eachCount()
        for(ref in current.keys+before.keys){
            val change=Movement(ref,before[ref] ?: 0,current[ref] ?: 0)
            if(change.delta!=0) changes+=change
        }
    }
    val last=mutableMapOf<Ref,Long>()
    val gaps=mutableMapOf<Ref,Long>()
    for(p in old){
        val ref=p.ref(Kind.SONG)
        last[ref]=maxOf(last[ref] ?: p.time,p.time)
    }
    for(p in s.rows.sortedBy { it.time }){
        val ref=p.ref(Kind.SONG)
        val previous=last.put(ref,p.time) ?: continue
        val gap=(p.time-previous)/86400
        if(gap>=30) gaps[ref]=maxOf(gap,gaps[ref] ?: 0)
    }
    val total=s.rows.size
    val comparison=when {
        s.previous==null -> "Selecione um intervalo para comparar e ver descobertas."
        prior.isEmpty() -> "Não há registros no período anterior para comparar."
        else -> {
            val delta=total-prior.size
            val percent=kotlin.math.abs(delta*100.0/prior.size)
            val amount=if(percent<1) "menos de 1%" else "${percent.roundToInt()}%"
            val trend=when {
                delta>0 -> "$amount a mais"
                delta<0 -> "$amount a menos"
                else -> "o mesmo total"
            }
            "Você ouviu $trend que no período anterior (${prior.size} → $total)."
        }
    }
    val peak=(0..23).maxByOrNull { hour -> s.hours.sumOf { it[hour] } }
    val summary=if(total==0) comparison else "$comparison Seu horário de pico foi às ${peak}h."
    return ListeningReport(summary,diversity,
        changes.sortedWith(compareByDescending<Movement>{kotlin.math.abs(it.delta)}.thenBy { it.ref.name }),
        discoveries.sortedByDescending { it.count },gaps.toList().sortedByDescending { it.second })
}

@Composable fun Insights(history:List<Play>,stats:Stats,catalog:Catalog,open:(Ref)->Unit){
    val report by produceState<ListeningReport?>(null,history,stats){
        value=withContext(Dispatchers.Default){listeningReport(history,stats)}
    }
    val data=report ?: run { LinearProgressIndicator(Modifier.fillMaxWidth());return }
    var songs by remember { mutableStateOf(false) }
    val kind=if(songs) Kind.SONG else Kind.ARTIST
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Panel("Seu período em resumo"){
            Text(data.summary)
            data.diversity?.let {
                Text("Diversidade de artistas · $it%",color=MaterialTheme.colorScheme.primary)
                LinearProgressIndicator(progress={it/100f},modifier=Modifier.fillMaxWidth())
                Text("Chance de duas reproduções sorteadas serem de artistas diferentes.",style=MaterialTheme.typography.bodySmall)
            } ?: Text("A diversidade aparece a partir de duas reproduções.")
        }
        if(stats.previous!=null) Panel("O que mudou"){
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                FilterChip(!songs,{songs=false},{Text("Artistas")})
                FilterChip(songs,{songs=true},{Text("Músicas")})
            }
            if(stats.previous>0){
                for(up in listOf(true,false)){
                    val group=data.movements.filter { it.ref.kind==kind && (it.delta>0)==up }
                    Text(if(up) "Em alta" else "Em queda",color=MaterialTheme.colorScheme.primary)
                    if(group.isEmpty()) Text("Nenhuma mudança nessa direção.")
                    for(m in group.take(3)){
                        val diff=if(up) "+${m.delta}" else m.delta.toString()
                        val credit=if(songs) " · ${m.ref.artist}" else ""
                        EntryRow(Entry(m.ref,0),catalog,open,subtitle="${m.before} → ${m.current} ($diff)$credit")
                    }
                }
            }
            val fresh=data.discoveries.filter { it.ref.kind==kind }
            Text("Descobertas · ${fresh.size}",color=MaterialTheme.colorScheme.primary)
            Text("Primeira escuta no histórico salvo, em ordem de reproduções.",style=MaterialTheme.typography.bodySmall)
            for(entry in fresh.take(3)) EntryRow(entry,catalog,open)
        }
        Panel("Voltou a ouvir"){
            Text("Músicas que você voltou a ouvir depois de 30 dias ou mais.",style=MaterialTheme.typography.bodySmall)
            if(data.returns.isEmpty()) Text("Nenhum retorno neste período.")
            for((ref,gap) in data.returns.take(3))
                EntryRow(Entry(ref,0),catalog,open,subtitle="Após $gap dias · ${ref.artist}")
        }
    }
}
