package io.github.fractalxg.music

import android.content.*
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Shader
import android.text.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.*

internal enum class CardFormat(val label:String,val width:Int,val height:Int){
    PHONE("Celular · Stories 9:16",1080,1920),
    DESKTOP("Computador · X 16:9",1920,1080),
    FEED("Feed 4:5",1080,1350)
}
internal data class ShareCard(val date:String,val slide:Slide,val art:List<Bitmap>,val genre:String,val wall:WallSettings?=null)

internal fun renderCard(card:ShareCard,format:CardFormat):Bitmap {
    val bitmap=Bitmap.createBitmap(format.width,format.height,Bitmap.Config.ARGB_8888)
    val canvas=android.graphics.Canvas(bitmap)
    val theme=palette(card.genre)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    val width=format.width.toFloat()
    val height=format.height.toFloat()
    val wide=format==CardFormat.DESKTOP
    val tall=format==CardFormat.PHONE
    val padding=if(tall)260f else if(wide)110f else 100f
    paint.shader=android.graphics.LinearGradient(0f,0f,width,height,theme.wash.toInt(),theme.base.toInt(),Shader.TileMode.CLAMP)
    canvas.drawPaint(paint)
    paint.shader=null
    paint.color=theme.accent.toInt()
    paint.textSize=39f
    paint.isFakeBoldText=true
    canvas.drawText("FRACTAL   /   MUSIC",76f,padding,paint)
    canvas.drawText(card.date,76f,height-padding+20f,paint)
    paint.textAlign=Paint.Align.RIGHT
    paint.textSize=31f
    canvas.drawText(TextUtils.ellipsize(card.genre.uppercase(),TextPaint(paint),500f,TextUtils.TruncateAt.END).toString(),
        width-76f,padding,paint)
    paint.textAlign=Paint.Align.LEFT
    canvas.save()
    canvas.translate(60f,when {wide->300f;tall->355f;else->155f})
    drawSleeves(canvas,card.art,theme,1f,card.wall)
    canvas.restore()
    val left=if(wide)1090f else 76f
    val available=(width-left-76).toInt()
    fun block(text:String,y:Float,size:Float,lines:Int):Float {
        val style=TextPaint(paint).apply { textSize=size }
        val layout=StaticLayout.Builder.obtain(text,0,text.length,style,available)
            .setIncludePad(false).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()
        canvas.save()
        canvas.translate(left,y)
        layout.draw(canvas)
        canvas.restore()
        return y+layout.height
    }
    val header=block(card.slide.heading,when {wide->265f;tall->920f;else->670f},if(wide)34f else 38f,2)
    paint.color=android.graphics.Color.WHITE
    val after=block(card.slide.big,header+24f,when {wide->62f;tall->80f;else->68f},3)
    paint.isFakeBoldText=false
    block(card.slide.caption,after+26f,if(tall)44f else 36f,4)
    return bitmap
}

private fun shareImage(ctx:Context,bitmap:Bitmap):Intent {
    val folder=File(ctx.cacheDir,"cards").apply {mkdirs()}
    folder.listFiles()?.filter {it.lastModified()<System.currentTimeMillis()-86400000}?.forEach { it.delete() }
    val file=File.createTempFile("fractal-",".png",folder)
    file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
    val uri=FileProvider.getUriForFile(ctx,ctx.packageName+".updates",file)
    return Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM,uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

internal fun cardIntent(ctx:Context,date:String,slide:Slide,art:List<Bitmap> = emptyList(),genre:String="",
                        format:CardFormat=CardFormat.FEED):Intent {
    val bitmap=renderCard(ShareCard(date,slide,art,genre),format)
    try {return shareImage(ctx,bitmap)} finally {bitmap.recycle()}
}

@Composable internal fun ShareDialog(card:ShareCard,prefs:SharedPreferences,close:()->Unit){
    FormatDialog(prefs,false,0,close){format->renderCard(card,requireNotNull(format))}
}

@Composable internal fun FormatDialog(prefs:SharedPreferences,home:Boolean,missing:Int,close:()->Unit,
    render:(CardFormat?)->Bitmap){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val prefKey=if(home)"homeFormat" else "cardFormat"
    var format by remember {mutableStateOf<CardFormat?>(CardFormat.entries.firstOrNull {it.name==prefs.getString(prefKey,null)}
        ?: if(home)null else CardFormat.PHONE)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf(false)}
    val preview=key(format){produceState<Bitmap?>(null,format){
        value=withContext(Dispatchers.Default){render(format)}
    }.value}
    AlertDialog(onDismissRequest={if(!busy) close()},title={Text("Formato da imagem")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),horizontalAlignment=Alignment.CenterHorizontally){
            val options:List<CardFormat?> = if(home) listOf(null)+CardFormat.entries else CardFormat.entries
            options.forEach { option ->
                Row(Modifier.fillMaxWidth().clickable(enabled=!busy){
                    format=option
                    prefs.edit().putString(prefKey,option?.name).apply()
                }.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                    RadioButton(selected=option==format,onClick=null)
                    Spacer(Modifier.width(10.dp))
                    Text(option?.label ?: "Original · como na Home")
                }
            }
            if(preview==null) LinearProgressIndicator()
            else Image(preview.asImageBitmap(),"Prévia do cartão",Modifier.fillMaxWidth().height(220.dp),contentScale=ContentScale.Fit)
            if(preview!=null) Text("PNG · ${preview.width} × ${preview.height} px")
            if(missing>0) Text("Capas indisponíveis com iniciais • $missing")
            if(error) Text("Não foi possível compartilhar. Tente novamente.")
        }
    },confirmButton={
        Button({
            val image=preview ?: return@Button
            busy=true
            scope.launch {
                try {
                    val intent=withContext(Dispatchers.IO){shareImage(ctx,image)}
                    ctx.startActivity(Intent.createChooser(intent,"Compartilhar card"))
                    close()
                }catch(e:CancellationException){throw e}
                catch(e:Exception){error=true}
                finally{busy=false}
            }
        },enabled=preview!=null && !busy){Text("Compartilhar")}
    },dismissButton={TextButton(close,enabled=!busy){Text("Cancelar")}})
}
