package io.github.fractalxg.music

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.*
import java.io.File

private val sessionLinks=android.util.LruCache<Ref,String>(300)

@Composable fun SmartArt(ref:Ref,initial:Any?,modifier:Modifier,description:String?=null,
                        discover:Boolean=false,portraitFallback:String?=null,onBitmap:((Bitmap)->Unit)?=null){
    val ctx=LocalContext.current
    val online=LoadImages.current
    if(!online && initial !is File) return
    var model by remember(ref,initial){mutableStateOf<Any?>(
        if(initial is File || ref.kind==Kind.ARTIST) initial else sessionLinks.get(ref) ?: initial)}
    var tried by remember(ref,initial){mutableStateOf(setOf<ArtSource>())}
    var lookup by remember(ref,initial){mutableStateOf(model==null && discover)}
    LaunchedEffect(ref,initial,lookup,tried){
        if(!lookup || !ctx.coversEnabled() || ref.kind==Kind.ARTIST) return@LaunchedEffect
        val next=try {withContext(Dispatchers.IO){alternativeArt(ref,tried)}}
            catch(e:CancellationException){throw e}
            catch(e:Exception){null}
        if(next!=null) model=next
        lookup=false
    }
    if(model!=null) AsyncImage(
        model=remember(model,onBitmap!=null){
            ImageRequest.Builder(ctx).data(model).allowHardware(onBitmap==null)
                .addHeader("User-Agent","FractalMusic/${BuildConfig.VERSION_NAME} (https://github.com/fractalxg/fractal-music-android)").build()
        },contentDescription=description,modifier=modifier,contentScale=ContentScale.Crop,
        onSuccess={state->
            if(ref.kind!=Kind.ARTIST && model is String && model!=initial) sessionLinks.put(ref,model as String)
            (state.result.drawable as? BitmapDrawable)?.bitmap?.let { onBitmap?.invoke(it) }
        },
        onError={
            if(ref.kind==Kind.ARTIST && portraitFallback!=null && model!=portraitFallback && online){
                model=portraitFallback
            } else if(ref.kind!=Kind.ARTIST && model is String){
                sessionLinks.remove(ref)
                artSource(model as String)?.let { source -> tried=tried+source }
                model=null
                lookup=tried.size<ArtSource.entries.size
            }
        })
}
