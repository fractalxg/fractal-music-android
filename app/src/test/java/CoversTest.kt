package io.github.fractalxg.music

import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.gson.JsonParser
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
class CoversTest {
    private val single="03345972-d2f8-36bb-b49a-03a9ceccb7a7"
    private val album="1b022e01-4da6-387b-8658-8678046e4cef"
    private val song=Play(10,"Band","Example","","player")
    private val disc=Play(11,"Band","Other","Album")
    private val item="""{"id":"$single","primary-type":"Single","title":"Example","artist-credit":[{"name":"Band","artist":{"id":"abc"}}]}"""

    @Test fun onlyExactSingles(){
        fun result(value:String)=JsonParser.parseString("""{"release-groups":[$value]}""").asJsonObject
        val ref=song.coverRef()
        assertEquals(single,releaseId(ref,result(item),"abc"))
        assertNull(releaseId(ref,result(item),"other"))
        assertNull(releaseId(ref,result("$item,$item"),null))
        assertNull(releaseId(ref,result(item.replace("Single","Album")),null))
        assertNull(releaseId(ref,result(item.replace("Example","Example (live)")),null))
        assertNull(releaseId(ref,result(item.replace("Band","Else")),null))
    }

    @Test fun artworkNotOverwritten(){
        val url="https://lastfm-img.freetls.fastly.net/i/u/300x300/"+"a".repeat(32)+".jpg"
        val original=song.copy(cover=url)
        val catalog=Catalog(listOf(original),mapOf(song.coverRef().coverKey() to single))
        assertEquals(url,catalog.cover(song))
        assertTrue(missingCovers(listOf(original,song),catalog,emptySet()).isEmpty())
    }

    @Test fun backgroundLookupAndRetry(){
        val ctx=RuntimeEnvironment.getApplication()
        val db=androidx.room.Room.inMemoryDatabaseBuilder(ctx,MusicDb::class.java).build()
        val rows=listOf(song,song.copy(time=12),disc)
        val calls=mutableListOf<Ref>()
        fun worker()=TestListenableWorkerBuilder<CoverWorker>(ctx).setRunAttemptCount(0).build().apply {
            snapshot={db.library().snapshot()}
            search={refs,_ -> assertEquals(2,refs.size); refs.associateWith { ref -> calls.add(ref); if(ref.kind==Kind.ALBUM) album else single }}
            download={true}
        }
        runBlocking(Dispatchers.IO){
            db.library().save(rows)
            val opts=ctx.getSharedPreferences("options",0)
            opts.edit().putBoolean("art",false).commit()
            worker().doWork()
            assertTrue(calls.isEmpty())
            opts.edit().putBoolean("art",true).commit()
            val busy=worker().apply { search={_,_->throw Throttled()} }
            assertEquals(ListenableWorker.Result.retry(),busy.doWork())
            assertEquals(ListenableWorker.Result.success(),worker().doWork())
            worker().doWork()
            assertEquals(listOf(song.coverRef(),disc.coverRef()),calls)
            val catalog=Catalog(rows,ctx.getSharedPreferences("coverIds",0).all)
            assertEquals(archiveCover(single),catalog.cover(song))
            assertEquals(archiveCover(album),catalog.cover(disc))
            assertEquals(listOf(2,1),mosaic(rows,catalog).map { it.plays })
            assertEquals(rows.toSet(),db.library().snapshot().toSet())
            db.close()
        }
    }

    @Test fun partialDownloadKeepsSuccessfulImageAndRetriesWithoutNewSearch(){
        val ctx=RuntimeEnvironment.getApplication()
        val rows=listOf(song,disc)
        fun worker()=TestListenableWorkerBuilder<CoverWorker>(ctx).setRunAttemptCount(0).build().apply {
            snapshot={rows}
            enqueueNext={assertEquals(0L,it)}
            search={_,_->mapOf(song.coverRef() to single,disc.coverRef() to album)}
            download={url->if(url==archiveCover(single)) throw java.io.IOException() else true}
        }
        runBlocking(Dispatchers.IO){
            worker().doWork()
            val cache=ctx.getSharedPreferences("coverIds",0)
            assertEquals(album,cache.getString(disc.coverRef().coverKey(),null))
            assertFalse(cache.contains(song.coverRef().coverKey()))
            worker().apply {
                search={_,_->error("duplicate search")}
                download={true}
            }.doWork()
            assertEquals(single,cache.getString(song.coverRef().coverKey(),null))
        }
    }
}
