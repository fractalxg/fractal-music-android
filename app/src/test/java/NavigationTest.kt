package io.github.fractalxg.music

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w390dp-h844dp")
class NavigationTest {
    @get:Rule(order=0) val work=object:org.junit.rules.ExternalResource(){
        override fun before(){ androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(org.robolectric.RuntimeEnvironment.getApplication()) }
    }
    @get:Rule(order=1) val ui=createAndroidComposeRule<MainActivity>()
    @Test fun sharedWallUsesVisiblePageAndFormat(){
        val tiles=List(21){Tile("cover-$it",Ref(Kind.ALBUM,"Grupo","Álbum $it"),1,0)}
        val stats=statistics(emptyList(),7,java.time.LocalDate.now(),java.time.ZoneOffset.UTC)
        val home=snapshotOfWall("ÚLTIMOS 7 DIAS",stats,tiles,3,WallSettings(3,5,0))
        org.junit.Assert.assertEquals(tiles.subList(3,18),home.tiles)
        org.junit.Assert.assertEquals(3,home.lines)
        org.junit.Assert.assertEquals(5,home.columns)
        val sample=android.graphics.Bitmap.createBitmap(20,20,android.graphics.Bitmap.Config.ARGB_8888)
        for(format in listOf(null)+CardFormat.entries){
            val png=homeImage(home,List(15){sample},format)
            org.junit.Assert.assertEquals(format?.width ?: 1280,png.width)
            org.junit.Assert.assertEquals(format?.height ?: 1056,png.height)
            png.recycle()
        }
        val compact=snapshotOfWall("24 h",stats,tiles,0,WallSettings(3,5,4))
        org.junit.Assert.assertEquals(1,compact.lines)
        org.junit.Assert.assertEquals(4,compact.columns)
    }
    @Test fun exportsThreeShapes(){
        val choices=mapOf(CardFormat.PHONE to (1080 to 1920),CardFormat.DESKTOP to (1920 to 1080),CardFormat.FEED to (1080 to 1350))
        val image=android.graphics.Bitmap.createBitmap(120,120,android.graphics.Bitmap.Config.ARGB_8888)
        for((format,size) in choices){
            val card=ShareCard("01/01/26",Slide("Mural","Título longo ".repeat(15),"Texto ".repeat(50)),
                List(12){image},"Rock",WallSettings())
            val out=renderCard(card,format)
            org.junit.Assert.assertEquals(size.first,out.width)
            org.junit.Assert.assertEquals(size.second,out.height)
            out.recycle()
        }
    }
    @Test fun automaticBackupWritesRestorableFile(){
        val ctx=ui.activity.applicationContext
        val target=java.io.File.createTempFile("backup-test",".json",ctx.cacheDir)
        val prefs=ctx.getSharedPreferences("daily-backup",0)
        val play=Play(1700000123,"Backup","Test","",durationMs=150000)
        val db=MusicDb.get(ctx)
        val worker=androidx.work.testing.TestListenableWorkerBuilder<BackupWorker>(ctx).build()
        prefs.edit().putString("uri",android.net.Uri.fromFile(target).toString()).commit()
        try {
            kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO){
                db.library().save(listOf(play))
                org.junit.Assert.assertEquals(androidx.work.ListenableWorker.Result.success(),worker.doWork())
                val other=androidx.room.Room.inMemoryDatabaseBuilder(ctx,MusicDb::class.java).build()
                try {
                    target.bufferedReader().use { other.restoreBackup(it) }
                    org.junit.Assert.assertTrue(play in other.library().snapshot())
                } finally {other.close()}
            }
        } finally {prefs.edit().clear().commit();target.delete()}
    }
    @Test fun shareOnlySelectedCard(){
        val intent=cardIntent(ui.activity,"01/01/26",Slide("Favorita","Som","Banda"))
        val uri=intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM,android.net.Uri::class.java)!!
        org.junit.Assert.assertEquals("image/png",intent.type)
        org.junit.Assert.assertEquals("content",uri.scheme)
        org.junit.Assert.assertTrue(uri.path!!.startsWith("/cards/"))
        val image=ui.activity.contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it) }
        org.junit.Assert.assertEquals(1080,image.width)
        org.junit.Assert.assertEquals(1350,image.height)
    }
    @Test fun opensRecapAndDiscovery(){
        ui.activity.syncPrefs().edit().putBoolean("enabled",false).commit()
        val db=MusicDb.get(ui.activity)
        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO){
            db.library().save(listOf(Play(System.currentTimeMillis()/1000,"Banda","Som","Disco")))
        }
        ui.waitUntil(5000){ui.onAllNodesWithText("Retrospectiva").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Retrospectiva").performClick()
        ui.onNodeWithText("Ano").performClick()
        ui.waitUntil(5000){ui.onAllNodesWithText("Seu som em números").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Avançar").performScrollTo().performClick()
        ui.onNodeWithText("Artista mais ouvido").assertExists()
        ui.onNodeWithText("Compartilhar card").performScrollTo().performClick()
        ui.onNodeWithText("Computador · X 16:9").performClick()
        ui.waitUntil(10000){ui.onAllNodesWithText("PNG · 1920 × 1080 px").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("PNG · 1920 × 1080 px").assertExists()
        ui.onNodeWithText("Cancelar").performClick()
        ui.onNodeWithText("Fechar").performClick()
        ui.onNodeWithText("Descobrir").performClick()
        ui.onNodeWithText("Fora da sua biblioteca").assertExists()
        ui.waitUntil(10000){ui.onAllNodesWithText("Disco").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Disco").performScrollTo().performClick()
        ui.waitUntil(10000){ui.onAllNodesWithText("Primeira",substring=true).fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Álbum").assertExists()
        ui.onNodeWithText("Fechar").performClick()
    }

    @org.junit.After fun clean(){
        val db=MusicDb.get(ui.activity)
        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO){ db.clearAllTables() }
    }

    @Test fun insightsSwitchToSongs(){
        val db=MusicDb.get(ui.activity)
        val t=System.currentTimeMillis()/1000-120
        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO){
            db.library().save(listOf(Play(t,"Banda","Faixa nova",""),Play(t-10,"Outra","Faixa B","")))
        }
        ui.onNodeWithText("Análises").performClick()
        ui.waitUntil(5000){ ui.onAllNodesWithText("Seu período em resumo").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Diversidade de artistas · 100%").assertExists()
        ui.onNodeWithText("Músicas").performScrollTo().performClick()
        ui.onNodeWithText("Faixa nova").performScrollTo().performClick()
        ui.onNodeWithText("Fechar").assertExists()
    }

    @Test fun searchOpensSongAndArtist(){
        val db=MusicDb.get(ui.activity)
        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO){ db.library().save(listOf(Play(1700000000,"Banda Azul","Coração","Disco Azul"))) }
        ui.onNodeWithContentDescription("Pesquisar biblioteca").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("coracao")
        ui.waitUntil(5000){ ui.onAllNodesWithText("Coração").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Coração").performClick()
        ui.waitUntil(10000){ ui.onAllNodesWithText("Primeira",substring=true).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Primeira",substring=true).assertExists()
        ui.onNodeWithText("Banda Azul").performClick()
        ui.onNodeWithText("Escolher foto").assertExists()
        ui.onNodeWithText("No seu histórico").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Buscar biografia").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("‹ Voltar").performClick()
        ui.onNodeWithText("Coração").assertExists()
        ui.onNodeWithText("Fechar").performClick()
        ui.onNodeWithText("Rankings").assertIsDisplayed()
    }

    @Test fun playbackStaysVisible(){
        val track=LiveTrack(Play(123,"Banda","Teste","","com.spotify.music"),100000,20000)
        try {
            monitor.value=Monitor(track)
            ui.onNodeWithText("24 h").assertIsSelected()
            ui.onNodeWithText("7 d").performClick()
            ui.onNodeWithText("24 h").performClick()
            for(section in listOf("Início","Rankings","Análises","Histórico","Ajustes")){
                ui.onNodeWithText(section).performClick()
                if(section!="Ajustes") ui.onNodeWithText("24 h").assertIsSelected()
                ui.onNodeWithText("Meta",substring=true).assertIsDisplayed()
                ui.onNodeWithText("Tocando agora",substring=true).assertIsDisplayed()
                ui.onNodeWithText("Teste",substring=true).assertIsDisplayed()
            }
            ui.onNodeWithText("Registro automático").performScrollTo()
            ui.onNodeWithText("Tocando agora",substring=true).assertIsDisplayed()
            monitor.value=Monitor(track.copy(playing=false))
            ui.onNodeWithText("Em pausa",substring=true).assertIsDisplayed()
            ui.onNodeWithText("Meta",substring=true).assertIsDisplayed()
            monitor.value=Monitor(track.copy(registration=Registration.SAVED))
            ui.onNodeWithText("Scrobble registrado",substring=true).assertIsDisplayed()
        } finally { monitor.value=Monitor() }
    }
}
