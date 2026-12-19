package io.github.fractalxg.music

import androidx.room.*
import android.content.Context
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import java.io.Reader
import kotlinx.coroutines.flow.Flow

@Entity(primaryKeys=["time","artist","title","album"])
data class Play(val time:Long, val artist:String, val title:String, val album:String,
                val source:String="Last.fm", val artistId:String="", val cover:String="")

fun parseHistory(input:Reader, add:(Play)->Unit) {
    JsonReader(input).use { r ->
        r.beginArray()
        while(r.hasNext()) {
            r.beginObject()
            while(r.hasNext()) {
                if(r.nextName()!="track") { r.skipValue(); continue }
                r.beginArray()
                while(r.hasNext()) {
                    val t=JsonParser.parseReader(r).asJsonObject
                    if(t.getAsJsonObject("@attr")?.get("nowplaying")?.asBoolean==true) continue
                    val artist=t.getAsJsonObject("artist")
                    val time=t["date"].asJsonObject["uts"].asLong
                    val cover=t.getAsJsonArray("image")?.lastOrNull()?.asJsonObject?.get("#text")?.asString.orEmpty()
                    add(Play(time,artist["#text"].asString,t["name"].asString,
                        t.getAsJsonObject("album")?.get("#text")?.asString.orEmpty(),
                        artistId=artist["mbid"]?.asString.orEmpty(),cover=cover))
                }
                r.endArray()
            }
            r.endObject()
        }
        r.endArray()
        require(r.peek()==com.google.gson.stream.JsonToken.END_DOCUMENT)
    }
}

@Dao interface Library {
    @Insert(onConflict=OnConflictStrategy.IGNORE)
    fun save(rows:List<Play>):List<Long>
    @Query("SELECT * FROM Play ORDER BY time DESC")
    fun history(): Flow<List<Play>>
}

@Database(entities=[Play::class],version=1,exportSchema=false)
abstract class MusicDb:RoomDatabase(){
    abstract fun library():Library
    companion object {
        private var instance:MusicDb?=null
        @Synchronized fun get(c:Context)=instance ?: Room.databaseBuilder(
            c.applicationContext,MusicDb::class.java,"music.db").build().also { instance=it }
    }
    fun load(reader:Reader):Int {
        var count=0
        runInTransaction {
            val batch=ArrayList<Play>()
            fun flush(){
                count+=library().save(batch).count { it!=-1L }
                batch.clear()
            }
            parseHistory(reader){ batch.add(it); if(batch.size==400) flush() }
            flush()
        }
        return count
    }
}
