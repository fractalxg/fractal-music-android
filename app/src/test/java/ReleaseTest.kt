package io.github.fractalxg.music

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ReleaseTest {
    val date=LocalDate.of(2026,3,8)
    val zone=ZoneId.of("America/New_York")
    fun entry(day:LocalDate,artist:String="A")=Play(day.atStartOfDay(zone).toEpochSecond(),artist,"Song","Album")
    @Test fun calendarDayAndDuration(){
        val plays=listOf(entry(date).copy(durationMs=90000),entry(date).copy(time=entry(date).time+82799),
            entry(date.minusDays(1)),entry(date.plusDays(1)))
        val stats=statistics(plays,1,date,zone,calendar=true)
        assertEquals(2,stats.rows.size)
        assertEquals(1,stats.previous)
        assertEquals(5L,estimatedMinutes(stats.rows))
        assertEquals(2,genreSeries(stats,mapOf("A" to "Rock"),zone).size)
    }
    @Test fun recordsAndRecommendations(){
        assertTrue(offlinePicks("alternative rock",setOf("foals")).none {it.artist=="Foals"})
        assertTrue(offlinePicks("alternative rock",emptySet()).isNotEmpty())
        val history=listOf(entry(date),entry(date.minusDays(120),"B"),entry(date.minusDays(20),"C"))
        val rec=suggestions(history.take(1),history,mapOf("A" to "pop","B" to "pop"),history.first().time)
        assertEquals("B",rec.first().second.single().ref.artist)
        assertEquals("B",rec.last().second.single().ref.artist)
        assertEquals(3,longestRun(listOf(2L,0,1,1,4,5).map {date.minusDays(it)}))
    }
    @Test fun recapCoversCalendarAndComparesYears(){
        val history=listOf(entry(date),entry(date.minusYears(1)),entry(date.minusDays(7)))
        val week=recap(history,emptyMap(),date,0,0,zone)
        assertEquals("1 reprodução",week.slides.first().big)
        assertTrue(week.slides.last().caption.startsWith("1 nas"))
        assertEquals("2 reproduções",recap(history,emptyMap(),date,1,0,zone).slides.first().big)
        assertTrue(recap(history,emptyMap(),date,2,2,zone).slides.isEmpty())
        assertEquals(LocalDate.of(2025,1,1),recapStart(date,2,1))
    }
}
