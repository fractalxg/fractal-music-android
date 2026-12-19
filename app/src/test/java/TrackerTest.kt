package io.github.fractalxg.music

import org.junit.Assert.*
import org.junit.Test

class TrackerTest {
    private val t=Tracker()
    private val row=Play(1,"Artist","Track","","player")
    private fun tick(s:Int,playing:Boolean=true,pos:Long=s*1000L,duration:Long=40000)=
        t.sample(row.copy(time=s.toLong()),duration,playing,s*1000L,pos)

    @Test fun pauseAndSeek(){
        tick(0)
        tick(1,pos=25000)
        tick(2,false)
        tick(20,false)
        tick(21)
        tick(22)
        assertEquals(2000L,t.live!!.heard)
    }
    @Test fun waitsForDatabaseAndSavesOnce(){
        for(i in 0..19) assertNull(tick(i))
        val pending=requireNotNull(tick(20))
        assertEquals(Registration.WRITING,t.live!!.registration)
        assertNull(tick(21))
        t.finish(pending,1)
        assertEquals(Registration.SAVED,t.live!!.registration)
        assertNull(tick(22))
    }
    @Test fun repeatAndLateWrite(){
        for(i in 0..39) tick(i)
        val previous=t.live!!.play
        tick(40,pos=0)
        t.finish(previous,10)
        assertEquals(0L,t.live!!.heard)
        assertEquals(Registration.WAITING,t.live!!.registration)
    }
    @Test fun durationRules(){
        for(i in 0..30) assertNull(tick(i,duration=30000))
        t.reset()
        for(i in 0..239) assertNull(tick(i,duration=600000))
        assertNotNull(tick(240,duration=600000))
    }
    @Test fun failureAndDuplicate(){
        for((id,result) in listOf(null to Registration.ERROR,-1L to Registration.DUPLICATE)){
            t.reset()
            for(i in 0..19) tick(i)
            t.finish(requireNotNull(tick(20)),id)
            assertEquals(result,t.live!!.registration)
        }
    }
}
