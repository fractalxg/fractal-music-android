package io.github.fractalxg.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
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

internal fun storyImages(slide:Slide,catalog:Catalog,photos:Map<String,String>,online:Boolean,dir:File):List<StoryImage>{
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
        if(result.size>=8) break
    }
    for(ref in slide.art){
        if(result.size>=8) break
        portrait(ref.artist)
    }
    if(online && result.isEmpty()){
        // The metadata queue may not have reached these releases yet.
        slide.art.take(3).forEach { result+=StoryImage(it,null) }
    }
    return result
}

private suspend fun Context.storyBitmap(item:StoryImage,size:Int):Bitmap? {
    suspend fun load(model:Any):Bitmap? {
        val request=ImageRequest.Builder(this@storyBitmap).data(model).size(size)
            .allowHardware(false).addHeader("User-Agent","FractalMusic/${BuildConfig.VERSION_NAME} (https://github.com/fractalxg/fractal-music-android)").build()
        return (imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
    }
    item.model?.let { model -> load(model)?.let { return it } }
    if(item.ref.kind==Kind.ARTIST || !coversEnabled()) return null
    val excluded=setOfNotNull(artSource(item.model.toString()))
    val url=alternativeArt(item.ref,excluded) ?: return null
    return load(url)
}

internal suspend fun Context.loadStoryArt(items:List<StoryImage>,single:Boolean,show:(Bitmap)->Unit){
    suspend fun read(item:StoryImage)=try {
        withTimeoutOrNull(6000){withContext(Dispatchers.IO){storyBitmap(item,if(single) 560 else 320)}}
    } catch(e:CancellationException){throw e}
    catch(e:Exception){null}
    if(single){
        for(item in items.take(3)){
            val bmp=read(item) ?: continue
            show(collage(listOf(bmp)))
            break
        }
    } else coroutineScope {
        val slots=arrayOfNulls<Bitmap>(items.size)
        val limit=Semaphore(3)
        items.forEachIndexed {i,item->launch {
            val bitmap=limit.withPermit { read(item) } ?: return@launch
            slots[i]=bitmap
            show(collage(slots.filterNotNull()))
        }}
    }
}

// The same center crops and spacing are used on screen and in the shared PNG.
internal fun collage(images:List<Bitmap>):Bitmap {
    require(images.size in 1..8)
    val rows=if(images.size>4) 2 else 1
    val columns=(images.size+rows-1)/rows
    val side=if(columns<=2) 448 else 224
    val stride=side+10
    val out=Bitmap.createBitmap(columns*stride-10,rows*stride-10,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(out)
    val paint=Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    images.forEachIndexed {i,b->
        val crop=minOf(b.width,b.height)
        val x=(b.width-crop)/2
        val y=(b.height-crop)/2
        val left=(i%columns)*stride+if(i>=columns && images.size%2!=0) stride/2 else 0
        val top=i/columns*stride
        val dst=RectF(left.toFloat(),top.toFloat(),(left+side).toFloat(),(top+side).toFloat())
        canvas.save()
        canvas.clipPath(android.graphics.Path().apply {addRoundRect(dst,16f,16f,android.graphics.Path.Direction.CW)})
        canvas.drawBitmap(b,Rect(x,y,x+crop,y+crop),dst,paint)
        canvas.restore()
    }
    return out
}
