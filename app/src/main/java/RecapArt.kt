package io.github.fractalxg.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File

// Keep the period's ranking independent of the order in which images arrive.
internal fun recapRefs(rows:List<Play>):List<Ref> = rows.groupingBy { it.coverRef() }
    .eachCount().entries.sortedByDescending { it.value }.map { it.key }

internal data class StoryImage(val ref:Ref,val model:Any?)

internal fun storyImages(slide:Slide,catalog:Catalog,photos:Map<String,String>,online:Boolean,dir:File,maxItems:Int=8):List<StoryImage>{
    val result=mutableListOf<StoryImage>()
    val seen=hashSetOf<String>()
    fun portrait(artist:String){
        val file=photos[artist] ?: return
        val model=when {
            isPrivatePhoto(file) -> File(dir,file)
            online -> photoUrl(file)
            else -> return
        }
        if(seen.add(file)) result+=StoryImage(Ref(Kind.ARTIST,artist,artist),model)
    }
    if(slide.focus?.kind==Kind.ARTIST) portrait(slide.focus.artist)
    if(online) for(ref in slide.art){
        val url=catalog.cover(ref) ?: continue
        if(seen.add(coverIdentity(url))) result+=StoryImage(ref,url)
        if(result.size>=maxItems) break
    }
    if(result.isEmpty() || slide.focus!=null) for(ref in slide.art){
        if(result.size>=maxItems) break
        portrait(ref.artist)
    }
    if(online && result.isEmpty()){
        // The metadata queue may not have reached these releases yet.
        slide.art.take(minOf(maxItems,3)).forEach { result+=StoryImage(it,null) }
    }
    return result
}

internal suspend fun Context.storyBitmap(item:StoryImage,size:Int):Bitmap? {
    suspend fun load(model:Any):Bitmap? {
        val request=ImageRequest.Builder(this@storyBitmap).data(model).size(size)
            .allowHardware(false).addHeader("User-Agent","FractalMusic/${BuildConfig.VERSION_NAME} (https://github.com/fractalxg/fractal-music-android)").build()
        return (imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
    }
    item.model?.let { model ->
        if(model is String){
            val larger=when {
                validCover(model) -> model.replace(Regex("/i/u/[^/]+/"),"/i/u/500x500/")
                model.startsWith("https://coverartarchive.org/") -> model.replace("/front-250","/front-500")
                artSource(model)==ArtSource.APPLE -> model.replace("100x100bb","600x600bb")
                else -> model
            }
            if(larger!=model) load(larger)?.let { return it }
        }
        load(model)?.let { return it }
    }
    if(item.ref.kind==Kind.ARTIST || !coversEnabled()) return null
    val excluded=setOfNotNull(artSource(item.model.toString()))
    val url=alternativeArt(item.ref,excluded) ?: return null
    return load(url)
}

internal suspend fun Context.loadStoryArt(items:List<StoryImage>,single:Boolean,show:(List<Bitmap>)->Unit){
    suspend fun read(item:StoryImage)=try {
        withTimeoutOrNull(6000){withContext(Dispatchers.IO){storyBitmap(item,if(single) 560 else 320)}}
    } catch(e:CancellationException){throw e}
    catch(e:Exception){null}
    if(single){
        for(item in items.take(3)){
            val bmp=read(item) ?: continue
            show(listOf(bmp))
            break
        }
    } else coroutineScope {
        val slots=arrayOfNulls<Bitmap>(items.size)
        val limit=Semaphore(3)
        items.forEachIndexed {i,item->launch {
            val bitmap=limit.withPermit { read(item) } ?: return@launch
            slots[i]=bitmap
            show(slots.filterNotNull())
        }}
    }
}
