package io.github.fractalxg.music

import java.time.*
import org.junit.Test
import org.junit.Assert.*

class StressTest {
    @Test(timeout=90000) fun hundredThousand(){
        val now=Instant.parse("2026-01-01T12:00:00Z")
        val zone=ZoneOffset.UTC
        val today=now.atZone(zone).toLocalDate()
        val rows=List(100000){i->Play(now.epochSecond-i*180L,"A${i%500}","T${i%10000}","B${i%2000}")}
        val start=System.nanoTime()
        val catalog=Catalog(rows)
        assertEquals(12500,catalog.entries.size)
        val all=statistics(rows,0,today,zone,now)
        assertEquals(100000,all.daily.values.sum())
        assertEquals(100000,rank(rows,Kind.SONG).sumOf { it.count })
        val rolling=statistics(rows,1,today,zone,now)
        assertEquals(480,rolling.rows.size)
        assertEquals(480,rolling.previous)
        assertTrue(listeningReport(rows,rolling).discoveries.isEmpty())
        assertEquals(500,all.artists)
        println("stress_100k_ms="+(System.nanoTime()-start)/1000000)
    }
}
