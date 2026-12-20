package io.github.fractalxg.music

import android.net.Uri
import kotlinx.coroutines.*
import androidx.room.Room
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],manifest=Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class DatabaseImportTest {
    @Test fun upgradeAndBackupCompatibility(){
        val context=RuntimeEnvironment.getApplication()
        val file=context.getDatabasePath("legacy.db")
        file.parentFile?.mkdirs()
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file,null).use {
            it.execSQL("CREATE TABLE Play (time INTEGER NOT NULL, artist TEXT NOT NULL, title TEXT NOT NULL, album TEXT NOT NULL, source TEXT NOT NULL, artistId TEXT NOT NULL, cover TEXT NOT NULL, PRIMARY KEY(time,artist,title,album))")
            it.execSQL("INSERT INTO Play VALUES (100,'A','B','C','Last.fm','','')")
            it.version=1
        }
        val db=Room.databaseBuilder(context,MusicDb::class.java,"legacy.db").addMigrations(MusicDb.migration).allowMainThreadQueries().build()
        try {
            assertEquals(Play(100,"A","B","C"),db.library().snapshot().single())
            val old="""{"fractalMusic":1,"genres":{},"plays":[[200,"D","E","","Last.fm","",""]],"count":1}"""
            assertEquals(1,db.restoreBackup(old.reader()).added)
            val p=Play(300,"F","G","",durationMs=124000)
            val out=java.io.StringWriter()
            writeBackup(listOf(p),emptyMap(),out)
            db.restoreBackup(out.toString().reader())
            assertEquals(p,db.library().latestPlay())
            assertEquals(3,db.library().countSince(100,300))
        } finally {db.close();context.deleteDatabase("legacy.db")}
    }
    @Test fun confirmAfterRoomInsert(){
        val db=Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(),MusicDb::class.java).build()
        try {
            runBlocking(Dispatchers.IO){
                val tracker=Tracker()
                val play=Play(123,"A","B","","player")
                for(i in 0..20) {
                    val pending=tracker.sample(play,40000,true,i*1000L,i*1000L) ?: continue
                    assertEquals(Registration.WRITING,tracker.live!!.registration)
                    tracker.finish(pending,db.library().save(listOf(pending)).single())
                }
                assertEquals(Registration.SAVED,tracker.live!!.registration)
                db.openHelper.readableDatabase.query("SELECT source FROM Play").use {
                    assertEquals(1,it.count)
                    assertTrue(it.moveToFirst())
                    assertEquals("player",it.getString(0))
                }
            }
        } finally { db.close() }
    }

    @Test fun importTwice() {
        val context=RuntimeEnvironment.getApplication()
        val path=System.getenv("HISTORY_SAMPLE")
        val expected=System.getenv("EXPECTED_COUNT")?.toInt() ?: 1000
        val track="""{"artist":{"#text":"Teste"},"name":"Canção","date":{"uts":"%d"}}"""
        val items=(1..1000).joinToString(","){track.format(it)}
        val file=File(context.cacheDir,"sample.json")
        if(path!=null) File(path).copyTo(file,true)
        else file.writeText("""[{"track":[{"@attr":{"nowplaying":"true"}},$items,${track.format(1)}]}]""")
        val db=Room.databaseBuilder(context,MusicDb::class.java,"test.db").build()
        try {
            runBlocking(Dispatchers.IO) {
                fun load()=context.importDocument(Uri.fromFile(file),db){}
                val original=file.readBytes()
                file.writeText("""[{"track":[$items,""")
                assertFalse(load().contains("novas reproduções"))
                db.openHelper.readableDatabase.query("SELECT count(*) FROM Play").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(0,it.getInt(0))
                }
                file.writeBytes(original)
                assertEquals("$expected novas reproduções",load())
                assertEquals("Este histórico já está na biblioteca.",load())
                val extra=Play(123,"Local","Faixa","Álbum","player","id","capa")
                val saved=db.library().snapshot()+extra
                val labels=mapOf("Local" to "pop", "Teste" to "rock")
                val copy=java.io.StringWriter()
                writeBackup(saved,labels,copy)
                val recovery=Room.inMemoryDatabaseBuilder(context,MusicDb::class.java).build()
                try {
                    recovery.library().save(listOf(extra))
                    val truncated=copy.toString().dropLast(8)
                    assertTrue(runCatching { recovery.restoreBackup(truncated.reader()) }.isFailure)
                    assertEquals(listOf(extra),recovery.library().snapshot())
                    val restored=recovery.restoreBackup(copy.toString().reader())
                    assertEquals(labels,restored.genres)
                    assertEquals(expected,restored.added)
                    assertEquals(0,recovery.restoreBackup(copy.toString().reader()).added)
                    assertEquals(saved.toSet(),recovery.library().snapshot().toSet())
                } finally { recovery.close() }
                db.openHelper.readableDatabase.query("SELECT count(*) FROM Play").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(expected,it.getInt(0))
                }
            }
        } finally { db.close() }
    }
}
