package io.github.fractalxg.music

import org.junit.Test
import org.junit.Assert.*

class GenreTest {
    @Test fun highestPositiveVote(){
        assertEquals("pop", primaryGenre("""{"genres":[{"name":"Rock","count":2},{"name":"Pop","count":4}]}"""))
        assertEquals("",primaryGenre("""{"genres":[{"name":"Pop","count":0}]}"""))
    }

    @Test fun unknownArtistsStayOutsidePercentages(){
        val rows=listOf("A","B","C","D","A").mapIndexed { i,a -> Play(i.toLong(),a,"Track","") }
        val result=genreChart(rows,mapOf("A" to " Pop ","B" to "pop","C" to ""))
        assertEquals(mapOf("pop" to 3),result.associate { it.toPair() })
    }
}
