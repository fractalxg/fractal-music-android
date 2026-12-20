package io.github.fractalxg.music

import android.content.Context
import androidx.work.*
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

private const val QUEUE="artist-metadata"
fun Context.syncPrefs()=getSharedPreferences("metadata",0)

fun Context.scheduleMetadata(append:Boolean=false,waitSeconds:Long=0,restart:Boolean=false){
    if(!append) scheduleCovers(restart=restart)
    if(!syncPrefs().getBoolean("enabled",true)) return
    val request=OneTimeWorkRequestBuilder<MetadataWorker>()
        .setInitialDelay(waitSeconds,TimeUnit.SECONDS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .setBackoffCriteria(BackoffPolicy.LINEAR,30,TimeUnit.SECONDS).build()
    WorkManager.getInstance(this).enqueueUniqueWork(QUEUE,
        if(restart) ExistingWorkPolicy.REPLACE else if(append) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP,request)
}

fun Context.setMetadataEnabled(on:Boolean){
    syncPrefs().edit().putBoolean("enabled",on)
        .putString("status",if(on)"Aguardando conexão e agendamento" else "Pesquisa pausada").apply()
    if(on) scheduleMetadata(true) else WorkManager.getInstance(this).cancelUniqueWork(QUEUE)
    scheduleCovers()
}

fun pendingArtists(artists:List<ArtistTask>,genres:Set<String>,photos:Set<String>,
                   checked:Map<String,*>,images:Boolean):List<ArtistTask> =
    artists.filter { a ->
        a.variants<=1 && checked[a.artist]!=a.known &&
            (a.artist !in genres || (images && a.artist !in photos))
    }.sortedWith(compareByDescending<ArtistTask>{it.recent}
        .thenByDescending { it.artist !in genres }
        .thenByDescending { it.variants==1 }.thenByDescending { it.plays })

class MetadataWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    internal var getArtist:suspend (String)->com.google.gson.JsonObject? = ::artistInfo
    internal var findArtist:suspend (String)->String? = ::resolveArtist
    internal var getPhoto:(String)->String? = ::wikiPhoto
    private val ctx=applicationContext
    private val state=ctx.syncPrefs()
    private val genres=ctx.getSharedPreferences("genres",0)
    private val photos=ctx.getSharedPreferences("portraits",0)
    private val options=ctx.getSharedPreferences("options",0)
    private val resolved=ctx.getSharedPreferences("resolved",0)
    private val checked=ctx.getSharedPreferences("checked",0)
    private val misses=ctx.getSharedPreferences("missingPhotos",0)
    private val errors=ctx.getSharedPreferences("lookupFailures",0)
    private fun enabled()=state.getBoolean("enabled",true) && !isStopped
    private fun images()=options.getBoolean("art",true)
    private fun status(text:String){ if(enabled()) state.progress("status",text,-1,0) }
    private fun remaining():List<ArtistTask>{
        val artists=MusicDb.get(ctx).library().artists()
        return pendingArtists(artists,genres.all.keys,photos.all.keys+misses.all.keys,checked.all,images())
    }
    private suspend fun process(a:ArtistTask){
        val name=a.artist
        val id=a.known.takeIf { it.matches(mbid) } ?: resolved.getString(name,null) ?: findArtist(name)
        if(id==null){
            checked.edit().putString(name,a.known).commit()
            return
        }
        resolved.edit().putString(name,id).apply()
        val data=getArtist(id)
        if(!enabled()) return
        if(!genres.contains(name)){
            val genre=data?.let { primaryGenre(it.toString()) }.orEmpty()
            withContext(Dispatchers.Main){
                if(!genres.contains(name)) genres.edit().putString(name,genre).apply()
            }
        }
        if(!images() || photos.contains(name) || misses.contains(name)) return
        val file=data?.let(::wikiEntity)?.let(getPhoto)
        if(!enabled() || !images()) return
        if(file==null) {
            misses.edit().putBoolean(name,true).apply()
        } else {
            withContext(Dispatchers.Main){
                if(!photos.contains(name) && !misses.contains(name)) photos.edit().putString(name,file).apply()
            }
            if(photos.getString(name,null)==file){
                ctx.imageLoader.execute(ImageRequest.Builder(ctx).data(photoUrl(file)).size(500)
                    .addHeader("User-Agent","FractalMusic/${BuildConfig.VERSION_NAME} (https://github.com/fractalxg/fractal-music-android)").build())
            }
        }
    }
    override suspend fun doWork():Result=withContext(Dispatchers.IO){
        if(!enabled()) return@withContext Result.success()
        val pending=remaining().sortedBy { errors.getInt(it.artist,0) }
        val start=android.os.SystemClock.elapsedRealtime()
        for((i,a) in pending.take(24).withIndex()){
            if(!enabled()) return@withContext Result.success()
            if(android.os.SystemClock.elapsedRealtime()-start>180000) break
            state.progress("status","${pending.size-i} artistas na fila • ${a.artist}",i,minOf(pending.size,24))
            state.edit().putString("artist",a.artist).apply()
            try {
                process(a)
                errors.edit().remove(a.artist).apply()
            } catch(e:CancellationException){throw e}
            catch(e:Exception){
                ctx.audit("metadata",if(e is Throttled)"Serviço ocupado" else "Erro na consulta")
                val failures=errors.getInt(a.artist,0)+1
                errors.edit().putInt(a.artist,failures).apply()
                if(e !is Throttled && failures>=3){
                    checked.edit().putString(a.artist,a.known).apply()
                    continue
                }
                if(e !is Throttled && i>0) continue
                val wait=(e as? Throttled)?.seconds ?: 30L
                status("Pesquisa de artistas em espera • nova tentativa em pelo menos ${wait}s")
                if((i>0 || runAttemptCount>0 || wait!=30L) && enabled()){
                    ctx.scheduleMetadata(true,wait)
                    return@withContext Result.success()
                }
                return@withContext Result.retry()
            }
        }
        val left=remaining().size
        if(left>0 && enabled()){
            status("$left artistas na fila • aguardando próximo lote")
            ctx.scheduleMetadata(true)
        } else status("Fila concluída • resultados disponíveis na biblioteca")
        Result.success()
    }
}
