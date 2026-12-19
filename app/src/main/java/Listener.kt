package io.github.fractalxg.music

import android.content.ComponentName
import android.media.MediaMetadata as Meta
import android.media.session.*
import android.os.*
import android.service.notification.NotificationListenerService
import java.util.concurrent.Executors

class Listener:NotificationListenerService(){
    private val handler=Handler(Looper.getMainLooper())
    private val writer=Executors.newSingleThreadExecutor()
    private val sessions by lazy { getSystemService(MediaSessionManager::class.java) }
    private var current:Play?=null
    private var heard=0L
    private var last=0L
    private var position=-1L
    private var saved=false

    override fun onListenerConnected(){
        handler.removeCallbacksAndMessages(null)
        tick()
    }
    override fun onListenerDisconnected(){ handler.removeCallbacksAndMessages(null) }
    override fun onDestroy(){ onListenerDisconnected(); writer.shutdown(); super.onDestroy() }
    private fun tick(){
        handler.postDelayed({tick()},2000)
        val prefs=getSharedPreferences("players",0)
        val active=runCatching { sessions.getActiveSessions(ComponentName(this,Listener::class.java)) }
            .getOrNull().orEmpty()
        val player=active.firstOrNull { prefs.getBoolean(it.packageName,false) &&
            it.playbackState?.state==PlaybackState.STATE_PLAYING }
        if(player==null){last=0;return}
        val meta=player.metadata ?: return
        val artist=meta.getString(Meta.METADATA_KEY_ARTIST) ?: return
        val title=meta.getString(Meta.METADATA_KEY_TITLE) ?: return
        val album=meta.getString(Meta.METADATA_KEY_ALBUM).orEmpty()
        val duration=meta.getLong(Meta.METADATA_KEY_DURATION)
        if(duration<=30000 || title.isBlank() || artist.isBlank()) return
        val state=player.playbackState ?: return
        val now=SystemClock.elapsedRealtime()
        val pos=if(state.position<0 || state.lastPositionUpdateTime<=0) -1L else
            state.position+((now-state.lastPositionUpdateTime)*state.playbackSpeed).toLong()
        val row=Play(System.currentTimeMillis()/1000,artist,title,album,player.packageName)
        if(current?.copy(time=row.time)!=row || (position>=duration-5000 && pos in 0L..4000L)){
            current=row
            heard=0
            saved=false
        } else if(last>0) heard+=(now-last).coerceIn(0L,3000L)
        last=now
        position=pos
        if(!saved && heard>=minOf(240000L,duration/2)){
            val play=current ?: return
            saved=true
            writer.execute { MusicDb.get(this).library().save(listOf(play)) }
        }
    }
}
