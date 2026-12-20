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
        val image=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            ctx.openFileOutput("$name.png",0).use { check(image.compress(Bitmap.CompressFormat.PNG,100,it)) }
        } finally { image.recycle() }
    }

    @Test fun navigate(){
        check(ctx.packageName.endsWith(".debug"))
        val db=MusicDb.get(ctx).library()
        check(db.latestPlay()==null) { "Use um emulador descartável sem dados." }
        ctx.syncPrefs().edit().putBoolean("enabled",false).commit()
        ctx.getSharedPreferences("options",0).edit().putBoolean("art",false).commit()
        val now=System.currentTimeMillis()/1000-60
        db.save(List(240){i->Play(now-i*600L,"Grupo ${i%8}","Faixa ${i%20}","Disco ${i%4}")})
        val start=SystemClock.elapsedRealtime()
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.waitUntil(20000){ui.onAllNodesWithText("Retrospectiva").fetchSemanticsNodes().isNotEmpty()}
            val elapsed=SystemClock.elapsedRealtime()-start
            ui.onNodeWithText("24 h").assertIsSelected()
            capture("inicio")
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
