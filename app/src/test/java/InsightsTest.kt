package io.github.fractalxg.music

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class InsightsTest {
    private val now=Instant.parse("2026-05-20T12:00:00Z")
    private val day=86400L
    private fun play(age:Long,name:String="A",song:String="Song")=
        Play(now.epochSecond-age,name,song,"")
    private fun report(rows:List<Play>,days:Int=1)=listeningReport(rows,
        statistics(rows,days,LocalDate.of(2026,5,20),ZoneOffset.UTC,now))

    @Test fun rollingComparisonIncludesDepartures(){
        val result=report(listOf(play(0),play(day-1),play(day,"B"),play(day*2,"C"),play(-1,"D")))
        val artists=result.movements.filter { it.ref.kind==Kind.ARTIST }
        assertEquals(mapOf("A" to 2,"B" to -1),artists.associate { it.ref.name to it.delta })
        assertEquals(0,result.diversity)
        assertTrue(result.summary.contains("100% a mais"))
    }
    @Test fun discoveriesAndReturnsUseFullHistory(){
        val result=report(listOf(play(0),play(30*day),play(2,"B"),play(2+30*day-1,"B"),play(1,"C")))
        assertEquals(listOf("A"),result.returns.map { it.first.artist })
        assertEquals(30L,result.returns.single().second)
        assertEquals(listOf("C","C"),result.discoveries.map { it.ref.artist })
        assertEquals(100,result.diversity)
        assertTrue(result.movements.isEmpty())
    }
    @Test fun calendarAndDiversity(){
        val result=report(listOf(play(0),play(day),play(day*6,"B"),play(day*7),play(day*14)),7)
        assertEquals(67,result.diversity)
        assertEquals(1,result.movements.first { it.ref.artist=="A" }.delta)
        assertEquals(2,result.discoveries.size)
    }
    @Test fun allTimeAndSparseHistory(){
        val result=report(listOf(play(0),play(40*day),play(100*day)),0)
        assertEquals(60L,result.returns.single().second)
        assertTrue(result.discoveries.isEmpty())
        assertTrue(result.movements.isEmpty())
        assertNull(report(listOf(play(0))).diversity)
        assertNull(report(emptyList()).diversity)
    }
}
