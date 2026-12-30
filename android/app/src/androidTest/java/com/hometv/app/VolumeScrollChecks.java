package com.hometv.app;

import android.os.Bundle;
import android.view.KeyEvent;
import android.media.AudioManager;
import android.content.Context;
import java.lang.reflect.Method;

final class VolumeScrollChecks {
    static boolean route(FullscreenInstrumentation t, int action, int repeat) throws Exception {
        boolean[] result={false};
        t.main(()->{
            Method m=MainActivity.class.getDeclaredMethod("handleVolumeScroll",KeyEvent.class);m.setAccessible(true);
            result[0]=(Boolean)m.invoke(t.activity,new KeyEvent(0,android.os.SystemClock.uptimeMillis(),action,KeyEvent.KEYCODE_VOLUME_DOWN,repeat));
        });
        return result[0];
    }
    static void playback(FullscreenInstrumentation t, boolean expected) throws Exception {
        for(int i=0;i<50;i++){
            boolean[] active={false};t.main(()->active[0]=!((java.util.Set<?>)t.get("playbackFrames")).isEmpty());
            if(active[0]==expected)return;Thread.sleep(100);
        }
        throw new AssertionError("playback did not become "+expected);
    }
    static void run(FullscreenInstrumentation t, Bundle out) throws Exception {
        t.load("volume.html");t.nav(2);
        NativeBookmarkChecks.waitFor(t,"!!document.querySelector('video')&&document.querySelector('video').readyState>=2");
        t.main(()->{t.web.requestFocus();t.set("cx",t.web.getWidth()/2f);t.set("cy",t.web.getHeight()/2f);});
        Thread.sleep(150);
        AudioManager audio=(AudioManager)t.activity.getSystemService(Context.AUDIO_SERVICE);
        int volume=audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        t.press(KeyEvent.KEYCODE_VOLUME_DOWN);
        NativeBookmarkChecks.waitFor(t,"scrollY>0");
        double first=Double.parseDouble(t.js("scrollY"));
        t.check(true,"volume down scrolls external page without video playback");
        t.press(KeyEvent.KEYCODE_VOLUME_UP);Thread.sleep(150);
        t.check(Double.parseDouble(t.js("scrollY"))<first,"volume up scrolls page upward");
        t.js("document.getElementById('nested').style.display='block'");Thread.sleep(100);
        t.press(KeyEvent.KEYCODE_VOLUME_DOWN);
        NativeBookmarkChecks.waitFor(t,"document.getElementById('nested').scrollTop>0");
        t.check(true,"volume wheel scrolls the nested region underneath the unchanged cursor");
        t.js("document.getElementById('nested').style.display='none';scrollTo(0,0)");Thread.sleep(150);
        t.key(KeyEvent.KEYCODE_VOLUME_DOWN,KeyEvent.ACTION_DOWN,0);
        t.key(KeyEvent.KEYCODE_VOLUME_DOWN,KeyEvent.ACTION_DOWN,1);Thread.sleep(100);
        t.check(Double.parseDouble(t.js("scrollY"))>0,"held volume repeats continue scrolling");
        t.js("document.querySelector('video').play()");playback(t,true);
        double before=Double.parseDouble(t.js("scrollY"));
        t.key(KeyEvent.KEYCODE_VOLUME_DOWN,KeyEvent.ACTION_DOWN,2);Thread.sleep(150);
        t.check(Double.parseDouble(t.js("scrollY"))==before,"playback beginning during a held key stops scrolling");
        t.key(KeyEvent.KEYCODE_VOLUME_DOWN,KeyEvent.ACTION_UP,0);
        t.check(!route(t,KeyEvent.ACTION_DOWN,0)&&!route(t,KeyEvent.ACTION_UP,0),"muted playing video passes the next press to normal volume control");
        t.check(audio.getStreamVolume(AudioManager.STREAM_MUSIC)==volume,"scroll key down, repeats and key up leave system volume unchanged");
        t.js("document.querySelector('video').pause()");playback(t,false);
        t.press(KeyEvent.KEYCODE_VOLUME_DOWN);
        NativeBookmarkChecks.waitFor(t,"scrollY>"+before);
        t.check(true,"pausing video restores volume-key scrolling");
        t.js("var frame=document.createElement('iframe');frame.id='video-frame';frame.src='http://localhost:8765/video.html';document.body.appendChild(frame)");
        playback(t,true);
        t.check(!route(t,KeyEvent.ACTION_DOWN,0)&&!route(t,KeyEvent.ACTION_UP,0),"cross-origin iframe playback also selects normal volume control");
        t.js("document.getElementById('video-frame').remove()");playback(t,false);
        t.check(true,"removing an iframe clears its playback state");
        t.main(()->t.set("pageEditing",true));
        t.check(!route(t,KeyEvent.ACTION_DOWN,0),"typing leaves volume keys unchanged");
        t.main(()->t.set("pageEditing",false));t.nav(0);
        t.check(!route(t,KeyEvent.ACTION_DOWN,0),"cursor OFF leaves volume keys unchanged");
        t.nav(2);t.main(()->t.web.requestFocus());
        route(t,KeyEvent.ACTION_DOWN,0);
        t.main(()->t.invoke("cancelRemoteInput",new Class[]{}));
        before=Double.parseDouble(t.js("scrollY"));route(t,KeyEvent.ACTION_DOWN,1);Thread.sleep(100);
        t.check(Double.parseDouble(t.js("scrollY"))==before&&route(t,KeyEvent.ACTION_UP,0),"canceled hold stops repeats while consuming its matching release");
        out.putString("stream",t.results.toString());t.finish(-1,out);
    }
}
