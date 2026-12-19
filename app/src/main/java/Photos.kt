package io.github.fractalxg.music

import android.net.Uri
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URL
import java.io.IOException
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.os.SystemClock

val mbid=Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")
private val lock=Mutex()
private var lastRequest=0L
private var resumeAt=0L

internal fun fetchJson(url:String):JsonObject? {
    val connection=URL(url).openConnection() as HttpsURLConnection
    try {
        connection.setRequestProperty("User-Agent","FractalMusic/${BuildConfig.VERSION_NAME} (https://github.com/fractalxg/fractal-music-android)")
        connection.connectTimeout=10000
        connection.readTimeout=12000
        when(connection.responseCode){
            404,400 -> return null
            429,503 -> throw Throttled(connection.getHeaderField("Retry-After")?.toLongOrNull() ?: 30)
        }
        return connection.inputStream.bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
    } finally { connection.disconnect() }
}
class Throttled(val seconds:Long=30):IOException()

internal suspend fun musicBrainz(path:String,entity:String="artist")=lock.withLock {
    val remaining=resumeAt-SystemClock.elapsedRealtime()
    if(remaining>0) throw Throttled((remaining+999)/1000)
    delay((lastRequest+1150-SystemClock.elapsedRealtime()).coerceAtLeast(0))
    lastRequest=SystemClock.elapsedRealtime()
    try {
        fetchJson("https://musicbrainz.org/ws/2/$entity/$path")
    } catch(e:Throttled){
        resumeAt=SystemClock.elapsedRealtime()+e.seconds*1000
        throw e
    }
}

fun matchArtist(name:String,data:JsonObject):String? {
    val hits=data.getAsJsonArray("artists") ?: return null
    val exact=hits.map { it.asJsonObject }.filter { it["name"].asString.equals(name.trim(),true) }
    val hit=exact.singleOrNull() ?: return null
    return hit["id"].asString.takeIf { it.matches(mbid) && hit["score"].asInt>=95 }
}

suspend fun resolveArtist(name:String):String? {
    if(name.length>200 || name.any { it.isISOControl() }) return null
    val escaped=name.trim().replace("\\","\\\\").replace("\"","\\\"")
    val query=Uri.encode("artist:\"$escaped\"")
    val data=musicBrainz("?query=$query&limit=25&fmt=json") ?: return null
    return matchArtist(name,data)
}

suspend fun artistInfo(id:String):JsonObject? {
    require(id.matches(mbid))
    return musicBrainz("$id?inc=genres+url-rels&fmt=json")
}

fun wikiEntity(artist:JsonObject):String? {
    val entity=artist.getAsJsonArray("relations")?.firstOrNull { it.asJsonObject["type"].asString=="wikidata" }
        ?.asJsonObject?.get("url")?.asJsonObject?.get("resource")?.asString?.substringAfterLast('/') ?: return null
    return entity.takeIf { it.matches(Regex("Q[0-9]+")) }
}

fun wikiPhoto(entity:String):String? {
    require(entity.matches(Regex("Q[0-9]+")))
    val data=fetchJson("https://www.wikidata.org/wiki/Special:EntityData/$entity.json") ?: return null
    val images=data["entities"].asJsonObject[entity].asJsonObject["claims"].asJsonObject["P18"] ?: return null
    return images.asJsonArray.firstNotNullOfOrNull {
        it.asJsonObject["mainsnak"].asJsonObject["datavalue"]?.asJsonObject?.get("value")?.asString
    }
}
suspend fun photoFile(id:String):String? = artistInfo(id)?.let(::wikiEntity)?.let(::wikiPhoto)
fun photoUrl(file:String)="https://commons.wikimedia.org/wiki/Special:FilePath/"+Uri.encode(file)+"?width=500"
