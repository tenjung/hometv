package com.hometv.app;

import android.os.Bundle;
import android.net.Uri;
import android.content.SharedPreferences;

/** Local WebView round trip, including the origin boundary and legacy device data. */
final class NativeBookmarkChecks {
    static void production(FullscreenInstrumentation t, Bundle out) throws Exception {
        SharedPreferences prefs=(SharedPreferences)t.get("prefs");
        String home=prefs.getString("server_url",null),saved=prefs.getString("bookmarks",null);
        try {
            prefs.edit().putString("server_url","https://hometv-kappa.vercel.app/")
                .putString("bookmarks","[{\"title\":\"Release bookmark check\",\"url\":\"https://example.org/?hometv-1.16-check\"}]").commit();
            t.main(()->{t.invoke("configureBookmarkBridge",new Class[]{});t.web.loadUrl("https://hometv-kappa.vercel.app/");});
            Thread.sleep(1500);
            waitFor(t,"!!document.querySelector('[data-channel-id^=\"bookmark:\"]')");
            t.check(true,"production home displays a native saved page");
            t.js("document.querySelector('[data-view=favorites]').click()");
            waitFor(t,"document.querySelector('#main-content h1')?.textContent==='즐겨찾기'");
            t.check(t.js("document.querySelector('#main-content')?.textContent.includes('Release bookmark check')").equals("true"),"production Favorites includes native page title");
            t.js("document.querySelector('#main-content .gtv-external-card:has([data-channel-id^=\"bookmark:\"]) .external-more').click()");
            waitFor(t,"!!document.querySelector('.external-actions [aria-pressed=true]')");
            t.js("document.querySelector('.external-actions [aria-pressed=true]').click()");
            waitFor(t,"!document.querySelector('[data-channel-id^=\"bookmark:\"]')");
            t.check(new org.json.JSONArray(prefs.getString("bookmarks","[]")).length()==0,"production favorite removal updates native storage");
        } finally {
            SharedPreferences.Editor editor=prefs.edit();
            if(home==null)editor.remove("server_url");else editor.putString("server_url",home);
            if(saved==null)editor.remove("bookmarks");else editor.putString("bookmarks",saved);
            editor.commit();t.main(()->t.invoke("configureBookmarkBridge",new Class[]{}));
        }
        out.putString("stream",t.results.toString());t.finish(-1,out);
    }
    static void waitFor(FullscreenInstrumentation t, String expression) throws Exception {
        for (int i=0;i<60;i++) {
            if ("true".equals(t.js(expression))) return;
            Thread.sleep(100);
        }
        throw new AssertionError("Timed out: " + expression);
    }

    static void run(FullscreenInstrumentation t, Bundle out) throws Exception {
        SharedPreferences prefs=(SharedPreferences)t.get("prefs");
        String home=prefs.getString("server_url",null), saved=prefs.getString("bookmarks",null);
        String url1="http://localhost:8765/video.html?episode=1#player";
        String url2="http://localhost:8765/video.html?episode=2#player";
        try {
            prefs.edit().putString("server_url","http://127.0.0.1:8765/")
                    .putString("bookmarks","[{\"title\":\"Legacy page\",\"url\":\""+url1+"\"}]").commit();
            t.main(()->{t.invoke("configureBookmarkBridge",new Class[]{});t.web.loadUrl("http://127.0.0.1:8765/");});
            waitFor(t,"!!document.querySelector('[data-channel-id^=\"bookmark:\"]')");
            t.check(t.js("document.querySelector('.gtv-row')?.textContent.includes('Legacy page')").equals("true"),"existing native bookmark appears on home continue row");
            t.js("document.querySelector('[data-view=favorites]').click()");
            waitFor(t,"document.querySelector('#main-content h1')?.textContent==='즐겨찾기'");
            t.check(t.js("document.querySelector('#main-content .gtv-tile')?.textContent.includes('Legacy page')").equals("true"),"legacy bookmark appears in Favorites without channel registration");
            t.js("document.querySelector('#main-content .gtv-tile').click()");
            waitFor(t,"location.href==='"+url1+"'&&document.readyState==='complete'");
            t.check(t.js("typeof HomeTVBookmarks==='undefined'").equals("true"),"external page cannot access native bookmark bridge");
            t.main(()->t.web.loadUrl(url2));
            waitFor(t,"location.href==='"+url2+"'&&document.readyState==='complete'");
            t.main(()->t.invoke("addBookmark",new Class[]{}));
            t.check(prefs.getString("bookmarks","").contains("episode=2#player"),"toolbar addition preserves exact episode URL");
            t.main(()->t.web.loadUrl("http://127.0.0.1:8765/"));
            waitFor(t,"document.querySelectorAll('[data-channel-id^=\"bookmark:\"]').length>=2");
            t.js("document.querySelector('[data-view=favorites]').click()");
            waitFor(t,"document.querySelectorAll('#main-content .gtv-tile[data-channel-id^=\"bookmark:\"]').length===2");
            t.check(true,"new toolbar bookmark joins existing bookmark in home Favorites");
            t.js("document.querySelector('#main-content .external-more').click()");
            waitFor(t,"!!document.querySelector('.external-actions [aria-pressed=true]')");
            t.js("document.querySelector('.external-actions [aria-pressed=true]').click()");
            waitFor(t,"document.querySelectorAll('#main-content .gtv-tile[data-channel-id^=\"bookmark:\"]').length===1");
            t.check(new org.json.JSONArray(prefs.getString("bookmarks","[]")).length()==1,"home favorite removal also removes native toolbar bookmark");
            t.main(()->t.web.reload());
            waitFor(t,"document.querySelectorAll('#main-content .gtv-tile[data-channel-id^=\"bookmark:\"]').length===1");
            t.check(true,"reload retains removal without resurrecting native bookmark");
            t.js("window.frameReply=false;var f=document.createElement('iframe');f.src='/video.html';f.onload=function(){f.contentWindow.HomeTVBookmarks.onmessage=function(){parent.frameReply=true};f.contentWindow.HomeTVBookmarks.postMessage(JSON.stringify({type:'remove',url:'"+url1+"'}));};document.body.appendChild(f)");
            Thread.sleep(600);
            t.check(t.js("frameReply===false").equals("true")&&new org.json.JSONArray(prefs.getString("bookmarks","[]")).length()==1,"same-origin child frames cannot read or remove native bookmarks");
        } finally {
            SharedPreferences.Editor editor=prefs.edit();
            if(home==null)editor.remove("server_url");else editor.putString("server_url",home);
            if(saved==null)editor.remove("bookmarks");else editor.putString("bookmarks",saved);
            editor.commit();
            t.main(()->t.invoke("configureBookmarkBridge",new Class[]{}));
        }
        out.putString("stream",t.results.toString());t.finish(-1,out);
    }
}
