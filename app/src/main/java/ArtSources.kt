package io.github.fractalxg.music

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.request.CachePolicy
import com.google.gson.JsonObject
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.URI

class MusicApplication:Application(),ImageLoaderFactory {
    override fun newImageLoader():ImageLoader {
        val loader=ImageLoader.Builder(this).diskCachePolicy(CachePolicy.DISABLED).build()
        val settings=getSharedPreferences("options",0)
        if(!settings.getBoolean("memoryImages",false)) CoroutineScope(Dispatchers.IO).launch {
            runCatching { loader.diskCache?.clear() }.onSuccess {
                settings.edit().putBoolean("memoryImages",true).apply()
            }
        }
        return loader
    }
}

enum class ArtSource(val label:String,val interval:Long){
    APPLE("iTunes",3200),DEEZER("Deezer",1100);
    val mutex=Mutex()
    var next=0L
    @Volatile var pausedUntil=0L
    fun url(ref:Ref):String {
        val term=Uri.encode(ref.artist+" "+ref.name)
        return when(this){
            APPLE -> "https://itunes.apple.com/search?term=$term&country=BR&limit=50&entity="+
                if(ref.kind==Kind.SONG)"song" else "album"
            DEEZER -> "https://api.deezer.com/search/"+(if(ref.kind==Kind.SONG)"track" else "album")+"?q=$term&limit=25"
        }
    }
}
fun artSource(url:String):ArtSource? {
    val uri=runCatching { URI(url) }.getOrNull() ?: return null
    if(uri.scheme!="https" || uri.userInfo!=null || uri.port!=-1) return null
    val host=uri.host ?: return null
    return when {
        host.endsWith(".mzstatic.com") -> ArtSource.APPLE
        host.endsWith(".dzcdn.net") -> ArtSource.DEEZER
        else -> null
    }
}
internal fun matchArt(ref:Ref,source:ArtSource,data:JsonObject):String?{
    val apple=source==ArtSource.APPLE
    val items=data.getAsJsonArray(if(apple)"results" else "data") ?: throw java.io.IOException()
    val song=ref.kind==Kind.SONG
    fun JsonObject.field(key:String)=get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
    return items.firstNotNullOfOrNull {
        val row=it.asJsonObject
        val artist=if(apple) row.field("artistName") else row.getAsJsonObject("artist")?.field("name")
        val title=row.field(if(!apple)"title" else if(song)"trackName" else "collectionName")
        if(!artist?.trim().equals(ref.artist.trim(),true) || !title.trim().equals(ref.name.trim(),true))
            return@firstNotNullOfOrNull null
        val url=if(apple) row.field("artworkUrl100")
            else (if(song)row.getAsJsonObject("album") else row)?.field("cover_medium")
        url?.takeIf { artSource(it)==source }
    }
}

internal suspend fun alternativeArt(ref:Ref,excluded:Set<ArtSource> = emptySet()):String? {
    if(ref.kind==Kind.ARTIST || ref.name.length>250 || ref.artist.length>200) return null
    val sources=ArtSource.entries.filterNot { it in excluded }
    var failure:Exception?=null
    for(source in if(ref.coverKey().hashCode()%2==0) sources else sources.reversed()){
        try {
            val link=source.mutex.withLock {
                val now=SystemClock.elapsedRealtime()
                if(source.pausedUntil>now) throw Throttled((source.pausedUntil-now)/1000+1)
                delay((source.next-now).coerceAtLeast(0))
                source.next=SystemClock.elapsedRealtime()+source.interval
                try {
                    fetchJson(source.url(ref))?.let { matchArt(ref,source,it) }
                } catch(e:CancellationException){throw e}
                catch(e:Exception){
                    source.pausedUntil=SystemClock.elapsedRealtime()+((e as? Throttled)?.seconds ?: 60)*1000
                    throw e
                }
            }
            if(link!=null) return link
        } catch(e:CancellationException){throw e}
        catch(e:Exception){failure=e}
    }
    failure?.let {throw it}
    return null
}
