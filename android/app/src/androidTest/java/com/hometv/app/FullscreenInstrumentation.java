package com.hometv.app;

import android.app.Instrumentation;
import android.os.Bundle;
import android.content.Intent;
import android.view.*;
import android.webkit.WebView;
import java.lang.reflect.*;
import java.util.concurrent.*;

/** Runs against local silent-video fixtures; no production catalog or device preferences are changed. */
public class FullscreenInstrumentation extends Instrumentation {
    private boolean productionBookmarks, updateChecks, volumeChecks, bookmarkChecks, productionActions, navigationChecks, menuBenchmark, assertMenu, cursorBenchmark, cursorChecks, doubleConfirmChecks;
    MainActivity activity;
    android.content.SharedPreferences preferences;
    String previousHome;
    WebView web;
    StringBuilder results = new StringBuilder();
    Object get(String name) throws Exception {Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(activity);}
    void set(String name,Object value) throws Exception {Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);f.set(activity,value);}
    void invoke(String name,Class<?>[] types,Object...args) throws Exception {Method m=MainActivity.class.getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(activity,args);}
    interface Checked {void run() throws Exception;}
    void main(Checked task) throws Exception {final Exception[] error={null};runOnMainSync(()->{try{task.run();}catch(Exception e){error[0]=e;}});if(error[0]!=null)throw error[0];}
    void check(boolean ok,String label){if(!ok)throw new AssertionError(label);results.append("PASS ").append(label).append('\n');}
    String js(String script) throws Exception {CountDownLatch latch=new CountDownLatch(1);String[] result={null};main(()->web.evaluateJavascript(script,v->{result[0]=v;latch.countDown();}));if(!latch.await(5,TimeUnit.SECONDS))throw new AssertionError("JS timeout");return result[0];}
    void key(int code,int action,int repeat) throws Exception {main(()->activity.dispatchKeyEvent(new KeyEvent(0,android.os.SystemClock.uptimeMillis(),action,code,repeat)));}
    void press(int code) throws Exception {key(code,0,0);key(code,1,0);}
    void load(String path) throws Exception {main(()->web.loadUrl("http://127.0.0.1:8765/"+path));Thread.sleep(1800);main(()->web.requestFocus());}
    boolean flag(String name) throws Exception {return (Boolean)get(name);}
    void nav(int value) throws Exception {main(()->invoke("setNav",new Class[]{int.class},value));}
    void screenshot(String name) throws Exception {
        android.graphics.Bitmap image=getUiAutomation().takeScreenshot();
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(getTargetContext().getExternalFilesDir(null),name))){image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}
        image.recycle();
    }
    void runProductionActions(Bundle out) throws Exception {
        main(()->web.loadUrl("https://hometv-kappa.vercel.app/"));Thread.sleep(2000);
        for(int i=0;i<16&&!js("!!document.querySelector('#main-content .gtv-tile')").equals("true");i++)Thread.sleep(500);
        main(()->web.requestFocus());
        js("document.querySelector('[data-view=external]').click()");Thread.sleep(400);
        String id=js("document.querySelector('#main-content .gtv-tile').dataset.channelId");
        check(js("!!document.querySelector('.external-more')&&!document.querySelector('dialog[open]')").equals("true"),"production external cards expose more actions without an intermediate screen");
        press(KeyEvent.KEYCODE_DPAD_RIGHT);Thread.sleep(150);press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(300);
        check(js("!!document.querySelector('.external-actions')&&document.activeElement.hasAttribute('aria-pressed')").equals("true"),"production remote opens actions and focuses favorite");
        js("document.querySelector('[aria-controls=external-qr]').focus()");press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(650);
        check(js("!!document.querySelector('.external-qr img')").equals("true"),"production QR chunk loads and generates a code");
        check(js("(function(){var image=document.querySelector('.external-qr img').getBoundingClientRect(),dialog=document.querySelector('dialog[open]').getBoundingClientRect();return image.top>=dialog.top&&image.bottom<=dialog.bottom&&image.left>=dialog.left&&image.right<=dialog.right})()").equals("true"),"production QR fits inside the dialog");
        screenshot("external-actions-production.png");
        press(KeyEvent.KEYCODE_BACK);Thread.sleep(250);
        check(js("!document.querySelector('dialog[open]')&&document.activeElement.dataset.channelId==="+id).equals("true"),"production Back closes actions and restores the selected card");
        check(js("document.querySelector('#main-content h1').textContent==='외부 사이트'&&getComputedStyle(document.querySelector('.rail')).width==='84px'").equals("true"),"production catalog remains selected with the rail closed");
        out.putString("stream",results.toString());finish(-1,out);
    }
    void runNavigationChecks(Bundle out) throws Exception {
        preferences=(android.content.SharedPreferences)get("prefs");
        String homeKey="server_url";
        previousHome=preferences.getString(homeKey,null);
        preferences.edit().putString(homeKey,"http://127.0.0.1:8765/").commit();
        main(()->invoke("configureViewport",new Class[]{}));
        load("");
        js("localStorage.removeItem('hometv-favorites')");main(()->web.reload());Thread.sleep(1500);
        check(js("innerWidth<1280").equals("true"),"HomeTV retains its original viewport");
        js("document.querySelector('[data-view=external]').click()");Thread.sleep(400);
        check(js("document.querySelector('#main-content h1').textContent==='외부 사이트'").equals("true"),"external menu selected");
        check(js("getComputedStyle(document.querySelector('.rail')).width==='84px'").equals("true"),"entering catalog closes menu");
        check(js("!document.querySelector('dialog[open]')").equals("true"),"external catalog has no intermediate watch screen");
        press(KeyEvent.KEYCODE_DPAD_RIGHT);Thread.sleep(150);
        check(js("document.activeElement.classList.contains('external-more')").equals("true"),"Right from external card reaches its more button");
        press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(250);
        check(js("!!document.querySelector('.external-actions')&&location.hash==='#external-actions'").equals("true"),"more button opens compact actions without navigating");
        check(js("document.querySelectorAll('.external-alternatives button').length===1").equals("true"),"only distinct valid registered alternatives are offered");
        check(js("!document.querySelector('.external-qr')&&document.activeElement.hasAttribute('aria-pressed')").equals("true"),"actions focus favorite and defer QR generation");
        screenshot("external-actions.png");
        press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(100);
        check(js("document.querySelector('[aria-pressed=true]')?.textContent==='즐겨찾기 해제'&&JSON.parse(localStorage.getItem('hometv-favorites')).includes('fixture-external')").equals("true"),"favorite action updates label and persisted selection");
        press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(100);
        check(js("document.querySelector('[aria-pressed=false]')?.textContent==='즐겨찾기 추가'").equals("true"),"favorite action toggles back without leaving actions");
        js("document.querySelector('[aria-controls=external-qr]').focus()");press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(500);
        check(js("document.querySelector('.external-qr img')?.src.startsWith('data:image/png')").equals("true"),"QR is generated on request using the existing local encoder");
        check(js("(function(){var image=document.querySelector('.external-qr img').getBoundingClientRect(),dialog=document.querySelector('dialog[open]').getBoundingClientRect();return document.activeElement.id==='external-qr'&&image.top>=dialog.top&&image.bottom<=dialog.bottom&&image.left>=dialog.left&&image.right<=dialog.right})()").equals("true"),"entire QR code is visible and reachable by remote focus");
        screenshot("external-actions-qr.png");
        main(()->{android.view.ViewGroup.LayoutParams p=web.getLayoutParams();p.width=720;web.setLayoutParams(p);});Thread.sleep(300);
        js("document.querySelector('.external-qr').scrollIntoView({block:'nearest'})");Thread.sleep(100);
        check(js("(function(){var image=document.querySelector('.external-qr img').getBoundingClientRect(),dialog=document.querySelector('dialog[open]').getBoundingClientRect();return innerWidth<=600&&image.top>=dialog.top&&image.bottom<=dialog.bottom&&image.left>=dialog.left&&image.right<=dialog.right})()").equals("true"),"narrow viewport keeps the entire QR code visible");
        main(()->{android.view.ViewGroup.LayoutParams p=web.getLayoutParams();p.width=-1;web.setLayoutParams(p);});Thread.sleep(200);

        press(KeyEvent.KEYCODE_BACK);Thread.sleep(250);
        check(js("!document.querySelector('dialog[open]')&&document.activeElement.dataset.channelId==='fixture-external'").equals("true"),"one Back closes QR and actions and restores its card");
        js("document.querySelectorAll('.external-more')[1].focus()");press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(200);
        check(js("!document.querySelector('.external-alternatives')&&document.querySelectorAll('.external-action-list button').length===2").equals("true"),"cards without registered alternatives offer only favorite and QR");
        press(KeyEvent.KEYCODE_BACK);Thread.sleep(200);
        check(js("document.activeElement.dataset.channelId==='fixture-no-alternatives'").equals("true"),"closing actions returns to the matching card rather than the first card");
        js("document.querySelector('[data-channel-id=fixture-external]').focus()");
        press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(2200);
        check(js("location.href==='https://example.org/?hometv-return-test'").equals("true"),"one confirm opens external site directly");
        main(()->web.goBack());Thread.sleep(2200);
        check(js("document.querySelector('#main-content h1')?.textContent==='외부 사이트'&&!document.querySelector('dialog[open]')").equals("true"),"native Back from external site returns directly to external catalog");
        check(js("document.activeElement.dataset.channelId==='fixture-external'").equals("true"),"return restores selected external tile");
        main(()->web.reload());Thread.sleep(2000);
        check(js("document.querySelector('#main-content h1')?.textContent==='외부 사이트'").equals("true"),"reload preserves external menu selection");
        press(KeyEvent.KEYCODE_DPAD_RIGHT);press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(250);
        js("document.querySelector('.external-alternatives button').focus()");press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(1800);
        check(js("location.href==='https://example.org/?hometv-alternate-test'").equals("true"),"registered alternate opens its exact supplied URL");
        main(()->web.goBack());Thread.sleep(1800);
        check(js("!document.querySelector('dialog[open]')&&document.activeElement.dataset.channelId==='fixture-external'").equals("true"),"Back from alternate returns to original external card");
        js("document.querySelector('[data-view=external]').focus()");Thread.sleep(150);
        check(js("getComputedStyle(document.querySelector('.rail')).width==='250px'").equals("true"),"remote focus opens menu");
        press(KeyEvent.KEYCODE_DPAD_RIGHT);Thread.sleep(250);
        check(js("getComputedStyle(document.querySelector('.rail')).width==='84px'").equals("true"),"Right enters content and closes menu");
        js("document.querySelector('[data-view=favorites]').click()");Thread.sleep(250);
        check(js("!!document.activeElement.closest('#main-content')&&getComputedStyle(document.querySelector('.rail')).width==='84px'").equals("true"),"empty menu content receives focus and closes menu");
        main(()->web.loadUrl("http://localhost:8765/video.html"));Thread.sleep(2000);
        check(js("innerWidth>=1279&&innerWidth<=1281").equals("true"),"external TV page uses 1280 CSS pixel viewport");
        js("document.querySelector('meta[name=viewport]').content='width=device-width, initial-scale=1'");Thread.sleep(200);
        check(js("innerWidth>=1279&&innerWidth<=1281").equals("true"),"site viewport rewrites retain TV width");
        check(js("document.querySelector('video').readyState>=2").equals("true"),"video still loads with wider viewport");
        main(()->web.loadUrl("http://localhost:8765/iframe.html"));Thread.sleep(2000);
        check(js("document.querySelector('iframe').contentDocument.querySelector('meta[name=viewport]').content==='width=device-width'").equals("true"),"embedded player viewport is unchanged");
        load("");check(js("innerWidth<1280").equals("true"),"Back to HomeTV does not retain external page scale");
        if(previousHome==null)preferences.edit().remove(homeKey).commit();else preferences.edit().putString(homeKey,previousHome).commit();preferences=null;
        main(()->invoke("configureViewport",new Class[]{}));
        out.putString("stream",results.toString());finish(-1,out);
    }
    void runMenuBenchmark(Bundle out) throws Exception {
        preferences=(android.content.SharedPreferences)get("prefs");
        Field homeKey=MainActivity.class.getDeclaredField("KEY_HOME");homeKey.setAccessible(true);String key=(String)homeKey.get(null);
        previousHome=preferences.getString(key,null);preferences.edit().putString(key,"http://127.0.0.1:8765/").commit();
        load("");Thread.sleep(500);
        js("window.__menuStats={samples:[],mutations:0};new MutationObserver(function(records){window.__menuStats.mutations+=records.length}).observe(document.querySelector('#main-content'),{childList:true,subtree:true,attributes:true})");
        for(int i=0;i<12;i++){
            js("document.querySelector('[data-view=home]').click()");Thread.sleep(100);
            js("document.querySelector('#main-content .gtv-tile').focus()");Thread.sleep(80);
            js("window.__menuStats.mutations=0;window.__menuStart=performance.now();document.querySelector('[data-view=home]').focus();requestAnimationFrame(function(){requestAnimationFrame(function(){window.__menuStats.samples.push({ms:performance.now()-window.__menuStart,mutations:window.__menuStats.mutations})})})");
            Thread.sleep(90);
        }
        results.append("MENU_OPEN ").append(js("JSON.stringify(window.__menuStats.samples)")).append('\n');
        js("window.__menuStats.mutations=0;document.querySelector('[data-view=tv]').focus()");Thread.sleep(150);
        if(assertMenu){
            check(js("window.__menuStats.samples.every(function(s){return s.mutations===0})").equals("true"),"opening menu does not mutate channel catalog");
            check(js("window.__menuStats.mutations===0").equals("true"),"moving focus through menu does not mount channel lists");
            check(js("getComputedStyle(document.querySelector('.rail')).width==='250px'").equals("true"),"focused menu opens instantly with CSS");
        }
        results.append("FOCUS_ONLY ").append(js("JSON.stringify({mutations:window.__menuStats.mutations,title:document.querySelector('#main-content h1')?.textContent||'',cards:document.querySelectorAll('#main-content .gtv-tile').length})")).append('\n');
        press(KeyEvent.KEYCODE_DPAD_RIGHT);Thread.sleep(150);
        if(assertMenu)check(js("document.querySelector('#main-content h1').textContent==='TV'").equals("true"),"right key selects TV and enters its catalog");
        results.append("SELECT_TV ").append(js("JSON.stringify({title:document.querySelector('#main-content h1')?.textContent||'',cards:document.querySelectorAll('#main-content .gtv-tile').length})")).append('\n');
        if(previousHome==null)preferences.edit().remove(key).commit();else preferences.edit().putString(key,previousHome).commit();preferences=null;
        out.putString("stream",results.toString());finish(-1,out);
    }
    void runCursorBenchmark(Bundle out) throws Exception {
        load("video.html");nav(2);
        final java.util.List<Float> positions=new java.util.ArrayList<>();
        final java.util.List<Long> times=new java.util.ArrayList<>();final boolean[] running={true};
        final Choreographer.FrameCallback[] sample={null};
        main(()->{
            set("cx",web.getWidth()*.1f);set("cy",web.getHeight()*.5f);((View)get("cursor")).setAlpha(1f);
            invoke("placeCursor",new Class[]{});
            sample[0]=frame->{if(!running[0])return;try{positions.add((Float)get("cx"));times.add(frame);}catch(Exception e){throw new RuntimeException(e);}Choreographer.getInstance().postFrameCallback(sample[0]);};
            Choreographer.getInstance().postFrameCallback(sample[0]);
        });
        for(int i=0;i<10;i++){key(KeyEvent.KEYCODE_DPAD_RIGHT,0,i);Thread.sleep(50);}
        key(KeyEvent.KEYCODE_DPAD_RIGHT,1,0);
        float stopped=(Float)get("cx");Thread.sleep(120);
        check(stopped==(Float)get("cx"),"cursor stops on key release");
        main(()->{running[0]=false;Choreographer.getInstance().removeFrameCallback(sample[0]);});
        int changed=0;float maxJump=0;long maxGap=0;
        for(int i=1;i<positions.size();i++){float d=Math.abs(positions.get(i)-positions.get(i-1));if(d>.01f)changed++;maxJump=Math.max(maxJump,d);maxGap=Math.max(maxGap,times.get(i)-times.get(i-1));}
        float density=getTargetContext().getResources().getDisplayMetrics().density;
        results.append("CURSOR samples=").append(positions.size()).append(" changedFrames=").append(changed).append(" maxJumpDp=").append(maxJump/density).append(" maxFrameGapMs=").append(maxGap/1e6).append('\n');
        if(cursorChecks){
            check(changed>12,"frame updates continue between ten key-repeat events");
            check(maxJump/density<30,"per-frame cursor displacement is bounded");
            verifyCursorCancellation();
        }
        out.putString("stream",results.toString());finish(-1,out);
    }
    void verifyCursorCancellation() throws Exception {
        check(!(Boolean)get("cursorFramePosted"),"no cursor callback remains after release");
        float density=getTargetContext().getResources().getDisplayMetrics().density;
        main(()->{set("cx",web.getWidth()*.25f);set("cy",web.getHeight()*.5f);});
        float before=(Float)get("cx");
        main(()->{
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT));
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_RIGHT));
        });
        check(Math.abs(((Float)get("cx")-before)/density-4)<.01f,"short tap makes a precise four-dp nudge");
        float stopped=(Float)get("cx");Thread.sleep(80);
        check(stopped==(Float)get("cx")&&!(Boolean)get("cursorFramePosted"),"released tap remains idle without animation work");
        key(KeyEvent.KEYCODE_DPAD_RIGHT,0,0);Thread.sleep(90);
        key(KeyEvent.KEYCODE_DPAD_CENTER,0,0);stopped=(Float)get("cx");
        key(KeyEvent.KEYCODE_DPAD_RIGHT,0,3);Thread.sleep(80);
        check(stopped==(Float)get("cx")&&(Integer)get("confirmKey")==KeyEvent.KEYCODE_DPAD_CENTER,"confirm freezes position and stale direction repeats preserve the click");
        final float[] click={-1,-1};final int[] ups={0};
        main(()->web.setOnTouchListener((v,e)->{click[0]=e.getX();click[1]=e.getY();if(e.getAction()==MotionEvent.ACTION_UP)ups[0]++;return false;}));
        key(KeyEvent.KEYCODE_DPAD_CENTER,0,1);key(KeyEvent.KEYCODE_DPAD_CENTER,1,0);key(KeyEvent.KEYCODE_DPAD_RIGHT,1,0);Thread.sleep(ViewConfiguration.getDoubleTapTimeout()+120);
        check(ups[0]==1&&Math.abs(click[0]-stopped)<.01f,"confirm clicks the stopped cursor exactly once");
        main(()->web.setOnTouchListener(null));
        key(KeyEvent.KEYCODE_DPAD_RIGHT,0,0);Thread.sleep(70);nav(1);stopped=(Float)get("cx");Thread.sleep(70);
        check(stopped==(Float)get("cx")&&!(Boolean)get("cursorFramePosted"),"navigation-mode change stops cursor immediately");
        key(KeyEvent.KEYCODE_DPAD_RIGHT,1,0);nav(2);
        key(KeyEvent.KEYCODE_DPAD_RIGHT,0,0);Thread.sleep(70);
        main(()->activity.onWindowFocusChanged(false));stopped=(Float)get("cx");Thread.sleep(70);
        check(stopped==(Float)get("cx")&&!(Boolean)get("cursorFramePosted"),"window focus loss cancels movement");
        main(()->activity.onWindowFocusChanged(true));key(KeyEvent.KEYCODE_DPAD_RIGHT,0,2);Thread.sleep(70);
        check(stopped==(Float)get("cx")&&!(Boolean)get("cursorFramePosted"),"old repeats cannot resume movement after focus returns");
        key(KeyEvent.KEYCODE_DPAD_RIGHT,1,0);key(KeyEvent.KEYCODE_DPAD_RIGHT,0,0);Thread.sleep(70);
        main(()->invoke("onPause",new Class[]{}));stopped=(Float)get("cx");Thread.sleep(70);
        check(stopped==(Float)get("cx")&&!(Boolean)get("cursorFramePosted"),"app pause cancels movement");
        main(()->{invoke("onResume",new Class[]{});((android.os.Handler)get("ui")).removeCallbacks((Runnable)get("mediaWatch"));});
        key(KeyEvent.KEYCODE_DPAD_RIGHT,1,0);key(KeyEvent.KEYCODE_DPAD_LEFT,0,0);Thread.sleep(70);load("iframe.html");stopped=(Float)get("cx");
        key(KeyEvent.KEYCODE_DPAD_LEFT,0,2);Thread.sleep(70);
        check(stopped==(Float)get("cx")&&!(Boolean)get("cursorFramePosted"),"page navigation cancels movement and stale repeats");
        key(KeyEvent.KEYCODE_DPAD_LEFT,1,0);
    }
    void gesturePage() throws Exception {
        load("gesture.html");nav(2);
        main(()->{set("cx",web.getWidth()*.5f);set("cy",web.getHeight()*.35f);((View)get("cursor")).setAlpha(1f);});
    }
    void doubleConfirm() throws Exception {press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(60);press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(400);}
    void waitClick() throws Exception {Thread.sleep(ViewConfiguration.getDoubleTapTimeout()+130);}
    void canceledConfirmUp() throws Exception {main(()->activity.dispatchKeyEvent(KeyEvent.changeFlags(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_CENTER),KeyEvent.FLAG_CANCELED)));}
    void buttonCursor() throws Exception {
        org.json.JSONArray point=new org.json.JSONArray(js("(function(){var r=document.querySelector('button').getBoundingClientRect();return [(r.left+r.width/2)/innerWidth,(r.top+r.height/2)/innerHeight]})()"));
        main(()->{set("cx",(float)point.getDouble(0)*web.getWidth());set("cy",(float)point.getDouble(1)*web.getHeight());});
    }
    void runDoubleConfirmChecks(Bundle out) throws Exception {
        gesturePage();
        check(js("!video.paused").equals("true"),"gesture fixture starts playing");
        press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(60);
        check(js("clicks===0&&!video.paused").equals("true"),"first video tap waits without pausing playback");
        press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(400);
        check(flag("pseudoFs")&&js("clicks===0&&!video.paused").equals("true"),"double confirm expands video without either click reaching the player");
        doubleConfirm();
        check(flag("pseudoFs")&&js("clicks===2").equals("true"),"already-fullscreen double presses preserve ordinary player clicks");
        press(KeyEvent.KEYCODE_BACK);waitClick();
        check(!flag("pseudoFs")&&js("clicks===2").equals("true"),"back restores page without a delayed stray click");
        gesturePage();press(KeyEvent.KEYCODE_DPAD_CENTER);waitClick();
        check(!flag("pseudoFs")&&js("clicks===1&&video.paused").equals("true"),"single video tap still clicks exactly once");
        press(KeyEvent.KEYCODE_DPAD_CENTER);waitClick();
        check(!flag("pseudoFs")&&js("clicks===2&&!video.paused").equals("true"),"separated taps keep normal pause and play behavior");
        gesturePage();js("video.pause()");doubleConfirm();
        check(flag("pseudoFs")&&js("video.paused&&clicks===0").equals("true"),"paused video can also be expanded without changing playback");press(KeyEvent.KEYCODE_BACK);
        load("iframe.html");nav(2);main(()->{set("cx",web.getWidth()*.5f);set("cy",web.getHeight()*.4f);});doubleConfirm();
        check(flag("pseudoFs"),"double confirm expands cross-origin iframe");press(KeyEvent.KEYCODE_BACK);
        gesturePage();buttonCursor();press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(120);
        check(js("buttonClicks===1").equals("true")&&!flag("pseudoFs"),"ordinary button clicks do not wait for the double-tap timeout");
        press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(120);
        check(js("buttonClicks===2").equals("true")&&!flag("pseudoFs"),"repeated ordinary button clicks remain ordinary clicks");
        gesturePage();press(KeyEvent.KEYCODE_DPAD_CENTER);press(KeyEvent.KEYCODE_DPAD_RIGHT);waitClick();
        check(js("clicks===1").equals("true")&&!flag("pseudoFs"),"moving cursor commits the saved single tap once");
        gesturePage();key(KeyEvent.KEYCODE_DPAD_CENTER,0,0);for(int i=1;i<=4;i++)key(KeyEvent.KEYCODE_DPAD_CENTER,0,i);key(KeyEvent.KEYCODE_DPAD_CENTER,1,0);waitClick();
        check(js("clicks===1").equals("true")&&!flag("pseudoFs"),"held key repeats do not count as a double confirm");
        gesturePage();key(KeyEvent.KEYCODE_DPAD_CENTER,0,0);canceledConfirmUp();waitClick();
        check(js("clicks===0").equals("true")&&!flag("pseudoFs"),"canceled key release produces no click");
        gesturePage();press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(40);main(()->{((View)get("cursor")).setAlpha(0f);set("chromeAutoHidden",true);});press(KeyEvent.KEYCODE_DPAD_CENTER);waitClick();
        check(js("clicks===0").equals("true")&&!flag("pseudoFs"),"cursor reveal discards any earlier pending tap");
        gesturePage();main(()->{((View)get("cursor")).setAlpha(0f);set("chromeAutoHidden",true);});
        press(KeyEvent.KEYCODE_DPAD_CENTER);press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(60);
        check(!flag("pseudoFs")&&js("clicks===0").equals("true"),"hidden cursor reveal is not counted as the first tap");
        press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(400);
        check(flag("pseudoFs")&&js("clicks===0").equals("true"),"two actual taps after reveal expand the player");press(KeyEvent.KEYCODE_BACK);
        gesturePage();key(KeyEvent.KEYCODE_DPAD_CENTER,0,0);Thread.sleep(760);key(KeyEvent.KEYCODE_DPAD_CENTER,1,0);waitClick();
        check(flag("pseudoFs")&&js("clicks===0").equals("true"),"long-confirm fullscreen remains available without a click");press(KeyEvent.KEYCODE_BACK);
        gesturePage();press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(60);key(KeyEvent.KEYCODE_DPAD_CENTER,0,0);Thread.sleep(760);key(KeyEvent.KEYCODE_DPAD_CENTER,1,0);waitClick();
        check(flag("pseudoFs")&&js("clicks===0").equals("true"),"holding second tap uses long-confirm without leaking the first click");press(KeyEvent.KEYCODE_BACK);
        gesturePage();press(KeyEvent.KEYCODE_DPAD_CENTER);nav(1);nav(2);waitClick();
        check(js("clicks===0").equals("true"),"mode change discards pending video clicks");
        gesturePage();press(KeyEvent.KEYCODE_DPAD_CENTER);main(()->activity.onWindowFocusChanged(false));main(()->activity.onWindowFocusChanged(true));waitClick();
        check(js("clicks===0").equals("true"),"focus loss discards pending clicks even after focus returns");
        gesturePage();press(KeyEvent.KEYCODE_DPAD_CENTER);main(()->invoke("onPause",new Class[]{}));waitClick();
        main(()->{invoke("onResume",new Class[]{});((android.os.Handler)get("ui")).removeCallbacks((Runnable)get("mediaWatch"));});
        check(js("clicks===0").equals("true"),"app pause discards pending video clicks");
        gesturePage();press(KeyEvent.KEYCODE_DPAD_CENTER);load("gesture.html?next=1");waitClick();
        check(js("clicks===0").equals("true")&&!flag("pseudoFs"),"page navigation cancels pending click and probe callbacks");
        gesturePage();press(KeyEvent.KEYCODE_DPAD_CENTER);js("location.hash='next'");waitClick();
        check(js("clicks===0").equals("true"),"same-document navigation also invalidates pending clicks");
        gesturePage();press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(60);key(KeyEvent.KEYCODE_DPAD_CENTER,0,0);canceledConfirmUp();waitClick();
        check(js("clicks===0").equals("true")&&!flag("pseudoFs"),"canceled second tap does not produce delayed clicks");
        gesturePage();js((String)get("fsScript")+";var probe=__homeTvFs.probeAt;__homeTvFs.probeAt=function(){var until=performance.now()+180;while(performance.now()<until){}return probe.apply(this,arguments)}");doubleConfirm();
        check(flag("pseudoFs")&&js("clicks===0").equals("true"),"double tap remains correct when player probe is delayed");press(KeyEvent.KEYCODE_BACK);
        gesturePage();buttonCursor();js((String)get("fsScript")+";var probe=__homeTvFs.probeAt;__homeTvFs.probeAt=function(){var until=performance.now()+180;while(performance.now()<until){}return probe.apply(this,arguments)}");doubleConfirm();
        check(js("buttonClicks===2").equals("true")&&!flag("pseudoFs"),"delayed non-player probe preserves both ordinary clicks");
        gesturePage();js((String)get("fsScript")+";var onAt=__homeTvFs.onAt;__homeTvFs.onAt=function(){var r=onAt.apply(this,arguments);var until=performance.now()+180;while(performance.now()<until){}return r}");
        press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(60);press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(40);main(()->invoke("onPause",new Class[]{}));Thread.sleep(250);
        main(()->{invoke("onResume",new Class[]{});((android.os.Handler)get("ui")).removeCallbacks((Runnable)get("mediaWatch"));});Thread.sleep(250);
        check(!flag("pseudoFs")&&js("!__homeTvFs.active()&&clicks===0").equals("true"),"canceled async expansion rolls back only its own player");
        out.putString("stream",results.toString());finish(-1,out);
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);productionBookmarks=args!=null&&"true".equals(args.getString("productionBookmarks"));updateChecks=args!=null&&"true".equals(args.getString("updateChecks"));volumeChecks=args!=null&&"true".equals(args.getString("volumeChecks"));bookmarkChecks=args!=null&&"true".equals(args.getString("bookmarkChecks"));productionActions=args!=null&&"true".equals(args.getString("productionActions"));navigationChecks=args!=null&&"true".equals(args.getString("navigationChecks"));menuBenchmark=args!=null&&"true".equals(args.getString("menuBenchmark"));assertMenu=args!=null&&"true".equals(args.getString("assertMenu"));cursorBenchmark=args!=null&&"true".equals(args.getString("cursorBenchmark"));cursorChecks=args!=null&&"true".equals(args.getString("cursorChecks"));doubleConfirmChecks=args!=null&&"true".equals(args.getString("doubleConfirmChecks"));start();}
    @Override public void onStart(){Bundle out=new Bundle();try{
        Intent intent=new Intent(getTargetContext(),MainActivity.class);intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity=(MainActivity)startActivitySync(intent);web=(WebView)get("web");
        main(()->((android.os.Handler)get("ui")).removeCallbacks((Runnable)get("mediaWatch")));
        if(productionBookmarks){NativeBookmarkChecks.production(this,out);return;}
        if(updateChecks){UpdateChecks.run(this,out);return;}
        if(volumeChecks){VolumeScrollChecks.run(this,out);return;}
        if(bookmarkChecks){NativeBookmarkChecks.run(this,out);return;}
        if(productionActions){runProductionActions(out);return;}
        if(navigationChecks){runNavigationChecks(out);return;}
        if(menuBenchmark){runMenuBenchmark(out);return;}
        if(cursorBenchmark){runCursorBenchmark(out);return;}
        if(doubleConfirmChecks){runDoubleConfirmChecks(out);return;}
        load("video.html");
        check(js("document.querySelector('video').readyState>=2").equals("true"),"silent video loaded");
        nav(0);
        main(()->{((java.util.Set<String>)get("mediaFrames")).add("silent-fixture");set("playingTicks",1);invoke("checkMedia",new Class[]{});});Thread.sleep(600);
        check(flag("pseudoFs")&&(Integer)get("nav")==2,"automatic expansion defaults to cursor from OFF");
        press(KeyEvent.KEYCODE_BACK);check(!flag("pseudoFs")&&(Integer)get("nav")==0,"back restores OFF mode");
        nav(1);press(KeyEvent.KEYCODE_DPAD_DOWN);Thread.sleep(150);main(()->{set("cx",(float)web.getWidth()/2);set("cy",(float)web.getHeight()/2);});
        key(KeyEvent.KEYCODE_DPAD_CENTER,0,0);Thread.sleep(800);key(KeyEvent.KEYCODE_DPAD_CENTER,1,0);Thread.sleep(400);
        check(flag("pseudoFs")&&(Integer)get("nav")==2,"650ms OK expands playing video from focus mode");
        // Native fullscreen is entered by a genuine touchscreen gesture, as required by WebView.
        js("document.querySelector('video').onclick=function(){this.requestFullscreen()}");
        press(KeyEvent.KEYCODE_DPAD_CENTER);Thread.sleep(700);
        check(get("customView")!=null&&flag("externalCustom"),"site native fullscreen nested inside automatic expansion");
        View cursor=(View)get("cursor"),root=(View)get("root");
        check(cursor.getParent()==root&&(Integer)get("nav")==2,"cursor overlays native fullscreen view");
        final float[] hit={-1,-1};main(()->{
            View original=(View)get("customView");android.widget.FrameLayout parent=(android.widget.FrameLayout)get("root");
            parent.removeView(original);
            android.widget.FrameLayout probe=new android.widget.FrameLayout(activity){
                @Override public boolean dispatchTouchEvent(MotionEvent event){hit[0]=event.getX();hit[1]=event.getY();return super.dispatchTouchEvent(event);}
            };
            probe.addView(original,new android.widget.FrameLayout.LayoutParams(-1,-1));parent.addView(probe,new android.widget.FrameLayout.LayoutParams(-1,-1));
            set("customView",probe);cursor.bringToFront();
        });Thread.sleep(150);
        main(()->{set("cx",120f);set("cy",140f);cursor.setAlpha(1f);});
        press(KeyEvent.KEYCODE_DPAD_CENTER);
        check(hit[0]==120f&&hit[1]==140f,"click coordinates reach displayed custom view");
        main(()->{cursor.setAlpha(0f);set("swallowUp",-1);});hit[0]=-1;
        key(KeyEvent.KEYCODE_DPAD_CENTER,0,0);key(KeyEvent.KEYCODE_DPAD_CENTER,0,1);key(KeyEvent.KEYCODE_DPAD_CENTER,1,0);
        check(cursor.getAlpha()==1f&&hit[0]==-1,"hidden cursor wake consumes repeats and key release");
        main(()->{set("cx",0f);set("cy",0f);});press(KeyEvent.KEYCODE_DPAD_UP);
        check(!((View)get("toolbar")).hasFocus(),"fullscreen edge cannot focus hidden toolbar");
        main(()->{set("lastKeyAt",0L);invoke("checkMedia",new Class[]{});});
        check(cursor.getAlpha()==0f,"native fullscreen cursor hides after inactivity");
        float oldX=(Float)get("cx");press(KeyEvent.KEYCODE_DPAD_RIGHT);
        check(cursor.getAlpha()==1f&&(Float)get("cx")==oldX,"first hidden direction only reveals cursor");
        press(KeyEvent.KEYCODE_BACK);check(get("customView")==null&&flag("pseudoFs")&&(Integer)get("nav")==2,"nested back restores automatic cursor layer");
        press(KeyEvent.KEYCODE_BACK);check(!flag("pseudoFs")&&(Integer)get("nav")==1,"second back restores focus mode");
        load("iframe.html");nav(2);main(()->{set("cx",(float)web.getWidth()/2);set("cy",(float)web.getHeight()/2);});
        key(KeyEvent.KEYCODE_DPAD_CENTER,0,0);Thread.sleep(800);key(KeyEvent.KEYCODE_DPAD_CENTER,1,0);Thread.sleep(400);
        check(flag("pseudoFs"),"long OK expands iframe without document access");press(KeyEvent.KEYCODE_BACK);
        key(KeyEvent.KEYCODE_DPAD_CENTER,0,0);load("video.html");key(KeyEvent.KEYCODE_DPAD_CENTER,1,0);
        check((Integer)get("confirmKey")==-1&&!flag("touchActive"),"navigation cancels pending confirm and touch");
        load("video.html");nav(0);
        js("document.querySelector('video').onclick=function(){this.requestFullscreen()}");
        // A normal touchscreen gesture opens the site's fullscreen without pseudo expansion.
        main(()->{set("cx",(float)web.getWidth()/2);set("cy",(float)web.getHeight()/2);invoke("touch",new Class[]{int.class},MotionEvent.ACTION_DOWN);invoke("touch",new Class[]{int.class},MotionEvent.ACTION_UP);});Thread.sleep(500);
        check(get("customView")!=null&&(Integer)get("nav")==2,"direct site fullscreen defaults to cursor from OFF");
        press(KeyEvent.KEYCODE_BACK);check((Integer)get("nav")==0,"direct site fullscreen restores OFF");
        nav(2);key(KeyEvent.KEYCODE_DPAD_CENTER,0,0);
        main(()->invoke("onPause",new Class[]{}));Thread.sleep(750);key(KeyEvent.KEYCODE_DPAD_CENTER,1,0);
        check((Integer)get("confirmKey")==-1&&!flag("touchActive")&&!flag("pseudoFs"),"pause cancels long press and touch release");
        main(()->invoke("onResume",new Class[]{}));
        // Run the actual built HomeTV player against a local silent channel.
        preferences=(android.content.SharedPreferences)get("prefs");
        Field homeKey=MainActivity.class.getDeclaredField("KEY_HOME");homeKey.setAccessible(true);String key=(String)homeKey.get(null);
        previousHome=preferences.getString(key,null);
        preferences.edit().putString(key,"http://127.0.0.1:8765/").commit();
        load("");
        js("document.querySelector('[data-channel-id=fixture-video]').click()");Thread.sleep(800);
        check(js("!!document.querySelector('video')").equals("true")&&(Integer)get("nav")==0,"HomeTV actual player retains web remote mapping");
        press(KeyEvent.KEYCODE_MEDIA_PAUSE);Thread.sleep(150);
        check(js("document.querySelector('video').paused").equals("true"),"HomeTV media pause reaches web player");
        press(KeyEvent.KEYCODE_MEDIA_PLAY);Thread.sleep(150);
        check(js("!document.querySelector('video').paused").equals("true"),"HomeTV media play reaches web player");
        if(previousHome==null)preferences.edit().remove(key).commit();else preferences.edit().putString(key,previousHome).commit();
        preferences=null;
        out.putString("stream",results.toString());finish(-1,out);
    }catch(Throwable e){
        if(preferences!=null){try{Field homeKey=MainActivity.class.getDeclaredField("KEY_HOME");homeKey.setAccessible(true);String key=(String)homeKey.get(null);if(previousHome==null)preferences.edit().remove(key).commit();else preferences.edit().putString(key,previousHome).commit();}catch(Exception ignored){}}
        out.putString("stream",results+"FAIL "+e+"\n");finish(0,out);}}
}
