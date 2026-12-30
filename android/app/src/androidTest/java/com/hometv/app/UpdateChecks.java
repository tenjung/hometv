package com.hometv.app;

import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;

/** Uses the installed 1.15 app's own updater, not a simulated release response. */
final class UpdateChecks {
    static String text(AccessibilityNodeInfo node) {
        if(node==null)return "";
        StringBuilder s=new StringBuilder();
        if(node.getText()!=null)s.append(node.getText()).append('\n');
        for(int i=0;i<node.getChildCount();i++)s.append(text(node.getChild(i)));
        return s.toString();
    }
    static void run(FullscreenInstrumentation t, Bundle out) throws Exception {
        t.main(()->{Object updater=t.get("updater");java.lang.reflect.Method check=updater.getClass().getDeclaredMethod("check",boolean.class);check.setAccessible(true);check.invoke(updater,true);});
        boolean offered=false;
        for(int i=0;i<60;i++){
            String screen=text(t.getUiAutomation().getRootInActiveWindow());
            if(screen.contains("현재 1.15")&&screen.contains("새 버전 1.16")&&screen.contains("업데이트")){offered=true;break;}
            Thread.sleep(500);
        }
        t.check(offered,"installed 1.15 app offers the published 1.16 update");
        out.putString("stream",t.results.toString());t.finish(-1,out);
    }
}
