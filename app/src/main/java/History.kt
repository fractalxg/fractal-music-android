package io.github.fractalxg.music

import androidx.room.*
import android.content.Context
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonReader
import java.io.Reader
import kotlinx.coroutines.flow.Flow

@Entity(primaryKeys=["time","artist","title","album"])
data class Play(val time:Long, val artist:String, val title:String, val album:String,
                val source:String="Last.fm", val artistId:String="", val cover:String="", @ColumnInfo(defaultValue="0") val durationMs:Long=0)

private fun JsonReader.text():String = when(peek()){
    JsonToken.STRING, JsonToken.NUMBER, JsonToken.BOOLEAN -> if(peek()==JsonToken.BOOLEAN) nextBoolean().toString() else nextString()
    else -> { skipValue(); "" }
}

private inline fun JsonReader.fields(read:(String)->Unit) {
    beginObject()
    while(hasNext()) read(nextName())
    endObject()
}

private fun JsonReader.readPlay():Play? {
    var artist=""
    var title=""
    var album=""
    var id=""
    var cover=""
    var time:Long?=null
    var live=false
    fields { key ->
        when(key){
            "name" -> title=text()
            "artist" -> if(peek()!=JsonToken.BEGIN_OBJECT) artist=text() else fields {
                when(it){
                    "#text","name" -> artist=text()
                    "mbid" -> id=text()
                    else -> skipValue()
                }
            }
            "album" -> if(peek()!=JsonToken.BEGIN_OBJECT) album=text() else fields {
                if(it=="#text" || it=="name") album=text() else skipValue()
            }
            "image" -> if(peek()!=JsonToken.BEGIN_ARRAY) skipValue() else {
                beginArray()
                while(hasNext()) {
                    if(peek()!=JsonToken.BEGIN_OBJECT) skipValue() else fields {
                        if(it=="#text") cover=text().ifBlank { cover } else skipValue()
                    }
                }
                endArray()
            }
            "date" -> if(peek()!=JsonToken.BEGIN_OBJECT) skipValue() else fields {
                if(it=="uts") time=text().toLongOrNull() else skipValue()
            }
            "@attr" -> if(peek()!=JsonToken.BEGIN_OBJECT) skipValue() else fields {
                if(it=="nowplaying") live=text().equals("true",true) else skipValue()
            }
            else -> skipValue()
        }
    }
    if(live) return null
    if(time==null || artist.isBlank() || title.isBlank())
        throw InvalidHistory("Registro incompleto em $path. Confira a exportação do Last.fm.")
    return Play(requireNotNull(time),artist,title,album,artistId=id,cover=cover)
}

fun parseHistory(input:Reader, add:(Play)->Unit) {
    val r=JsonReader(input)
    var total=0
    fun page(){
        r.fields { key ->
            if(key!="track") r.skipValue() else {
                r.beginArray()
                while(r.hasNext()) r.readPlay()?.let { add(it); total++ }
                r.endArray()
            }
        }
    }
    try {
        when(r.peek()){
            JsonToken.BEGIN_ARRAY -> {
                r.beginArray()
                while(r.hasNext()) page()
                r.endArray()
            }
            JsonToken.BEGIN_OBJECT -> r.fields {
                if(it=="recenttracks") page() else r.skipValue()
            }
            else -> throw InvalidHistory("Formato inesperado. Escolha o JSON de reproduções recentes do Last.fm.")
        }
        if(r.peek()!=JsonToken.END_DOCUMENT || total==0)
            throw InvalidHistory("Não encontrei um histórico válido. Selecione o JSON de reproduções do Last.fm.")
    } catch(e:java.io.EOFException){
        throw InvalidHistory("O arquivo terminou após $total registros. Confira se o download está completo.")
    } catch(e:com.google.gson.stream.MalformedJsonException){
        throw InvalidHistory("JSON inválido após $total registros. Verifique se o arquivo está completo.")
    }
}

data class ArtistTask(val artist:String,val known:String,val variants:Int,val recent:Long,val plays:Int)

@Dao interface Library {
    @Query("""SELECT artist, MAX(artistId) AS known, COUNT(DISTINCT NULLIF(artistId,'')) AS variants,
        MAX(CASE WHEN source!='Last.fm' THEN time ELSE 0 END) AS recent, COUNT(*) AS plays
        FROM Play GROUP BY artist""")
    fun artists():List<ArtistTask>
    @Query("SELECT * FROM Play ORDER BY time DESC")
    fun snapshot():List<Play>
    @Query("SELECT * FROM Play ORDER BY time DESC LIMIT 1")
    fun latestPlay():Play?
    @Query("SELECT COUNT(*) FROM Play WHERE time>=:start AND time<=:end")
    fun countSince(start:Long,end:Long):Int
    @Insert(onConflict=OnConflictStrategy.IGNORE)
    fun save(rows:List<Play>):List<Long>
    @Query("SELECT * FROM Play ORDER BY time DESC")
    fun history(): Flow<List<Play>>
}

@Database(entities=[Play::class],version=2,exportSchema=false)
abstract class MusicDb:RoomDatabase(){
    abstract fun library():Library
    companion object {
        val migration=object:androidx.room.migration.Migration(1,2){
            override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase){
                db.execSQL("ALTER TABLE Play ADD COLUMN durationMs INTEGER NOT NULL DEFAULT 0")
            }
        }
        private var instance:MusicDb?=null
        @Synchronized fun get(c:Context)=instance ?: Room.databaseBuilder(
            c.applicationContext,MusicDb::class.java,"music.db").addMigrations(migration).build().also { instance=it }
    }
    fun load(reader:Reader, progress:(Int)->Unit={}):Int {
        var count=0
        var processed=0
        runInTransaction {
            val batch=ArrayList<Play>()
            fun flush(){
                if(batch.isEmpty()) return
                processed+=batch.size
                count+=library().save(batch).count { it!=-1L }
                batch.clear()
                progress(processed)
            }
            parseHistory(reader){ batch.add(it); if(batch.size==400) flush() }
            flush()
        }
        return count
    }
}
