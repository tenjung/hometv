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
    private boolean menuBenchmark, assertMenu, cursorBenchmark, cursorChecks;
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
        key(KeyEvent.KEYCODE_DPAD_CENTER,0,1);key(KeyEvent.KEYCODE_DPAD_CENTER,1,0);key(KeyEvent.KEYCODE_DPAD_RIGHT,1,0);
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
    @Override public void onCreate(Bundle args){super.onCreate(args);menuBenchmark=args!=null&&"true".equals(args.getString("menuBenchmark"));assertMenu=args!=null&&"true".equals(args.getString("assertMenu"));cursorBenchmark=args!=null&&"true".equals(args.getString("cursorBenchmark"));cursorChecks=args!=null&&"true".equals(args.getString("cursorChecks"));start();}
    @Override public void onStart(){Bundle out=new Bundle();try{
        Intent intent=new Intent(getTargetContext(),MainActivity.class);intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity=(MainActivity)startActivitySync(intent);web=(WebView)get("web");
        main(()->((android.os.Handler)get("ui")).removeCallbacks((Runnable)get("mediaWatch")));
        if(menuBenchmark){runMenuBenchmark(out);return;}
        if(cursorBenchmark){runCursorBenchmark(out);return;}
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
