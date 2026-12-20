package io.github.fractalxg.music

import com.google.gson.stream.*
import java.io.*

fun writeBackup(rows:List<Play>, genres:Map<String,String>, output:Writer) {
    JsonWriter(output).use { w ->
        w.beginObject().name("fractalMusic").value(1L).name("genres").beginObject()
        genres.forEach { (artist,label) -> w.name(artist).value(label) }
        w.endObject().name("plays").beginArray()
        rows.forEach { p ->
            w.beginArray().value(p.time).value(p.artist).value(p.title).value(p.album)
                .value(p.source).value(p.artistId).value(p.cover).value(p.durationMs).endArray()
        }
        w.endArray().name("count").value(rows.size.toLong()).endObject()
    }
}

data class Restored(val added:Int,val genres:Map<String,String>)

fun MusicDb.restoreBackup(input:Reader):Restored {
    var added=0
    var count=0
    val labels=mutableMapOf<String,String>()
    JsonReader(input).use { r ->
        runInTransaction {
            r.beginObject()
            require(r.nextName()=="fractalMusic" && r.nextInt()==1)
            require(r.nextName()=="genres")
            r.beginObject()
            while(r.hasNext()) labels[r.nextName()]=r.nextString()
            r.endObject()
            require(r.nextName()=="plays")
            r.beginArray()
            val batch=ArrayList<Play>()
            while(r.hasNext()){
                r.beginArray()
                val p=Play(r.nextLong(),r.nextString(),r.nextString(),r.nextString(),
                    r.nextString(),r.nextString(),r.nextString(),if(r.hasNext()) r.nextLong() else 0L)
                r.endArray()
                require(p.durationMs in 0..86400000L && p.time in 0..253402300799L && p.artist.isNotBlank() && p.title.isNotBlank())
                batch.add(p)
                count++
                if(batch.size==400 || !r.hasNext()){
                    added+=library().save(batch).count { it!=-1L }
                    batch.clear()
                }
            }
            r.endArray()
            require(r.nextName()=="count" && r.nextInt()==count)
            r.endObject()
            require(r.peek()==JsonToken.END_DOCUMENT)
        }
    }
    return Restored(added,labels)
}
