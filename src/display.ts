import {useEffect,useLayoutEffect,useState} from 'react';
import {displayMode,keyboardOpen,savedTvByMistake,type DisplayMode} from '../shared/display.mjs';
import {isTvDevice} from './performance';

const device=()=>({touch:navigator.maxTouchPoints>0||window.matchMedia('(any-pointer:coarse)').matches,shortSide:Math.min(screen.width,screen.height)});
const current=(tvMode:boolean):DisplayMode=>displayMode({tvMode,tvDevice:isTvDevice(),...device()});
// Runs once per phone, before the first render; a later choice in Settings is kept.
export function repairSavedTvMode(){
 try{if(!savedTvByMistake({agent:navigator.userAgent,...device(),checked:!!localStorage.getItem('hometv-tv-checked')}))return;localStorage.removeItem('hometv-tv');localStorage.setItem('hometv-tv-checked','1');}catch{/* Browsers may disable local storage. */}
}
export function useDisplayMode(tvMode:boolean){
 const [,refresh]=useState(0),mode=current(tvMode);
 // Foldables and external displays can change the screen itself while the app is open.
 useEffect(()=>{const changed=()=>refresh(n=>n+1);window.addEventListener('orientationchange',changed);screen.orientation?.addEventListener?.('change',changed);const query=window.matchMedia(`(min-device-width:601px) and (min-device-height:601px)`);query.addEventListener?.('change',changed);return()=>{window.removeEventListener('orientationchange',changed);screen.orientation?.removeEventListener?.('change',changed);query.removeEventListener?.('change',changed);};},[]);
 useLayoutEffect(()=>{const list=document.documentElement.classList;list.toggle('tv-mode',mode==='tv');list.toggle('mobile-mode',mode==='mobile');},[mode]);
 return mode;
}
export function useKeyboardOpen(enabled:boolean){
 const [open,setOpen]=useState(false);
 useEffect(()=>{
  if(!enabled){setOpen(false);return;}
  const view=window.visualViewport,full=new Map<number,number>();
  const update=()=>{
   const height=view?view.height*view.scale:innerHeight,width=innerWidth,fullHeight=Math.max(full.get(width)||0,height);full.set(width,fullHeight);
   setOpen(keyboardOpen({editing:!!document.activeElement?.matches('input,textarea'),height,fullHeight}));
  };
  update();const target=view||window;target.addEventListener('resize',update);document.addEventListener('focusin',update);document.addEventListener('focusout',update);
  return()=>{target.removeEventListener('resize',update);document.removeEventListener('focusin',update);document.removeEventListener('focusout',update);};
 },[enabled]);
 return open;
}
