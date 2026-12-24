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
    @Test fun reusesOldIdsWithoutNetwork(){
        val ctx=RuntimeEnvironment.getApplication()
        val legacy=ctx.getSharedPreferences("coverResolved",0)
        val key=disc.coverRef().coverKey()
        legacy.edit().putString(key,album).commit()
        val worker=TestListenableWorkerBuilder<CoverWorker>(ctx).build().apply {
            snapshot={listOf(disc)}
            search={_,_->throw AssertionError("unexpected search")}
        }
        runBlocking(Dispatchers.IO){worker.doWork()}
        assertEquals(album,ctx.getSharedPreferences("coverIds",0).getString(key,null))
        assertTrue(legacy.all.isEmpty())
    }
    @Test fun deezerMatchesOnlyCorrectArtistAndTitle(){
        val url="https://cdn-images.dzcdn.net/images/cover/abc/250x250.jpg"
        val data=JsonParser.parseString("""{"data":[{"title":"Example","artist":{"name":"Band"},"album":{"cover_medium":"$url"}}]}""").asJsonObject
        assertEquals(url,matchArt(song.coverRef(),ArtSource.DEEZER,data))
        assertNull(matchArt(song.copy(artist="Other").coverRef(),ArtSource.DEEZER,data))
        assertNull(matchArt(song.copy(title="Example (live)").coverRef(),ArtSource.DEEZER,data))
        assertNull(artSource("http://cdn-images.dzcdn.net/images/cover/abc"))
        assertNotEquals(coverIdentity(url),coverIdentity(url.replace("abc","def")))
    }

    @Test fun gridAdaptsToAvailableArt(){
        val settings=WallSettings()
        for(n in 1..7) assertEquals(1,settings.rows(n))
        for(n in 8..11) assertEquals(2,settings.rows(n))
        for(n in 12..50) assertEquals(3,settings.rows(n))
        val custom=wallSettings(mapOf("wallColumns" to 3,"wallRows" to 4,"wallLimit" to 9))
        assertEquals(9,custom.shown(100))
        assertEquals(3,custom.rows(100))
        assertEquals(4,custom.copy(limit=0).rows(100))
    }

    @Test fun sourceMissFallsBackWithoutReplacingKnownAlbums(){
        val ctx=RuntimeEnvironment.getApplication()
        val url="https://is1-ssl.mzstatic.com/image/thumb/song/100x100bb.jpg"
        val calls=mutableListOf<Ref>()
        val worker=TestListenableWorkerBuilder<CoverWorker>(ctx).build().apply {
            snapshot={listOf(song,disc)}
            search={_,_->mapOf(disc.coverRef() to album)}
            alternate={calls.add(it);url}
        }
        runBlocking(Dispatchers.IO){
            worker.doWork()
            worker.doWork()
            assertEquals(listOf(song.coverRef()),calls)
            val catalog=Catalog(listOf(song,disc),ctx.getSharedPreferences("coverIds",0).all)
            assertEquals(url,catalog.cover(song))
            assertEquals(archiveCover(album),catalog.cover(disc))
        }
    }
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
            alternate={null}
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

    @Test fun fallbackStoresOnlyMatchedLinks(){
        val ctx=RuntimeEnvironment.getApplication()
        val url="https://is1-ssl.mzstatic.com/image/thumb/album/100x100bb.jpg"
        val data=JsonParser.parseString("""{"results":[{"artistName":"Band","trackName":"Example","artworkUrl100":"$url"}]}""").asJsonObject
        assertEquals(url,matchArt(song.coverRef(),ArtSource.APPLE,data))
        assertNull(matchArt(disc.coverRef(),ArtSource.APPLE,data))
        assertNull(artSource("https://is1.mzstatic.com.example.org/file"))
        val worker=TestListenableWorkerBuilder<CoverWorker>(ctx).build().apply {
            snapshot={listOf(song)}
            search={_,_->throw Throttled()}
            alternate={url}
        }
        runBlocking(Dispatchers.IO){
            worker.doWork()
            val catalog=Catalog(listOf(song),ctx.getSharedPreferences("coverIds",0).all)
            assertEquals(url,catalog.cover(song))
        }
    }
}
