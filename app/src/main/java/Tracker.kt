package io.github.fractalxg.music

import kotlinx.coroutines.flow.MutableStateFlow

enum class Registration { WAITING, WRITING, SAVED, DUPLICATE, ERROR }

data class LiveTrack(
    val play:Play, val duration:Long, val heard:Long=0,
    val playing:Boolean=true, val registration:Registration=Registration.WAITING
) {
    val goal get()=minOf(240000L,(duration+1)/2)
    val eligible get()=duration>30000 && play.artist.isNotBlank() && play.title.isNotBlank()
}

data class Monitor(val track:LiveTrack?=null,val notice:String="Scrobbler desconectado")
val monitor=MutableStateFlow(Monitor())

class Tracker {
    var live:LiveTrack?=null
        private set
    private var last=0L
    private var position=-1L

    fun reset(){
        live=null
        position=-1
    }

    // Only elapsed time between consecutive playing samples counts, never seek distance.
    fun sample(row:Play,duration:Long,playing:Boolean,now:Long,pos:Long):Play? {
        val old=live
        val repeated=playing && duration>30000 && position>=duration-5000 && pos in 0L..4000L
        val next=if(old==null || old.play.copy(time=row.time)!=row || repeated) {
            LiveTrack(row,duration,playing=playing)
        } else {
            val delta=if(playing && old.playing) (now-last).coerceIn(0L,3000L) else 0L
            old.copy(duration=duration,heard=old.heard+delta,playing=playing)
        }
        last=now
        position=pos
        if(playing && next.eligible && next.heard>=next.goal && next.registration==Registration.WAITING){
            live=next.copy(registration=Registration.WRITING)
            return next.play
        }
        live=next
        return null
    }

    fun finish(play:Play,id:Long?){
        val active=live ?: return
        if(active.play!==play || active.registration!=Registration.WRITING) return
        live=active.copy(registration=when(id){
            null -> Registration.ERROR
            -1L -> Registration.DUPLICATE
            else -> Registration.SAVED
        })
    }
}
