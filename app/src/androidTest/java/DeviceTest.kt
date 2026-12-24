package io.github.fractalxg.music

import android.graphics.Bitmap
import android.os.Debug
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*

class DeviceTest {
    @get:Rule val ui=createEmptyComposeRule()
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val ctx=instrumentation.targetContext

    private fun capture(name:String){
        ui.waitForIdle()
        val raw=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val image=if(raw.config==Bitmap.Config.HARDWARE)
            requireNotNull(raw.copy(Bitmap.Config.ARGB_8888,false)).also {raw.recycle()} else raw
        try {
            ctx.openFileOutput("$name.png",0).use { check(image.compress(Bitmap.CompressFormat.PNG,100,it)) }
            // Ignore system bars. A uniform frame is not a useful visual artifact.
            var min=255
            var max=0
            for(y in image.height/8 until image.height*7/8 step 4){
                for(x in 0 until image.width step 4){
                    val pixel=image.getPixel(x,y)
                    val value=(android.graphics.Color.red(pixel)+android.graphics.Color.green(pixel)+
                        android.graphics.Color.blue(pixel))/3
                    min=minOf(min,value)
                    max=maxOf(max,value)
                }
            }
            check(max-min>=40){"Captura sem contraste em $name"}
        } finally { image.recycle() }
    }

    private fun checkSharedEdges(){
        val stats=statistics(emptyList(),7,java.time.LocalDate.now(),java.time.ZoneOffset.UTC)
        val tiles=List(15){Tile("cover-$it",Ref(Kind.ALBUM,"Grupo","Álbum $it"),1,0)}
        val cover=Bitmap.createBitmap(30,30,Bitmap.Config.ARGB_8888)
        cover.eraseColor(android.graphics.Color.RED)
        for(enabled in listOf(true,false)){
            val home=snapshotOfWall("ÚLTIMOS 7 DIAS",stats,tiles,0,WallSettings(3,5,0),enabled)
            for(format in listOf(null)+CardFormat.entries){
                val image=homeImage(home,List(15){cover},format)
                try {
                    Assert.assertTrue(android.graphics.Color.green(image.getPixel(0,0))>200)
                    for(x in 0 until image.width step 11)
                        Assert.assertEquals(android.graphics.Color.RED,image.getPixel(x,image.height-1))
                    Assert.assertEquals(android.graphics.Color.RED,image.getPixel(image.width-1,image.height-1))
                    val y=if(format==CardFormat.DESKTOP) 5 else 330
                    Assert.assertEquals(enabled,image.getPixel(image.width-1,y)==0xff1c232c.toInt())
                } finally { image.recycle() }
            }
        }
        cover.recycle()
    }

    @Test fun navigate(){
        checkSharedEdges()
        check(ctx.packageName.endsWith(".debug"))
        val db=MusicDb.get(ctx).library()
        check(db.latestPlay()==null) { "Use um emulador descartável sem dados." }
        ctx.syncPrefs().edit().putBoolean("enabled",false).commit()
        ctx.getSharedPreferences("options",0).edit().putBoolean("art",true).putInt("wallColumns",5).commit()
        val loader=coil.ImageLoader.Builder(ctx).components {
            add(object:coil.intercept.Interceptor {
                override suspend fun intercept(chain:coil.intercept.Interceptor.Chain):coil.request.ImageResult {
                    val bitmap=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(0xff000000.toInt() or (chain.request.data.hashCode() and 0xffffff))
                    return coil.request.SuccessResult(android.graphics.drawable.BitmapDrawable(ctx.resources,bitmap),
                        chain.request,coil.decode.DataSource.MEMORY)
                }
            })
        }.build()
        coil.Coil.setImageLoader(loader)
        val now=System.currentTimeMillis()/1000-60
        db.save(List(240){i->Play(now-i*600L,"Grupo ${i%8}","Faixa ${i%20}","Disco ${i%16}",
            cover="https://lastfm-img.freetls.fastly.net/i/u/300x300/"+(i%16).toString(16).repeat(32)+".jpg")})
        val start=SystemClock.elapsedRealtime()
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.waitUntil(20000){ui.onAllNodesWithText("Retrospectiva").fetchSemanticsNodes().isNotEmpty()}
            val elapsed=SystemClock.elapsedRealtime()-start
            ui.onNodeWithText("24 h").assertIsSelected()
            capture("inicio")
            ui.onNodeWithText("Retrospectiva").performClick()
            ui.waitUntil(20000){ui.onAllNodesWithContentDescription("Arte da retrospectiva").fetchSemanticsNodes().isNotEmpty()}
            ui.onNodeWithContentDescription("Arte da retrospectiva").assertIsDisplayed()
            fun checkLayout(){
                val art=ui.onNodeWithContentDescription("Arte da retrospectiva").fetchSemanticsNode().boundsInRoot
                val copy=ui.onNodeWithTag("story-copy").fetchSemanticsNode().boundsInRoot
                Assert.assertTrue(art.height>0 && art.bottom<=copy.top)
            }
            checkLayout()
            capture("retrospectiva")
            ui.onNodeWithText("Avançar").performScrollTo().performClick()
            ui.waitUntil(20000){ui.onAllNodesWithContentDescription("Arte da retrospectiva").fetchSemanticsNodes().isNotEmpty()}
            checkLayout()
            capture("artista")
            ui.onNodeWithText("Fechar").performClick()
            ui.onNodeWithTag("feed").performScrollToNode(hasTestTag("cover-wall"))
            ui.onNodeWithTag("cover-wall").performScrollTo()
            val cells=ui.onAllNodesWithTag("cover-cell").fetchSemanticsNodes()
            Assert.assertEquals(3,cells.map { it.boundsInRoot.top }.distinct().size)
            capture("mural")
            ui.onNodeWithTag("feed").performScrollToIndex(0)
            ui.onNodeWithContentDescription("Compartilhar resumo e mural").performClick()
            ui.waitUntil(20000){ui.onAllNodesWithText("PNG · 1280 × 1376 px").fetchSemanticsNodes().isNotEmpty()}
            ui.onNodeWithContentDescription("Prévia do cartão").performScrollTo()
            capture("compartilhar")
            ui.onNodeWithText("Celular · Stories 9:16").performScrollTo().performClick()
            ui.waitUntil(10000){ui.onAllNodesWithText("PNG · 1080 × 1920 px").fetchSemanticsNodes().isNotEmpty()}
            ui.onNodeWithText("Computador · X 16:9").performScrollTo().performClick()
            ui.waitUntil(10000){ui.onAllNodesWithText("PNG · 1920 × 1080 px").fetchSemanticsNodes().isNotEmpty()}
            ui.onNodeWithText("Cancelar").performClick()
            ui.onNodeWithTag("feed").performScrollToNode(hasTestTag("cover-wall"))
            ctx.getSharedPreferences("options",0).edit().putInt("wallLimit",4).commit()
            ui.waitUntil(10000){ ui.onAllNodesWithTag("cover-cell").fetchSemanticsNodes().size==4 }
            ui.onNodeWithTag("cover-wall").performScrollTo()
            val compact=ui.onAllNodesWithTag("cover-cell").fetchSemanticsNodes()
            Assert.assertEquals(1,compact.map { it.boundsInRoot.top }.distinct().size)
            capture("mural-compacto")
            ui.onNodeWithTag("feed").performScrollToIndex(0)
            val sample=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
            sample.eraseColor(android.graphics.Color.MAGENTA)
            val share=cardIntent(ctx,"01/01/26",Slide("Teste","Exemplo","Card"),listOf(sample))
            val uri=share.getParcelableExtra(android.content.Intent.EXTRA_STREAM,android.net.Uri::class.java)!!
            val exported=ctx.contentResolver.openInputStream(uri)!!.use {android.graphics.BitmapFactory.decodeStream(it)}
            Assert.assertEquals(android.graphics.Color.MAGENTA,exported.getPixel(540,400))
            ui.onNodeWithText("7 d").performClick().assertIsSelected()
            ui.onNodeWithText("Rankings").performClick()
            ui.waitUntil(15000){ui.onAllNodesWithText("Grupo 0").fetchSemanticsNodes().isNotEmpty()}
            ui.onNodeWithText("Grupo 0").assertIsDisplayed()
            capture("ranking")
            ui.onNodeWithText("Análises").performClick()
            ui.waitUntil(15000){ui.onAllNodesWithText("Seu período em resumo").fetchSemanticsNodes().isNotEmpty()}
            ui.onNodeWithText("Seu período em resumo").assertIsDisplayed()
            capture("analises")
            ui.onNodeWithText("Ajustes").performClick()
            ui.onNodeWithText("Diagnóstico").performScrollTo().performClick()
            ui.onNodeWithText("Diagnóstico local").assertIsDisplayed()
            capture("diagnostico")
            ctx.openFileOutput("metrics.txt",0).bufferedWriter().use { out ->
                out.write("activity_to_content_ms=$elapsed\npss_kib=${Debug.getPss()}\n")
            }
        }
    }
}
