package io.github.fractalxg.music

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.work.*
import coil.imageLoader
import coil.network.HttpException
import coil.request.*
import com.google.gson.JsonObject
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

private const val JOB="missing-covers"
private const val BASE="https://coverartarchive.org/release-group/"
fun archiveCover(id:String)="$BASE$id/front-250"
fun Ref.coverKey()="${kind.name}:${artist.length}:$artist$name"
fun Play.coverRef()=ref(if(album.isBlank()) Kind.SONG else Kind.ALBUM)
fun coverIdentity(url:String)=if(url.startsWith(BASE)) url.removePrefix(BASE).substringBefore('/')
    else url.substringAfterLast('/').substringBefore('.')

fun releaseId(ref:Ref,data:JsonObject,artistId:String?):String? {
    val groups=data.getAsJsonArray("release-groups") ?: return null
    val matching=groups.map { it.asJsonObject }.filter { group ->
        val credits=group.getAsJsonArray("artist-credit") ?: return@filter false
        val artist=credits.joinToString("") { credit ->
            val c=credit.asJsonObject
            (c["name"]?.asString ?: c["artist"].asJsonObject["name"].asString)+
                c["joinphrase"]?.asString.orEmpty()
        }
        artist.trim().equals(ref.artist.trim(),true) &&
            (artistId==null || credits.any { it.asJsonObject["artist"]?.asJsonObject?.get("id")?.asString==artistId }) &&
            group["title"].asString.trim().equals(ref.name.trim(),true) &&
            group["id"].asString.matches(mbid) &&
            (group.getAsJsonArray("secondary-types")?.size() ?: 0)==0
    }
    val singles=matching.filter { it["primary-type"]?.asString=="Single" }
    val preferred=if(ref.kind==Kind.SONG) singles else matching
    return preferred.singleOrNull()?.get("id")?.asString
}

private suspend fun searchRelease(ref:Ref,id:String?):String? {
    fun escape(s:String)=s.trim().replace("\\","\\\\").replace("\"","\\\"")
    if(ref.name.length>250 || ref.artist.length>200) return null
    val query=Uri.encode("releasegroup:\"${escape(ref.name)}\" AND artist:\"${escape(ref.artist)}\"")
    val data=musicBrainz("?query=$query&fmt=json&limit=10","release-group") ?: return null
    return releaseId(ref,data,id)
}

fun missingCovers(rows:List<Play>,catalog:Catalog,ignored:Set<String>):List<Ref> =
    rows.filter { catalog.cover(it)==null }.groupBy { it.coverRef() }
        .filterKeys { it.coverKey() !in ignored }
        .entries.sortedWith(compareByDescending<Map.Entry<Ref,List<Play>>> { e ->
            e.value.maxOf { if(it.source=="Last.fm") 0L else it.time }
        }.thenByDescending { it.value.size }).map { it.key }

fun Context.coversEnabled()=syncPrefs().getBoolean("enabled",true) &&
    getSharedPreferences("options",0).getBoolean("art",true)

fun Context.scheduleCovers(next:Boolean=false,delaySeconds:Long=0){
    val manager=WorkManager.getInstance(this)
    if(!coversEnabled()){manager.cancelUniqueWork(JOB);return}
    val request=OneTimeWorkRequestBuilder<CoverWorker>()
        .setInitialDelay(delaySeconds,TimeUnit.SECONDS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .setBackoffCriteria(BackoffPolicy.LINEAR,30,TimeUnit.SECONDS).build()
    manager.enqueueUniqueWork(JOB,if(next) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP,request)
}

class CoverWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    private val ctx=applicationContext
    internal var snapshot:()->List<Play> = { MusicDb.get(ctx).library().snapshot() }
    internal var search:suspend (Ref,String?)->String? = ::searchRelease
    internal var download:suspend (String)->Boolean={url ->
        val result=ctx.imageLoader.execute(ImageRequest.Builder(ctx).data(url).size(250)
            .addHeader("User-Agent","FractalMusic/${BuildConfig.VERSION_NAME} (https://github.com/fractalxg/fractal-music-android)").build())
        if(result is ErrorResult){
            val error=result.throwable
            if((error as? HttpException)?.response?.code!=404) throw error
            false
        } else true
    }
    override suspend fun doWork():Result=withContext(Dispatchers.IO){
        if(!ctx.coversEnabled()) return@withContext Result.success()
        val cache=ctx.getSharedPreferences("coverIds",0)
        val misses=ctx.getSharedPreferences("coverMisses",0)
        val errors=ctx.getSharedPreferences("coverErrors",0)
        val rows=snapshot()
        val catalog=Catalog(rows,cache.all)
        val pending=missingCovers(rows,catalog,misses.all.keys)
        val start=SystemClock.elapsedRealtime()
        var done=0
        fun status(text:String){ctx.syncPrefs().edit().putString("covers",text).apply()}
        for(ref in pending.take(20)){
            if(!ctx.coversEnabled() || isStopped) return@withContext Result.success()
            if(SystemClock.elapsedRealtime()-start>180000L) break
            status("Capas pendentes • ${pending.size-done}")
            val key=ref.coverKey()
            try {
                val id=search(ref,catalog.artistId(ref.artist)?.takeIf { it.matches(mbid) })
                if(id!=null && id.matches(mbid) && download(archiveCover(id))){
                    cache.edit().putString(key,id).commit()
                } else misses.edit().putBoolean(key,true).apply()
            } catch(e:CancellationException){throw e}
            catch(e:Exception){
                val failures=errors.getInt(key,0)+1
                errors.edit().putInt(key,failures).apply()
                if(failures<=3 || e is Throttled){
                    status("Capas • nova tentativa agendada")
                    if(done==0) return@withContext Result.retry()
                    ctx.scheduleCovers(true,30)
                    return@withContext Result.success()
                }
                misses.edit().putBoolean(key,true).apply()
            }
            errors.edit().remove(key).apply()
            done++
        }
        if(pending.size>done) ctx.scheduleCovers(true)
        else status("Busca de capas concluída")
        Result.success()
    }
}
