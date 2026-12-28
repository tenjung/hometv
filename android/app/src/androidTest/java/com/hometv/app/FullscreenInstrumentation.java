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
    private boolean menuBenchmark, assertMenu;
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
    @Override public void onCreate(Bundle args){super.onCreate(args);menuBenchmark=args!=null&&"true".equals(args.getString("menuBenchmark"));assertMenu=args!=null&&"true".equals(args.getString("assertMenu"));start();}
    @Override public void onStart(){Bundle out=new Bundle();try{
        Intent intent=new Intent(getTargetContext(),MainActivity.class);intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity=(MainActivity)startActivitySync(intent);web=(WebView)get("web");
        main(()->((android.os.Handler)get("ui")).removeCallbacks((Runnable)get("mediaWatch")));
        if(menuBenchmark){runMenuBenchmark(out);return;}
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
