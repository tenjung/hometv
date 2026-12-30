import {useEffect,useRef,useState} from 'react';
import {getOfficialChannel} from '../shared/playback.mjs';
import {createPortal} from 'react-dom';
import {revealFocus} from './performance';
import {validBookmarkUrl} from '../shared/native-bookmarks.mjs';

export async function api<T=Record<string,unknown>>(path:string,options:RequestInit={}):Promise<T>{
  const response=await fetch('/api'+path,{credentials:'same-origin',...options,headers:{'Content-Type':'application/json',...options.headers}});
  const data=await response.json();
  if(!response.ok){if(response.status===401&&path!=='/login')window.dispatchEvent(new Event('session-expired'));throw new Error(data.error||'요청을 처리하지 못했습니다.');}
  return data;
}
export function useStored<T>(key:string,fallback:T){
  const [value,setValue]=useState<T>(()=>{try{const raw=localStorage.getItem(key);if(!raw)return fallback;const parsed=JSON.parse(raw);if(Array.isArray(fallback))return Array.isArray(parsed)&&parsed.every(x=>typeof x==='string')?parsed as T:fallback;return typeof parsed===typeof fallback?parsed:fallback;}catch{return fallback;}});
  useEffect(()=>{try{localStorage.setItem(key,JSON.stringify(value));}catch{/* Browsers may disable local storage. */}},[key,value]);
  return [value,setValue] as const;
}
export function Dialog({title,onClose,children,wide=false,full=false,returnFocus,className=''}:{title:string;onClose:()=>void;children:React.ReactNode;wide?:boolean;full?:boolean;returnFocus?:()=>HTMLElement|null;className?:string}){
  const ref=useRef<HTMLDialogElement>(null),closeRef=useRef(onClose);closeRef.current=onClose;
  useEffect(()=>{const previous=document.activeElement as HTMLElement;const dialog=ref.current!;dialog.showModal();return()=>{dialog.close();const target=returnFocus?.()||previous;if(target?.isConnected)target.focus({preventScroll:true});};},[]);
  return createPortal(<dialog ref={ref} className={'dialog'+(wide?' wide':'')+(full?' full':'')+' '+className} aria-label={title} onCancel={e=>{e.preventDefault();closeRef.current();}} onClick={e=>{if(e.target===ref.current){const r=ref.current.getBoundingClientRect();if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)closeRef.current();}}}>{children}</dialog>,document.body);
}
export function useRemoteNavigation(){
  useEffect(()=>{
   const selector='button:not(:disabled),a[href],input:not(:disabled),select:not(:disabled),textarea:not(:disabled),[tabindex="0"]';
   let cachedScope:ParentNode|null=null,cachedElements:HTMLElement[]=[];
   const observer=new MutationObserver(()=>{cachedScope=null;});
   observer.observe(document.body,{childList:true,subtree:true,attributes:true,attributeFilter:['hidden','disabled','open','tabindex']});
   function candidates(scope:ParentNode){if(scope!==cachedScope){cachedScope=scope;cachedElements=Array.from(scope.querySelectorAll<HTMLElement>(selector));}return cachedElements;}
   function focus(el:HTMLElement){el.focus({preventScroll:true});revealFocus(el);}
   function handle(e:KeyboardEvent){
    if(e.defaultPrevented||!['ArrowUp','ArrowDown','ArrowLeft','ArrowRight'].includes(e.key)||e.altKey||e.metaKey||e.ctrlKey)return;
    const active=document.activeElement as HTMLElement;
    if(active?.matches('textarea,select,[contenteditable=true],video,input[type=range],input[type=number]'))return;
    if(active?.matches('input')&&['ArrowLeft','ArrowRight'].includes(e.key))return;
    const dialog=document.querySelector('dialog[open]'),scope=dialog||document;
    const rail=active?.closest('.rail');
    if(!dialog&&rail&&(e.key==='ArrowUp'||e.key==='ArrowDown')){
     const items=Array.from(rail.querySelectorAll<HTMLElement>('.rail-item:not(:disabled)'));
     const at=items.indexOf(active),next=items[at+(e.key==='ArrowUp'?-1:1)];
     e.preventDefault();if(at>=0&&next)focus(next);return;
    }
    // 검색은 홈 메뉴에서 위로 한 번 눌렀을 때만 방향키 탐색에 포함한다.
    const canEnterSearch=active?.matches('.rail-item[data-view="home"]')&&e.key==='ArrowUp';
    const horizontal=e.key==='ArrowLeft'||e.key==='ArrowRight',positive=e.key==='ArrowRight'||e.key==='ArrowDown';
    // Left/right on a channel row never needs to scan the rest of the catalog.
    const row=horizontal?active?.closest('.gtv-track,.gtv-grid,.live-filters'):null;
    const searchScope=row||scope;
    const rects=new Map<HTMLElement,DOMRect>();
    const elements=candidates(searchScope).filter(el=>{
     if(el.closest('[hidden]')||el.matches(':disabled')||el.matches('.rail-item[data-view="search"]')&&!canEnterSearch)return false;
     const r=el.getBoundingClientRect();if(!r.width||!r.height)return false;rects.set(el,r);return true;
    });
    if(!elements.length)return;e.preventDefault();
    if(!active||(!elements.includes(active)&&!active.matches('.rail-item[data-view="search"]'))){focus(elements.find(el=>el.matches('.rail-item[data-view="home"]'))||elements[0]);return;}
    const rect=rects.get(active)||active.getBoundingClientRect(),x=rect.left+rect.width/2,y=rect.top+rect.height/2;
    let target:HTMLElement|null=null,best=Infinity;
    for(const el of elements){if(el===active)continue;const r=rects.get(el)!;const dx=r.left+r.width/2-x,dy=r.top+r.height/2-y;const primary=horizontal?dx:dy,cross=Math.abs(horizontal?dy:dx);if((positive?primary:-primary)<4)continue;const aligned=horizontal?Math.min(rect.bottom,r.bottom)-Math.max(rect.top,r.top)>0:Math.min(rect.right,r.right)-Math.max(rect.left,r.left)>0;const score=Math.abs(primary)+(aligned?cross*.3:cross*3+500);if(score<best){best=score;target=el;}}
    if(!target&&row&&e.key==='ArrowLeft'&&!dialog)target=document.querySelector<HTMLElement>('.rail .rail-item.active:not([data-view="search"])')||document.querySelector<HTMLElement>('.rail-item[data-view="home"]');
    // 내용에서 왼쪽 메뉴로 들어갈 때는 지금 메뉴 항목으로 간다(유튜브 TV식).
    if(target?.closest('.rail')&&!active.closest('.rail'))target=document.querySelector<HTMLElement>('.rail .rail-item.active:not([data-view="search"])')||document.querySelector<HTMLElement>('.rail-item[data-view="home"]')||target;
    if(target)focus(target);
  }document.addEventListener('keydown',handle);return()=>{document.removeEventListener('keydown',handle);observer.disconnect();};},[]);
}
export function validHttps(value:string){try{const u=new URL(value);return u.protocol==='https:'&&!u.username&&!u.password;}catch{return false;}}
export const external=(url:string,{allowHttp=false}:{allowHttp?:boolean}={})=>{
 if(!(allowHttp?validBookmarkUrl(url):validHttps(url)))return;
 // Keep the catalog entry when the WebView recreates the page on Back.
 history.replaceState({...history.state,hometv:true,browse:true,returnToCatalog:true,scrollY:window.scrollY},'','#browse');
 window.location.assign(url);
};

// 카드·목록에 붙는 재생 상태 표시. 앱 안에서 바로 나오는 실시간 채널은 모두 LIVE로 표시한다.
export function playBadge(c:{category:string;kind:string;url:string;badge:string}):{text:string;tone:'live'|'preview'|'ext'|'plain'}|null{
  const official=getOfficialChannel(c);
  if(c.category==='live'&&c.kind!=='external'){
    if(official?.mode==='preview')return {text:'SBS 로그인',tone:'ext'};
    return {text:'LIVE',tone:'live'};
  }
  if(c.kind==='external')return {text:'외부 연결',tone:'ext'};
  return c.badge?{text:c.badge,tone:'plain'}:null;
}
// SBS 미리보기 채널: 60초 미리보기 대신 SBS 공식 라이브 페이지를 연다(앱에서는 한 번 로그인하면 계속 유지).
export const isSbsLogin=(c:{url:string})=>getOfficialChannel(c)?.mode==='preview';
export const isDirectLive=(c:{category:string;kind:string;url:string;badge:string})=>playBadge(c)?.tone==='live';
