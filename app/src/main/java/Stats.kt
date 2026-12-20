package io.github.fractalxg.music

import java.time.*

data class Stats(
    val rows:List<Play>,val daily:Map<LocalDate,Int>,val hours:List<List<Int>>,
    val artists:Int,val tracks:Int,val albums:Int,val streak:Int,val span:Long,
    val previous:Int?,val start:LocalDate,val end:LocalDate,
    val from:Long=Long.MIN_VALUE,val priorFrom:Long=Long.MIN_VALUE
)

const val LAST_24_HOURS=1
fun statistics(history:List<Play>,days:Int,today:LocalDate,zone:ZoneId,now:Instant=Instant.now(),calendar:Boolean=false):Stats {
    if(days==LAST_24_HOURS && !calendar){
        val cutoff=now.epochSecond-86400L
        val current=history.filter { it.time>cutoff && it.time<=now.epochSecond }
        val prior=history.count { it.time>cutoff-86400L && it.time<=cutoff }
        return statistics(current,0,now.atZone(zone).toLocalDate(),zone).copy(
            previous=prior,from=cutoff+1,priorFrom=cutoff-86400+1,span=1,start=Instant.ofEpochSecond(cutoff+1).atZone(zone).toLocalDate())
    }
    val start=if(days>0) today.minusDays(days-1L) else history.minOfOrNull { it.time }
        ?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() } ?: today
    val before=start.minusDays(days.toLong())
    val rows=mutableListOf<Play>()
    val daily=sortedMapOf<LocalDate,Int>()
    val hours=List(7){MutableList(24){0}}
    var previous=0
    for(p in history){
        val date=Instant.ofEpochSecond(p.time).atZone(zone)
        val day=date.toLocalDate()
        if(day<start){
            if(day>=before) previous++
            continue
        }
        if(days>0 && day>today) continue
        rows.add(p)
        daily[day]=(daily[day] ?: 0)+1
        hours[date.dayOfWeek.value-1][date.hour]++
    }
    var cursor=if(today in daily) today else today.minusDays(1)
    var streak=0
    while(cursor in daily){ streak++;cursor=cursor.minusDays(1) }
    val end=if(days==0 && daily.isNotEmpty()) maxOf(daily.lastKey(),today) else today
    return Stats(rows,daily,hours,rows.map { it.artist }.toSet().size,
        rows.map { it.artist to it.title }.toSet().size,
        rows.filter { it.album.isNotBlank() }.map { it.artist to it.album }.toSet().size,
        streak,end.toEpochDay()-start.toEpochDay()+1,previous.takeIf { days>0 },start,end,
        if(days>0) start.atStartOfDay(zone).toEpochSecond() else Long.MIN_VALUE,
        if(days>0) before.atStartOfDay(zone).toEpochSecond() else Long.MIN_VALUE)
}
