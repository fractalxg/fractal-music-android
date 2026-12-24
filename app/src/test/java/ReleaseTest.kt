package io.github.fractalxg.music

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ReleaseTest {
    @Test fun separatePreferencesForStoryAndHome(){
        val flags=mapOf("wallRows" to 4,"wallColumns" to 3,"storyRows" to 2,"storyColumns" to 5,"storyLimit" to 10)
        assertEquals(WallSettings(2,5,10),recapSettings(flags))
        assertEquals(WallSettings(4,3,0),wallSettings(flags))
        val data=List(14){entry(date,"Artist $it").copy(cover="https://lastfm-img.freetls.fastly.net/i/u/300x300/"+it.toString(16).repeat(32)+".jpg")}
        val slide=recap(data,emptyMap(),date,1,0,zone).slides.first()
        assertEquals(10,storyImages(slide,Catalog(data),emptyMap(),true,java.io.File("."),10).size)
    }
    @Test fun periodGenreSelectsStoryDesign(){
        val songs=listOf(entry(date),entry(date.minusDays(1)),entry(date.minusDays(5),"B"))
        val story=recap(songs,mapOf("A" to "Trap","B" to "Rock"),date,1,0,zone)
        assertEquals("trap",story.genre)
        assertEquals(StoryPalette.BASS,palette(story.genre))
        assertNotEquals(palette("rock"),palette("pop"))
        assertEquals(StoryPalette.NIGHT,palette(""))
    }
    @Test fun selectsArtForEachStoryAndPeriod(){
        fun play(a:String,d:Long,digit:String)=entry(date.minusDays(d),a).copy(
            cover="https://lastfm-img.freetls.fastly.net/i/u/300x300/"+digit.repeat(32)+".jpg")
        val a=play("A",0,"a")
        val b=play("B",1,"b")
        val old=play("C",365,"c")
        val rows=listOf(a,b,b.copy(time=b.time+1),old)
        val report=recap(rows,mapOf("B" to "Rock"),date,1,0,zone)
        val catalog=Catalog(rows)
        fun images(index:Int)=storyImages(report.slides[index],catalog,emptyMap(),true,java.io.File(".")).map { it.model }
        assertEquals(listOf(b.cover,a.cover),images(0))
        for(i in 1..4) assertEquals(listOf(b.cover),images(i))
        assertEquals(listOf(old.cover),images(report.slides.lastIndex))
        assertTrue(storyImages(report.slides[0],catalog,emptyMap(),false,java.io.File(".")).isEmpty())
        val privatePhoto=storyImages(report.slides[1],catalog,mapOf("B" to "private-1.img"),false,java.io.File("."))
        assertEquals("private-1.img",(privatePhoto.single().model as java.io.File).name)
    }
    val date=LocalDate.of(2026,3,8)
    val zone=ZoneId.of("America/New_York")
    fun entry(day:LocalDate,artist:String="A")=Play(day.atStartOfDay(zone).toEpochSecond(),artist,"Song","Album")
    @Test fun separateAlbumAndSingleWalls(){
        val album=entry(date)
        val single=album.copy(album="",title="Another")
        val slides=recap(listOf(album,single),emptyMap(),date,1,0,zone).slides
        assertEquals(listOf(album.coverRef()),slides.single {it.heading=="Mural de álbuns"}.art)
        assertEquals(listOf(single.coverRef()),slides.single {it.heading.startsWith("Singles")}.art)
    }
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
