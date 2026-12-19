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
                db.openHelper.readableDatabase.query("SELECT count(*) FROM Play").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(expected,it.getInt(0))
                }
            }
        } finally { db.close() }
    }
}
