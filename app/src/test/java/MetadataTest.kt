package io.github.fractalxg.music

import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.gson.JsonParser
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
class MetadataTest {
    private val id="11111111-2222-3333-4444-555555555555"
    private fun json(s:String)=JsonParser.parseString(s).asJsonObject

    @Test fun exactOnly(){
        val hit="""{"name":"Banda","id":"$id","score":100}"""
        assertEquals(id,matchArtist("Banda",json("""{"artists":[$hit]}""")))
        assertNull(matchArtist("Banda",json("""{"artists":[$hit,$hit]}""")))
        assertNull(matchArtist("Outra",json("""{"artists":[$hit]}""")))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun backgroundResume(){
        val ctx=RuntimeEnvironment.getApplication()
        val db=MusicDb.get(ctx)
        kotlinx.coroutines.runBlocking(Dispatchers.IO){db.clearAllTables()}
        val genres=ctx.getSharedPreferences("genres",0)
        val photos=ctx.getSharedPreferences("portraits",0)
        val calls=mutableListOf<String>()
        fun worker()=TestListenableWorkerBuilder<MetadataWorker>(ctx).setRunAttemptCount(0).build().apply {
            findArtist={ name -> calls.add(name); this@MetadataTest.id }
            getArtist={ json("""{"genres":[{"name":"Rock","count":1}],"relations":[{"type":"wikidata","url":{"resource":"https://www.wikidata.org/wiki/Q42"}}]}""") }
            getPhoto={ null }
        }
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            runBlocking(Dispatchers.IO){
                db.library().save(listOf(Play(1,"A","X","",artistId=id),Play(2,"B","Y","","player"),Play(3,"B","Z","","player")))
                genres.edit().putString("A","manual").commit()
                photos.edit().putString("B","private-123.img").commit()
                ctx.syncPrefs().edit().putBoolean("enabled",false).commit()
                worker().doWork()
                assertTrue(calls.isEmpty())
                ctx.syncPrefs().edit().putBoolean("enabled",true).commit()
                val offline=worker().apply { getArtist={throw Throttled()} }
                assertEquals(ListenableWorker.Result.retry(),offline.doWork())
                assertEquals(ListenableWorker.Result.success(),worker().doWork())
                assertEquals("manual",genres.getString("A",null))
                assertEquals("rock",genres.getString("B",null))
                assertEquals("private-123.img",photos.getString("B",null))
                val restart=worker().apply { getArtist={error("repeated lookup")} }
                assertEquals(ListenableWorker.Result.success(),restart.doWork())
                assertEquals(listOf("B"),calls)
            }
        } finally {Dispatchers.resetMain()}
    }
}
