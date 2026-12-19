package io.github.fractalxg.music
import org.junit.Test
import org.junit.Assert.*
import java.io.File

class HistoryTest {
    @Test fun versions(){
        assertTrue(newer("1.10.0","1.9.0"))
        assertFalse(newer("0.1.0","0.1.0"))
    }
    @Test fun replay(){
        val path=System.getenv("HISTORY_SAMPLE")
        val data="""[{"track":[{"@attr":{"nowplaying":"true"}},{"date":{"uts":"123"},"artist":{"#text":"A"},"name":"B"}]}]"""
        val rows=mutableSetOf<Play>()
        repeat(2){
            parseHistory(if(path==null) data.reader() else File(path).bufferedReader()){ rows.add(it) }
            assertEquals(System.getenv("EXPECTED_COUNT")?.toInt() ?: 1,rows.size)
        }
    }
}
