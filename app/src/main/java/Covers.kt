package io.github.fractalxg.music

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.work.*
import com.google.gson.JsonObject
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

private const val JOB="missing-covers"
private const val BASE="https://coverartarchive.org/release-group/"
fun archiveCover(id:String)="$BASE$id/front-250"
fun Ref.coverKey()="${kind.name}:${artist.length}:$artist$name"
fun Play.coverRef()=ref(if(album.isBlank()) Kind.SONG else Kind.ALBUM)
fun coverIdentity(url:String)=if(url.startsWith(BASE)) url.removePrefix(BASE).substringBefore('/')
    else if(url.contains(".mzstatic.com/") || url.contains(".dzcdn.net/")) url.substringBefore('?')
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

internal suspend fun searchReleases(refs:List<Ref>,catalog:Catalog):Map<Ref,String?> {
    fun escape(s:String)=s.trim().replace("\\","\\\\").replace("\"","\\\"")
    val valid=refs.filter { it.name.length<=250 && it.artist.length<=200 }
    if(valid.isEmpty()) return emptyMap()
    val query=Uri.encode(valid.joinToString(" OR "){
        "(releasegroup:\"${escape(it.name)}\" AND artist:\"${escape(it.artist)}\")"
    })
    val data=if(query.length<=1600 || valid.size==1)
        musicBrainz("?query=$query&fmt=json&limit=100","release-group") else null
    if(valid.size>1 && (data==null || (data["count"]?.asInt ?: 0)>100)){
        val mid=valid.size/2
        return searchReleases(valid.take(mid),catalog)+searchReleases(valid.drop(mid),catalog)
    }
    if(data==null || (data["count"]?.asInt ?: 0)>100) return emptyMap()
    return valid.associateWith { ref ->
        releaseId(ref,data,catalog.artistId(ref.artist)?.takeIf { it.matches(mbid) })
    }
}

fun missingCovers(rows:List<Play>,catalog:Catalog,ignored:Set<String>):List<Ref> =
    rows.filter { catalog.cover(it)==null }.groupBy { it.coverRef() }
        .filterKeys { it.coverKey() !in ignored }
        .entries.sortedWith(compareByDescending<Map.Entry<Ref,List<Play>>> { e ->
            e.value.maxOf { if(it.source=="Last.fm") 0L else it.time }
        }.thenByDescending { it.value.size }).map { it.key }

fun Context.coversEnabled()=syncPrefs().getBoolean("enabled",true) &&
    getSharedPreferences("options",0).getBoolean("art",true)

fun Context.scheduleCovers(next:Boolean=false,delaySeconds:Long=0,restart:Boolean=false){
    val manager=WorkManager.getInstance(this)
    if(!coversEnabled()){manager.cancelUniqueWork(JOB);return}
    val request=OneTimeWorkRequestBuilder<CoverWorker>()
        .setInitialDelay(delaySeconds,TimeUnit.SECONDS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .setBackoffCriteria(BackoffPolicy.LINEAR,30,TimeUnit.SECONDS).build()
    manager.enqueueUniqueWork(JOB,if(restart) ExistingWorkPolicy.REPLACE else if(next) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP,request)
}

class CoverWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    private val ctx=applicationContext
    internal var enqueueNext:(Long)->Unit={ctx.scheduleCovers(true,it)}
    internal var snapshot:()->List<Play> = { MusicDb.get(ctx).library().snapshot() }
    internal var search:suspend (List<Ref>,Catalog)->Map<Ref,String?> = ::searchReleases
    internal var alternate:suspend (Ref)->String?={alternativeArt(it)}
    override suspend fun doWork():Result=withContext(Dispatchers.IO){
        if(!ctx.coversEnabled()) return@withContext Result.success()
        val cache=ctx.getSharedPreferences("coverIds",0)
        val misses=ctx.getSharedPreferences("coverMisses",0)
        val errors=ctx.getSharedPreferences("coverErrors",0)
        // Older builds kept a second copy of the MusicBrainz IDs while fetching images.
        val legacy=ctx.getSharedPreferences("coverResolved",0)
        if(legacy.all.isNotEmpty()){
            val migrated=cache.edit()
            for((key,id) in legacy.all){
                if(id is String && id.matches(mbid) && !cache.contains(key)) migrated.putString(key,id)
            }
            if(migrated.commit()) legacy.edit().clear().apply()
        }
        val rows=snapshot()
        val catalog=Catalog(rows,cache.all)
        val pending=missingCovers(rows,catalog,misses.all.keys)
        val batch=pending.sortedBy { errors.getInt(it.coverKey(),0) }.take(24)
        val start=SystemClock.elapsedRealtime()
        var done=0
        var wait=0L
        fun status(text:String,active:Boolean=false){
            ctx.syncPrefs().progress("covers",text,if(active) done else -1,batch.size)
        }
        for(group in batch.chunked(6)){
            if(!ctx.coversEnabled() || isStopped) return@withContext Result.success()
            if(SystemClock.elapsedRealtime()-start>180000L) break
            status("MusicBrainz • ${pending.size-done} capas pendentes",true)
            var primaryError=false
            val ids=try {
                search(group,catalog)
            } catch(e:CancellationException){throw e}
            catch(e:Exception){
                primaryError=true
                wait=(e as? Throttled)?.seconds ?: 30
                ctx.audit("cover","MusicBrainz indisponível • consultando outras fontes")
                emptyMap()
            }
            val saved=cache.edit()
            for(ref in group){
                if(!ctx.coversEnabled() || isStopped) return@withContext Result.success()
                val key=ref.coverKey()
                val id=ids[ref]?.takeIf { it.matches(mbid) }
                var temporary=primaryError
                val link=id ?: try {
                    status("iTunes / Deezer • ${pending.size-done} capas pendentes",true)
                    alternate(ref)?.takeIf { artSource(it)!=null }
                } catch(e:CancellationException){throw e}
                catch(e:Exception){
                    temporary=true
                    wait=maxOf(wait,(e as? Throttled)?.seconds ?: 30)
                    ctx.audit("cover","Fonte alternativa indisponível")
                    null
                }
                if(link!=null) saved.putString(key,link)
                else if(temporary){
                    val failures=errors.getInt(key,0)+1
                    if(failures<4){
                        errors.edit().putInt(key,failures).apply()
                        continue
                    }
                    misses.edit().putBoolean(key,true).apply()
                } else misses.edit().putBoolean(key,true).apply()
                errors.edit().remove(key).apply()
                done++
            }
            saved.commit()
            if(wait>0) break
        }
        if(done==pending.size) status("Busca de capas concluída")
        else {
            if(done==0 && wait==0L) wait=30
            status("${pending.size-done} capas na fila • "+if(wait>0)"nova tentativa em pelo menos ${wait}s" else "próximo lote")
            if(done==0 && runAttemptCount==0 && wait==30L) return@withContext Result.retry()
            enqueueNext(wait)
        }
        Result.success()
    }
}
