package io.github.fractalxg.music

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class StatsTest {
    private val zone=ZoneId.of("America/Sao_Paulo")
    private val today=LocalDate.of(2026,3,2)
    private fun play(offset:Long,hour:Int=23)=Play(
        today.minusDays(offset).atTime(hour,30).atZone(zone).toEpochSecond(),
        "A","M","")
    @Test fun rollingDayAcrossClockChange(){
        val now=Instant.parse("2026-03-08T16:00:00Z")
        val rows=listOf(-1L,0,86399,86400,86401,172799,172800).map { play(0).copy(time=now.epochSecond-it) }
        val ny=ZoneId.of("America/New_York")
        val s=statistics(rows,LAST_24_HOURS,now.atZone(ny).toLocalDate(),ny,now)
        assertEquals(rows.slice(1..2),s.rows)
        assertEquals(3,s.previous)
        assertEquals(1L,s.span)
        assertEquals(2,s.daily.size)
        assertEquals(2,s.hours.sumOf { it.sum() })
    }

    @Test fun calendarAndBoundaries(){
        val rows=listOf(play(0),play(1),play(1,0),play(2),play(6),play(7),play(13),play(14))
        val s=statistics(rows,7,today,zone)
        assertEquals(5,s.rows.size)
        assertEquals(2,s.previous)
        assertEquals(3,s.streak)
        assertEquals(1,s.tracks)
        assertEquals(0,s.albums)
        assertEquals(2,s.daily[today.minusDays(1)])
        assertEquals(1,s.hours[0][23])
        assertEquals(1,s.hours[6][0])
        assertEquals(7L,s.span)
        assertEquals(5,s.hours.sumOf { it.sum() })
    }
    @Test fun yesterdayStreakAndEmpty(){
        val s=statistics(listOf(play(1),play(2)),0,today,zone)
        assertEquals(2,s.streak)
        assertNull(s.previous)
        assertEquals(3L,s.span)
        assertEquals(0,statistics(emptyList(),30,today,zone).streak)
    }
}
