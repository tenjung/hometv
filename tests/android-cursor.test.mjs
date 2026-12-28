import {test,before,after} from 'node:test';
import assert from 'node:assert/strict';
import {mkdtempSync,writeFileSync,rmSync,existsSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {execFileSync} from 'node:child_process';
const jdk=process.env.JAVA_HOME||'/Applications/Android Studio.app/Contents/jbr/Contents/Home';
const available=existsSync(join(jdk,'bin/javac'));
let dir;
before(()=>{
 if(!available)return;
 dir=mkdtempSync(join(tmpdir(),'hometv-cursor-'));
 writeFileSync(join(dir,'CursorHarness.java'),`package com.hometv.app;
public class CursorHarness {
 static void ok(boolean value){if(!value)throw new AssertionError();}
 static CursorMotion moving(int direction){CursorMotion m=new CursorMotion();m.keyDown(direction,false,0);return m;}
 static float run(int repeatEveryMs,int fps,boolean diagonal){
  CursorMotion m=moving(CursorMotion.RIGHT);if(diagonal)m.keyDown(CursorMotion.DOWN,false,0);
  float x=0,y=0;long lastRepeat=0;
  for(int i=0;i<=fps;i++){long ns=Math.round(i*1e9/fps),ms=ns/1000000;
   if(ms-lastRepeat>=repeatEveryMs){m.keyDown(CursorMotion.RIGHT,true,ms);if(diagonal)m.keyDown(CursorMotion.DOWN,true,ms);lastRepeat=ms;}
   m.advance(ns,ms,1000);x+=m.deltaX();y+=m.deltaY();
  }return (float)Math.hypot(x,y);
 }
 public static void main(String[] args){
  switch(args[0]){
   case "repeat":ok(Math.abs(run(50,60,false)-run(100,60,false))<.001f);break;
   case "refresh":ok(Math.abs(run(50,60,false)/run(50,120,false)-1)<.02f);break;
   case "continuous":{CursorMotion m=moving(CursorMotion.RIGHT);int changed=0;for(int i=0;i<25;i++){m.advance(i*16000000L,i*16,1000);if(m.deltaX()>0)changed++;}ok(changed==24);break;}
   case "release":{CursorMotion m=moving(CursorMotion.RIGHT);m.keyUp(CursorMotion.RIGHT,10);ok(!m.isMoving());ok(!m.advance(20000000,20,1000));ok(m.deltaX()==0);ok(!m.keyDown(CursorMotion.RIGHT,true,30));ok(!m.isMoving());break;}
   case "diagonal":ok(Math.abs(run(50,60,true)/run(50,60,false)-1)<.001f);break;
   case "stall":{CursorMotion m=moving(CursorMotion.RIGHT);m.advance(0,0,1000);m.keyDown(CursorMotion.RIGHT,true,1000);m.advance(1000000000L,1000,1000);ok(m.deltaX()>0&&m.deltaX()<=28.801f);break;}
   case "timeout":{CursorMotion m=moving(CursorMotion.RIGHT);m.advance(0,0,1000);ok(!m.advance(2000000000L,2000,1000));ok(!m.isMoving());ok(!m.keyDown(CursorMotion.RIGHT,true,2100));break;}
   case "opposite":{CursorMotion m=moving(CursorMotion.RIGHT);m.keyDown(CursorMotion.LEFT,false,10);ok(!m.isMoving());m.keyUp(CursorMotion.LEFT,20);ok(m.isMoving()&&m.horizontal()==1);m.stop();ok(!m.isMoving()&&!m.isHeld(CursorMotion.RIGHT));break;}
   case "idle-opposite":{CursorMotion m=moving(CursorMotion.RIGHT);m.keyDown(CursorMotion.LEFT,false,10);m.expire(2000,1000);ok(!m.isHeld(CursorMotion.LEFT)&&!m.isHeld(CursorMotion.RIGHT));ok(!m.keyDown(CursorMotion.RIGHT,true,2000));ok(m.keyDown(CursorMotion.RIGHT,false,2010));ok(m.horizontal()==1);break;}
   case "accelerate":{CursorMotion m=moving(CursorMotion.RIGHT);m.advance(0,0,1000);m.advance(16000000L,16,1000);float start=m.deltaX();for(int i=2;i<50;i++)m.advance(i*16000000L,i*16,1000);ok(m.deltaX()>4*start&&m.deltaX()<=14.401f);break;}
   default:throw new AssertionError("unknown case");
  }
  System.out.println("ok");
 }
}`);
 execFileSync(join(jdk,'bin/javac'),['-d',dir,new URL('../android/app/src/main/java/com/hometv/app/CursorMotion.java',import.meta.url).pathname,join(dir,'CursorHarness.java')]);
});
after(()=>{if(dir)rmSync(dir,{recursive:true,force:true});});
for(const [name,label] of Object.entries({repeat:'held movement is independent of key-repeat cadence',refresh:'speed remains stable across 60Hz and 120Hz frame timing',continuous:'cursor advances on frames between sparse key events',release:'release stops immediately and stale repeats cannot restart movement',diagonal:'diagonal movement preserves total speed',stall:'late frames cannot cause large cursor jumps',timeout:'missing key-up times out and cannot revive from repeats',opposite:'opposite keys cancel and remaining direction resumes','idle-opposite':'expired opposite keys cannot revive old motion after an idle interval',accelerate:'held duration gradually increases speed within its cap'}))
 test(label,{skip:!available},()=>assert.equal(execFileSync(join(jdk,'bin/java'),['-cp',dir,'com.hometv.app.CursorHarness',name],{encoding:'utf8'}).trim(),'ok'));
