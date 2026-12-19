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
