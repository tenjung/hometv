import {memo,useCallback,useDeferredValue,useEffect,useMemo,useRef,useState} from 'react';
import {flushSync} from 'react-dom';
import {ArrowUpRight,Check,ChevronLeft,ChevronRight,Clock3,ExternalLink,Heart,Home,LayoutGrid,LoaderCircle,LockKeyhole,LogOut,Monitor,MoreHorizontal,Play,Plus,Radio,Search,Settings,ShieldCheck,Signal,SlidersHorizontal,Sparkles,Tv,Wifi,X} from 'lucide-react';
import {api,Dialog,external,isDirectLive,isSbsLogin,playBadge,useRemoteNavigation,useStored} from './lib';
import type {Channel,Session,View} from './types';
import {Watch} from './Watch';
import {Manage} from './Manage';
import {IptvPage,iptvChannels,type IptvSource} from './iptv';
import {getSbsChannel,getOfficialChannel} from '../shared/playback.mjs';
import {viewingCatalog,menuGroup,mainMenus} from '../shared/catalog.mjs';
import {isTvDevice} from './performance';
import {useDisplayMode,useKeyboardOpen} from './display';
import {ExternalActions} from './ExternalActions';
import {savedDramaUrl} from '../shared/drama-links.mjs';
import {useNativeBookmarks} from './bookmarks';

type Layer={type:'watch'|'external-actions';id:string}|{type:'help'}|{type:'manage'}|{type:'admin'}|{type:'settings'}|null;
// 왼쪽 메뉴(유튜브 TV식). 평소엔 아이콘만, 메뉴에 초점이 가면 이름과 함께 펼쳐진다.
// 공식 라디오 채널은 실시간 TV와 나눠 라디오 메뉴에 모은다.
const isRadio=(c:Channel)=>getOfficialChannel(c)?.group==='radio';
const menuIcons={home:Home,tv:Tv,radio:Radio,external:ArrowUpRight,favorites:Heart};
const navs=mainMenus.map(([id,name])=>({id,name,icon:menuIcons[id]}));

function Brand(){return <div className="brand"><span className="brand-icon"><Tv size={23} strokeWidth={2.4}/></span><span>집<span className="brand-tv">TV</span></span></div>}

function PinForm({admin=false,onSuccess,onCancel}:{admin?:boolean;onSuccess:(s:Session)=>void;onCancel?:()=>void}){
 const [pin,setPin]=useState(''),[busy,setBusy]=useState(false),[error,setError]=useState('');
 async function submit(e?:React.FormEvent){e?.preventDefault();if(pin.length<6){setError('PIN을 6자리 이상 입력해 주세요.');return;}setBusy(true);setError('');try{onSuccess(await api<Session>('/login',{method:'POST',body:JSON.stringify({pin,role:admin?'admin':'family'})}));}catch(e){setError((e as Error).message);setPin('');}finally{setBusy(false);}}
 return <form className="pin-form" onSubmit={submit}><div className="eyebrow">{admin?'MANAGE YOUR HOME TV':'WELCOME HOME'}</div><h1>{admin?'우리집 TV 관리':'편안한 시청의 시작'}</h1><p>{admin?'관리자 PIN으로 링크와 시청 환경을 관리하세요.':'가족 PIN을 입력하고 우리집 TV로 들어오세요.'}</p><label className="field-label" htmlFor={admin?'admin-pin':'family-pin'}>{admin?'관리자 PIN':'가족 PIN'}</label><input id={admin?'admin-pin':'family-pin'} className="pin-input" type="password" autoComplete="off" inputMode="numeric" maxLength={12} value={pin} onChange={e=>{setPin(e.target.value.replace(/\D/g,''));setError('');}} placeholder="••••••" aria-describedby="pin-error"/><div className="numpad" aria-label="리모컨용 숫자 키패드">{['1','2','3','4','5','6','7','8','9','지우기','0','삭제'].map(n=><button key={n} type="button" className={n.length>1?'small-key':''} onClick={()=>{setError('');setPin(p=>n==='지우기'?'':n==='삭제'?p.slice(0,-1):(p+n).slice(0,12));}}>{n}</button>)}</div><p className="form-error" id="pin-error" role="alert">{error}</p><button className="primary full" disabled={busy} type="submit">{busy?<LoaderCircle className="spin" size={20}/>:admin?<LockKeyhole size={18}/>:<Play size={18} fill="currentColor"/>}{admin?'관리 시작':'우리집 TV 들어가기'}</button>{onCancel&&<button className="text-button full" type="button" onClick={onCancel}>돌아가기</button>}<span className="pin-note"><ShieldCheck size={14}/>이 기기에 접속 상태를 기억해요</span></form>
}

// 채널 카드의 로고/문구. 홈 타일과 상단 배너에서 함께 쓴다.
function artMark(channel:Channel,lite=false){
 const sbs=getOfficialChannel(channel);
 // 로고 채널: 같은 이미지를 흐리게 깔아 카드를 채널 색으로 채우고, 원본 로고는 크게 가운데에 둔다.
 if(channel.logo){const hide=(e:React.SyntheticEvent<HTMLImageElement>)=>{e.currentTarget.closest('.art-type')?.classList.add('logo-failed');};
  return <>{!lite&&<span className="logo-backdrop" aria-hidden="true"><img src={channel.logo} alt="" loading="lazy" referrerPolicy="no-referrer" onError={hide}/></span>}<img className="channel-logo" src={channel.logo} alt="" loading="lazy" decoding="async" referrerPolicy="no-referrer" onError={hide}/><em className="logo-group">{channel.iptv?.group||'IPTV'}</em></>;}
 if(channel.art==='solo')return <><small>나는</small><strong>SOLO</strong><em>그들의 사랑은 계속된다</em></>;
 if(channel.art==='sample')return <><small>TAKE A LITTLE BREAK</small><strong>A little<br/>bloom.</strong><em>플레이어 체험</em></>;
 const word=sbs?sbs.name:channel.art==='sbs'?'SBS':channel.art==='kbs'?'KBS':channel.art==='ebs'?'EBS':channel.art==='mbc'?'MBC':channel.art==='drama'?'RE:PLAY':channel.kind==='external'&&channel.art==='custom'?channel.title.split(' ')[0]:<Tv size={46}/>;
 const caption=sbs?(sbs.group==='radio'?'LIVE RADIO':sbs.group==='24tv'?'24 HOURS':'LIVE TV'):channel.art==='mbc'?'LIVE TV':channel.art==='drama'?'다시 만나는 이야기':channel.kind==='external'?'ON AIR':'HOME CINEMA';
 return <><span className={'channel-wordmark '+(sbs?'sbs-wordmark':'')}>{word}</span><em>{caption}</em></>;
}

function groupLabel(channel:Channel){
 if(channel.iptv)return channel.iptv.group?`${channel.iptv.sourceName} · ${channel.iptv.group}`:channel.iptv.sourceName;
 const official=getOfficialChannel(channel),group=official?.group;
 if(group==='tv')return official!.broadcaster+' 실시간 TV';
 if(group==='24tv')return 'SBS 24시간 TV';
 if(group==='radio')return official!.broadcaster+' 라디오';
 return channel.category==='live'?'실시간 TV':'드라마 · 예능';
}

function statusText(channel:Channel){
 const sbs=getSbsChannel(channel);
 if(channel.iptv)return 'IPTV 재생 목록';
 if(channel.verified)return 'TV 재생 확인';
 if(sbs?.mode==='preview')return 'SBS 공식 사이트에서 로그인 후 시청';
 return channel.kind==='external'?'외부 사이트에서 시청':'집TV에서 바로 재생';
}

function StatusChip({channel}:{channel:Channel}){
 const b=playBadge(channel);
 if(!b)return null;
 return <span className={'gtv-chip '+b.tone}>{b.tone==='live'&&<span/>}{b.text}</span>;
}

type TileSize='app'|'wide';

const Tile=memo(function Tile({channel,size,onOpen,onOptions,onFocus,program,lite=false}:{channel:Channel;size:TileSize;onOpen:(id:string)=>void;onOptions:(id:string)=>void;onFocus:(id:string)=>void;program?:React.ReactNode;lite?:boolean}){
 const card=<button className={'gtv-tile '+size} onClick={()=>onOpen(channel.id)} onFocus={()=>onFocus(channel.id)} onMouseEnter={()=>onFocus(channel.id)} data-channel-id={channel.id} aria-label={`${channel.title}, ${groupLabel(channel)}`}>
  <span className={'gtv-art art-'+channel.art}>
   <span className="art-noise"/>
   <StatusChip channel={channel}/>
   <span className="art-type">{artMark(channel,lite)}</span>
  </span>
  <span className="gtv-label"><strong>{channel.title}</strong>{size==='wide'&&(program||<small>{isSbsLogin(channel)?'SBS 공식 사이트 · 로그인 후 전체 시청':channel.subtitle||groupLabel(channel)}</small>)}</span>
 </button>;
 return channel.kind==='external'?<div className={'gtv-external-card '+size}>{card}<button className="external-more" onClick={()=>onOptions(channel.id)} aria-label={`${channel.title} 더 보기`} aria-haspopup="dialog"><MoreHorizontal size={22}/></button></div>:card;
});

function Hero({channel,lite=false}:{channel:Channel;lite?:boolean}){
 return <section className="gtv-hero" aria-live="polite">
  <div className={'gtv-hero-bg art-'+channel.art} aria-hidden="true"/>
  <div className="gtv-hero-art" aria-hidden="true"><span className="art-type">{artMark(channel,lite)}</span></div>
  <div className="gtv-hero-shade"/>
  <div className="gtv-hero-copy">
   <span className="gtv-kicker">{isDirectLive(channel)&&<span className="gtv-dot"/>}{groupLabel(channel)}</span>
   <h1>{channel.title}</h1>
   <p>{channel.description||channel.subtitle}</p>
   <span className="gtv-meta">{statusText(channel)}</span>
  </div>
 </section>;
}

// Focusing a text field opens the TV keyboard, so on TV the field stays read-only until OK (or a click).
function SearchInput({tv,value,onChange}:{tv:boolean;value:string;onChange:(value:string)=>void}){
 const [typing,setTyping]=useState(false),ref=useRef<HTMLInputElement>(null);
 const locked=tv&&!typing;
 function start(){if(!locked)return;ref.current?.blur();flushSync(()=>setTyping(true));ref.current?.focus({preventScroll:true});}
 return <input ref={ref} aria-label="방송·채널 검색" placeholder="보고 싶은 방송 찾기" value={value} readOnly={locked} onClick={start} onKeyDown={e=>{if(e.key==='Enter'&&locked){e.preventDefault();start();}}} onBlur={()=>setTyping(false)} onChange={e=>onChange(e.target.value)}/>;
}
// The banner keeps its own selection so moving between cards never re-renders the whole catalog.
function FeaturedHero({channels,fallback,lite,listen}:{channels:Channel[];fallback?:Channel;lite:boolean;listen:React.RefObject<((id:string)=>void)|null>}){
 const [id,setId]=useState('');
 useEffect(()=>{listen.current=setId;return()=>{listen.current=null;};},[listen]);
 const channel=channels.find(c=>c.id===id)||fallback;
 return channel?<Hero channel={channel} lite={lite}/>:null;
}

// 모바일: 상단 설정 + 하단 다섯 탭. 메뉴 항목은 TV 왼쪽 메뉴와 같은 목록을 쓴다.
function MobileTop({admin,hidden,onLogout,onSettings}:{admin:boolean;hidden:boolean;onLogout:()=>void;onSettings:()=>void}){
 return <header className="mobile-top" hidden={hidden}><Brand/><div>{admin&&<button className="gtv-icon" onClick={onLogout} aria-label="관리자 접속 종료"><LogOut size={21}/></button>}<button className="gtv-icon" data-view="settings" onClick={onSettings} aria-label="설정"><Settings size={23}/></button></div></header>;
}
function MobileTabs({view,hidden,onSelect}:{view:View;hidden:boolean;onSelect:(view:View)=>void}){
 return <nav className="mobile-tabs" hidden={hidden} aria-label="주 메뉴">{navs.map(({id,name,icon:Icon})=><button key={id} data-view={id} className={view===id?'active':''} aria-current={view===id?'page':undefined} onClick={()=>onSelect(id)}><Icon size={23}/><span>{name}</span></button>)}</nav>;
}

// 외부 TV 메뉴의 분류. 예전 항목(분류 없음)은 표시 문구·종류로 나눈다.
const EXTERNAL_GROUPS=['커스텀 다시보기'];
const externalGroup=(c:Channel)=>c.group||'커스텀 다시보기';

// Keep clock updates out of the catalog tree and stop them behind a player/dialog.
function StatusBar({admin,onLogout,paused}:{admin:boolean;onLogout:()=>void;paused:boolean}){
 const [clock,setClock]=useState(()=>new Date());
 useEffect(()=>{
  if(paused)return;
  const tick=()=>{if(!document.hidden)setClock(new Date());};
  tick();const timer=setInterval(tick,60000);
  document.addEventListener('visibilitychange',tick);
  return()=>{clearInterval(timer);document.removeEventListener('visibilitychange',tick);};
 },[paused]);
 return <div className="top-status" hidden={paused}>{admin&&<button className="gtv-icon" onClick={onLogout} aria-label="관리자 접속 종료" title="관리자 접속 종료"><LogOut size={20}/></button>}<time>{clock.toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false,timeZone:'Asia/Seoul'})}</time></div>;
}

export default function App(){
 useRemoteNavigation();
 const [liveGroup,setLiveGroup]=useState('all');
 const [session,setSession]=useState<Session|null>(null),[initialError,setInitialError]=useState(''),[channels,setChannels]=useState<Channel[]>([]),[loading,setLoading]=useState(false),[catalogError,setCatalogError]=useState('');
 const [view,setView]=useState<View>(()=>navs.some(n=>n.id===history.state?.view)?history.state.view:'home'),[query,setQuery]=useState(''),[layer,setLayer]=useState<Layer>(null),[toast,setToast]=useState('');
 const [channelFavorites,setFavorites]=useStored<string[]>('hometv-favorites',[]),[recent,setRecent]=useStored<string[]>('hometv-recent',[]),[tv,setTv]=useStored<boolean>('hometv-tv',isTvDevice());
 const mode=useDisplayMode(tv),mobile=mode==='mobile',keyboard=useKeyboardOpen(mobile);
 const loadSequence=useRef(0),resumedAt=useRef(0);
 const nativeBookmarks=useNativeBookmarks();
 const favorites=useMemo(()=>[...channelFavorites,...nativeBookmarks.channels.map(c=>c.id)],[channelFavorites,nativeBookmarks.channels]);
 const lite=isTvDevice()||tv;
 const [directoryUrls]=useStored<Record<string,string>>('hometv-drama-urls',{});
 const [iptvSources,setIptvSources]=useState<IptvSource[]>([]);
 // Only the newest refresh may update the lists, and unchanged data keeps the rendered cards.
 async function load(){
  const sequence=++loadSequence.current,latest=()=>sequence===loadSequence.current;
  const keep=<T,>(next:T)=>(previous:T)=>JSON.stringify(previous)===JSON.stringify(next)?previous:next;
  setLoading(true);setCatalogError('');
  try{const data=await api<{channels:Channel[]}>('/channels');if(!latest())return;setChannels(keep(data.channels));api<{sources:IptvSource[]}>('/iptv').then(d=>{if(latest())setIptvSources(keep(d.sources));}).catch(()=>{});}
  catch(e){if(latest())setCatalogError((e as Error).message);}finally{if(latest())setLoading(false);}
 }
 useEffect(()=>{api<Session>('/session').then(setSession).catch(e=>setInitialError(e.message));const expired=()=>{setSession({authenticated:true,admin:false});setLayer(null);};window.addEventListener('session-expired',expired);return()=>window.removeEventListener('session-expired',expired);},[]);
 useEffect(()=>{if(session?.authenticated)void load();},[session?.authenticated,session?.admin]);
 // 외부 페이지에서 돌아온 경우 목록의 선택 위치를 복구한다.
 const restoreCatalog=useRef(!!history.state?.returnToCatalog);
 useEffect(()=>{if(!session?.authenticated)return;if(restoreCatalog.current||mobile)return;focusRail();},[session?.authenticated]);
 useEffect(()=>{
  if(!restoreCatalog.current||!session?.authenticated||!channels.length)return;
  restoreCatalog.current=false;
  restoreCatalogFocus();
 },[session?.authenticated,channels]);
 function restoreCatalogFocus(){
  const id=history.state?.channelId;
  const target=Array.from(document.querySelectorAll<HTMLElement>('#main-content [data-channel-id]')).find(el=>el.dataset.channelId===id);
  (target||document.querySelector<HTMLElement>('#main-content .gtv-tile')||document.getElementById('main-content'))?.focus({preventScroll:true});
  window.scrollTo(0,history.state?.scrollY||0);
 }
 useEffect(()=>{
  const returned=(e:PageTransitionEvent)=>{if(e.persisted&&history.state?.returnToCatalog){setLayer(null);requestAnimationFrame(restoreCatalogFocus);}};
  window.addEventListener('pageshow',returned);return()=>window.removeEventListener('pageshow',returned);
 },[]);
 useEffect(()=>{history.replaceState({...history.state,view},'');},[view]);
 useEffect(()=>{const tick=()=>{if(document.visibilityState!=='visible'||!session?.authenticated)return;/* Resuming reports both focus and visibility. */if(Date.now()-resumedAt.current<2000)return;resumedAt.current=Date.now();void load();};window.addEventListener('focus',tick);document.addEventListener('visibilitychange',tick);return()=>{window.removeEventListener('focus',tick);document.removeEventListener('visibilitychange',tick);};},[session?.authenticated]);
 useEffect(()=>{if(!toast)return;const timer=setTimeout(()=>setToast(''),3500);return()=>clearTimeout(timer);},[toast]);
 // 리모컨 뒤로가기: 목록(오른쪽 내용)에 초점이 들어가면 히스토리를 한 칸('#browse') 쌓아 두고,
 // 뒤로가기로 그 칸이 빠지면 왼쪽 메뉴로 초점을 옮긴다. 메뉴에서 한 번 더 뒤로 하면 앱/브라우저 뒤로가기.
 const browseEntry=useRef(!!history.state?.browse);
 function enterBrowse(){if(mobile||browseEntry.current||layer)return;browseEntry.current=true;history.pushState({...history.state,hometv:true,browse:true},'','#browse');}
 function leaveBrowse(){if(browseEntry.current&&history.state?.browse&&!layer){browseEntry.current=false;history.back();}}
 function focusRail(){const item=document.querySelector<HTMLElement>('.rail .rail-item.active')||document.querySelector<HTMLElement>('.rail .rail-item');item?.focus();}
 useEffect(()=>{const pop=()=>{/* Closing the player's panel lands on the player, not on the menu. */if(location.hash==='#watch'||location.hash==='#watch-panel')return;if(browseEntry.current&&!history.state?.browse){browseEntry.current=false;setLayer(null);setTimeout(focusRail,0);return;}setLayer(null);};window.addEventListener('popstate',pop);const back=(e:KeyboardEvent)=>{if(['BrowserBack','GoBack'].includes(e.key)&&layer){e.preventDefault();if(document.fullscreenElement)void document.exitFullscreen().catch(()=>{});else history.back();}};window.addEventListener('keydown',back);return()=>{window.removeEventListener('popstate',pop);window.removeEventListener('keydown',back);};},[layer]);
 const open=useCallback((next:NonNullable<Layer>)=>{history.pushState({...history.state,hometv:true,browse:false,returnToCatalog:false,channelId:'id' in next?next.id:undefined},'',`#${next.type}`);setLayer(next);},[]);
 function close(){if(history.state?.hometv)history.back();else setLayer(null);}
 function favorite(id:string){const bookmark=nativeBookmarks.channels.find(c=>c.id===id);if(bookmark){nativeBookmarks.remove(bookmark.url);close();return;}setFavorites(list=>list.includes(id)?list.filter(x=>x!==id):[...list,id]);}
 function markRecent(id:string){setRecent(list=>[id,...list.filter(x=>x!==id)].slice(0,24));}
 const allIptv=useMemo(()=>iptvChannels(iptvSources),[iptvSources]);
 const everything=useMemo(()=>[...viewingCatalog([...channels,...allIptv]),...nativeBookmarks.channels],[channels,allIptv,nativeBookmarks.channels]);
 const visible=useMemo(()=>everything.filter(c=>!c.iptv&&!c.nativeBookmark),[everything]);
 const allowedIptvIds=useMemo(()=>new Set(everything.filter(c=>c.iptv).map(c=>c.id)),[everything]);
 // Typing stays responsive while the result cards follow. The first letter filters at once, never showing unrelated cards.
 const deferredQuery=useDeferredValue(query),search=query&&deferredQuery?deferredQuery:query;
 const filtered=useMemo(()=>everything.filter(c=>(!c.nativeBookmark||view==='home'||view==='favorites'||view==='recent')&&(view==='home'||view==='tv'&&menuGroup(c)==='tv'&&!c.iptv||view==='radio'&&menuGroup(c)==='radio'||view==='external'&&menuGroup(c)==='external'||view==='favorites'&&favorites.includes(c.id)||view==='recent'&&recent.includes(c.id))&&`${c.title} ${c.subtitle}`.toLowerCase().includes(search.toLowerCase())&&(view!=='radio'||liveGroup==='all'||getOfficialChannel(c)?.broadcaster===liveGroup.toUpperCase())).sort((a,b)=>view==='recent'?recent.indexOf(a.id)-recent.indexOf(b.id):a.order-b.order),[everything,view,favorites,recent,search,liveGroup]);
 const heroListener=useRef<((id:string)=>void)|null>(null);
 const feature=useCallback((id:string)=>heroListener.current?.(id),[]);
 const [resultLimit,setResultLimit]=useState(120);
 useEffect(()=>{setResultLimit(120);},[search]);
 function navigate(next:View){if(next===view)return;setView(next);setQuery('');setLiveGroup('all');window.scrollTo({top:0});}
 // 메뉴에서 확인·▶: 오른쪽 내용의 첫 항목으로 초점을 옮긴다.
 function enterContent(){requestAnimationFrame(()=>{const first=document.querySelector<HTMLElement>('#main-content .live-filters button.selected, #main-content .gtv-tile, #main-content button');(first||document.getElementById('main-content'))?.focus();});}
 // 검색창은 홈 메뉴에서 ▲를 새로 눌렀을 때만 연다. 누르고 있을 때는 홈에서 멈춘다.
 function enterSearch(){navigate('home');requestAnimationFrame(()=>{window.scrollTo({top:0});document.querySelector<HTMLInputElement>('.gtv-search input')?.focus({preventScroll:true});});}
 const pick=(ids:string[])=>ids.map(id=>everything.find(c=>c.id===id)).filter((c):c is Channel=>!!c);
 const favoriteRow=pick(favorites),recentRow=pick(recent).slice(0,12);
 const continueRow=pick([...favorites,...recent.filter(id=>!favorites.includes(id))]).slice(0,12);
 const directLiveRow=visible.filter(c=>isDirectLive(c)&&!isRadio(c));
 const radioRow=visible.filter(isRadio);
 const myLiveRow=visible.filter(c=>c.category==='live'&&!getOfficialChannel(c)&&!c.group);
 const externalRow=visible.filter(c=>c.kind==='external');
 const sbsRow=(group:'tv'|'24tv'|'radio')=>visible.filter(c=>getSbsChannel(c)?.group===group);
 const kbsRow=(group:'tv'|'radio')=>visible.filter(c=>{const o=getOfficialChannel(c);return o?.broadcaster==='KBS'&&o.group===group;});
 const vodRow=visible.filter(c=>c.category==='vod'&&!c.group);
 const homeDefault=favoriteRow[0]||visible.find(c=>c.id==='solo')||visible[0];
 const isHome=view==='home';
 function launchExternal(c:Channel,url=savedDramaUrl(c.url,directoryUrls?.[c.id])){history.replaceState({...history.state,channelId:c.id},'');markRecent(c.id);external(url,{allowHttp:c.nativeBookmark===true});}
 function watch(id:string){const c=everything.find(x=>x.id===id);if(!c)return;if(c.kind==='external'){launchExternal(c);return;}if(c&&isSbsLogin(c)){markRecent(id);external(c.originalUrl||c.url);return;}open({type:'watch',id});}
 const watchRef=useRef(watch);watchRef.current=watch;
 const openTile=useCallback((id:string)=>watchRef.current(id),[]);
 const openOptions=useCallback((id:string)=>open({type:'external-actions',id}),[open]);
 function tile(c:Channel,size:TileSize,program?:React.ReactNode){return <Tile key={c.id} channel={c} size={size} lite={lite} program={program} onOpen={openTile} onOptions={openOptions} onFocus={feature}/>;}
 function row(title:string,items:Channel[],size:TileSize='wide',more?:()=>void){
  if(!items.length)return null;
  return <section className="gtv-row" key={title}><div className="gtv-row-head"><h2>{title}</h2>{more&&<button className="gtv-more" onClick={more}>전체 보기<ChevronRight size={16}/></button>}</div><div className={'gtv-track '+size}>{items.map(c=>tile(c,size))}</div></section>;
 }
 // 시청 화면 오른쪽 목록: 같은 분류의 채널끼리 묶는다.
 function relatedFor(c:Channel){if(c.iptv){const {sourceId,group}=c.iptv;return everything.filter(x=>x.iptv?.sourceId===sourceId&&x.iptv.group===group);}const o=getOfficialChannel(c);return visible.filter(x=>{if(x.category!==c.category)return false;const p=getOfficialChannel(x);return o?p?.broadcaster===o.broadcaster&&p.group===o.group:!p;});}
 function switchChannel(id:string){const c=everything.find(x=>x.id===id);if(!c)return;if(c.kind==='external'){launchExternal(c);return;}if(c&&isSbsLogin(c)){markRecent(id);external(c.originalUrl||c.url);return;}history.replaceState({...history.state,channelId:id},'','#watch');setLayer({type:'watch',id});}
 async function logout(){try{await api('/logout',{method:'POST',body:'{}'});setSession({authenticated:true,admin:false});setToast('관리자 접속을 마쳤어요.');}catch(e){setToast((e as Error).message);}}
 const active=layer?.type==='watch'?everything.find(c=>c.id===layer.id):null;
 const actions=layer?.type==='external-actions'?everything.find(c=>c.id===layer.id&&c.kind==='external'):null;
 if(!session)return <div className="boot"><Brand/>{initialError?<><p role="alert">{initialError}</p><button className="secondary" onClick={()=>location.reload()}>다시 불러오기</button></>:<LoaderCircle className="spin" size={28}/>}</div>;
 if(!session.authenticated)return <main className="login-page"><section className="login-story"><Brand/><div className="login-message"><span className="eyebrow">YOUR VERY OWN SCREEN</span><h2>오늘도, 집이<br/>가장 좋은<br/><span>영화관.</span></h2><p>좋아하는 방송과 이야기들을 한곳에.<br/>우리 가족만의 TV가 시작됩니다.</p><div className="login-perks"><span><Tv size={16}/>안드로이드 TV</span><span><Monitor size={16}/>PC</span><span><Heart size={16}/>우리 가족</span></div></div><div className="login-caption">조금 더 편안한 우리집의 저녁 · 집TV</div></section><section className="login-entry"><PinForm onSuccess={setSession}/><button className="login-admin" onClick={()=>open({type:'admin'})}><Settings size={15}/>관리자로 접속</button></section>{layer?.type==='admin'&&<Dialog title="관리자 접속" onClose={close}><PinForm admin onSuccess={s=>{setSession(s);close();}} onCancel={close}/></Dialog>}</main>;
 return <div className="gtv-shell rail-layout">
 {mobile?<MobileTop admin={session.admin} hidden={!!active} onLogout={logout} onSettings={()=>open({type:'settings'})}/>:<><nav className="rail" hidden={!!active} aria-label="주 메뉴" onFocus={leaveBrowse} onKeyDown={e=>{if(e.key==='ArrowUp'&&!e.repeat&&(e.target as HTMLElement).dataset.view==='home'){e.preventDefault();e.stopPropagation();enterSearch();return;}if(e.key==='ArrowRight'||e.key==='Enter'){const t=(e.target as HTMLElement).dataset.view;if(t==='settings')return;e.preventDefault();e.stopPropagation();if(navs.some(n=>n.id===t))navigate(t as View);enterContent();}}}>
  <div className="rail-brand"><Brand/></div>
  {navs.map(({id,name,icon:Icon})=><button key={id} data-view={id} className={'rail-item'+(view===id?' active':'')} aria-current={view===id?'page':undefined} onClick={()=>{navigate(id);enterContent();}}><Icon size={24}/><span>{name}</span></button>)}
  <span className="rail-gap"/>
  <button data-view="settings" className="rail-item" onClick={()=>open({type:'settings'})}><Settings size={24}/><span>설정</span></button>
 </nav>
 <div className="rail-dim" aria-hidden="true" hidden={!!active}/>
 <StatusBar admin={session.admin} onLogout={logout} paused={!!layer}/></>}
 <main className="gtv-main" id="main-content" tabIndex={-1} onFocus={enterBrowse} hidden={!!active}>
  {catalogError?<div className="empty-state"><Wifi/><h2>목록을 불러오지 못했어요</h2><p role="alert">{catalogError}</p><button className="secondary" onClick={load}>다시 시도</button></div>
  :loading&&channels.length===0?<div className="empty-state"><LoaderCircle className="spin"/><p>우리집 TV를 준비하고 있어요.</p></div>
  :isHome?<>
   <form className="gtv-search" role="search" onSubmit={e=>e.preventDefault()}><Search size={20}/><SearchInput tv={tv} value={query} onChange={setQuery}/>{query&&<button type="button" onClick={()=>setQuery('')} aria-label="검색 지우기"><X size={16}/></button>}</form>
   {query?<><div className="gtv-grid">{filtered.length?filtered.slice(0,resultLimit).map(c=>tile(c,'wide')):<p>찾는 항목이 없어요.</p>}</div>{filtered.length>resultLimit&&<div className="more-row"><button className="secondary" onClick={()=>setResultLimit(n=>n+120)}>결과 더 보기 ({filtered.length-resultLimit}개 남음)</button></div>}</>:<><FeaturedHero channels={visible} fallback={homeDefault} lite={lite} listen={heroListener}/>
   <div className="gtv-rows">
    {row('이어서 보기',continueRow,'wide')}
    {row('지금 바로 LIVE',directLiveRow,'wide')}
    {row('라디오',radioRow,'wide',()=>navigate('radio'))}
    {iptvSources.map(src=>row(src.name,everything.filter(c=>c.iptv?.sourceId===src.id).slice(0,16),'wide'))}
    {row('외부 사이트',externalRow.slice(0,12),'wide',()=>navigate('external'))}
   </div></>}
  </>
  :<>
   <div className="gtv-page-head"><h1>{navs.find(n=>n.id===view)?.name||'최근 이용'}</h1><p>{view==='tv'?everything.filter(c=>menuGroup(c)==='tv').length:filtered.length}개의 항목</p></div>
   {view==='radio'&&<div className="live-filters" role="group" aria-label="라디오 분류">{[['all','전체'],['kbs','KBS'],['sbs','SBS']].map(([id,label])=><button key={id} className={liveGroup===id?'selected':''} aria-pressed={liveGroup===id} onClick={()=>setLiveGroup(id)}>{label}</button>)}</div>}
   {view==='tv'?<><div className="gtv-grid">{filtered.map(c=>tile(c,'wide'))}</div><IptvPage sources={iptvSources} allowedIds={allowedIptvIds} active={!active} render={(c,program)=>tile(c,'wide',program)}/></>:view==='external'?<div className="external-page"><p className="external-note">직접 등록한 커스텀 다시보기 사이트입니다. 카드를 누르면 바로 열려요. <kbd>⋯</kbd>에서 즐겨찾기·대체 주소·QR을 이용하고, <kbd>뒤로</kbd>로 목록에 돌아올 수 있어요.</p>{!filtered.some(c=>c.category==='vod')&&<p className="external-note">등록된 커스텀 다시보기 사이트가 없어요.</p>}{[...EXTERNAL_GROUPS,...new Set(filtered.map(externalGroup))].filter((g,i,a)=>a.indexOf(g)===i).map(g=>{const items=filtered.filter(c=>externalGroup(c)===g);return items.length?<section className="gtv-row" key={g}><div className="gtv-row-head"><h2>{g}</h2></div><div className="gtv-grid">{items.map(c=>tile(c,'wide'))}</div></section>:null;})}</div>
      :filtered.length?<div className="gtv-grid">{filtered.map(c=>tile(c,'wide'))}</div>
   :<div className="empty-state">{view==='favorites'?<Heart/>:view==='recent'?<Clock3/>:<Search/>}<h2>{query?'찾는 항목이 없어요':view==='favorites'?'좋아하는 방송을 담아보세요':view==='recent'?'아직 이용한 항목이 없어요':'등록된 항목이 없어요'}</h2><p>{query?'등록한 제목이나 설명으로 다시 검색해 주세요.':view==='favorites'?'시청 화면의 하트를 누르면 이곳에 모아드려요.':'홈에서 방송을 선택하거나 관리 화면에서 링크를 추가해 주세요.'}</p><button className="secondary" onClick={()=>navigate('home')}>홈으로</button></div>}
  </>}
   </main>
 {mobile&&<MobileTabs view={view} hidden={!!active||keyboard} onSelect={next=>{if(next===view)window.scrollTo({top:0});else navigate(next);}}/>}
 {actions&&<ExternalActions channel={actions} url={savedDramaUrl(actions.url,directoryUrls?.[actions.id])} favorite={favorites.includes(actions.id)} onFavorite={()=>favorite(actions.id)} onOpen={url=>launchExternal(actions,url)} onClose={close}/>}
 {active&&<Dialog title={active.title} onClose={close} wide full><Watch key={active.id} channel={active} related={relatedFor(active)} listTitle={groupLabel(active)} onSwitch={switchChannel} favorite={favorites.includes(active.id)} onFavorite={()=>favorite(active.id)} onClose={close} onVisit={()=>markRecent(active.id)} onToast={setToast}/></Dialog>}
 {layer?.type==='help'&&<Dialog title="TV 이용 도움말" onClose={close} wide><div className="modal-heading"><div><span className="eyebrow">A LITTLE HELP</span><h2>TV에서도 편안하게</h2></div><button className="icon-button" onClick={close} aria-label="닫기"><X/></button></div><div className="help-content"><div className="help-intro"><ShieldCheck size={30}/><div><h3>인증 화면이 반복되거나 영상이 안 보인다면</h3><p>외부 사이트의 인증과 영상 재생은 별개예요. 아래 순서로 확인해 주세요.</p></div></div><div className="help-steps"><section><span>1</span><div><h3>TV 브라우저를 최신 상태로</h3><p>설치된 브라우저와 Android System WebView의 업데이트를 확인하세요. 기기에 따라 업데이트 항목이 다를 수 있어요.</p></div></section><section><span>2</span><div><h3>쿠키와 JavaScript 허용</h3><p>브라우저 설정에서 쿠키·JavaScript·사이트 저장소를 허용하세요. 인증 관련 콘텐츠가 차단되고 있지 않은지도 확인해 주세요.</p></div></section><section><span>3</span><div><h3>원본 사이트에서 직접 확인</h3><p>방송 상세의 ‘원본 사이트 열기’로 접속해 인증을 완료하세요. 인증이 반복되면 무한 새로고침 대신 다른 지원 브라우저로 시도해 보세요.</p></div></section><section><span>4</span><div><h3>다른 경로 또는 휴대폰으로</h3><p>등록된 대체 경로를 선택하거나 QR 코드를 휴대폰으로 스캔하세요. 휴대폰에서 인증해도 TV의 인증이 풀리지는 않아요.</p></div></section></div><div className="notice"><strong>알아두세요</strong><p>집TV는 외부 사이트의 봇 차단을 해제하거나 인증을 대신하지 않아요. ‘TV 재생 확인’은 관리자가 실제 기기에서 확인한 기록이며, 이후 사이트 상황에 따라 달라질 수 있어요.</p></div></div></Dialog>}
 {layer?.type==='settings'&&<Dialog title="설정" onClose={close}><div className="modal-heading"><div><span className="eyebrow">SETTINGS</span><h2>설정</h2></div><button className="icon-button" onClick={close} aria-label="닫기"><X/></button></div><div className="settings-list"><button className="settings-item" autoFocus onClick={()=>{setTv(v=>!v);setToast(tv?'기본 화면으로 바꿨어요.':'TV 화면으로 바꿨어요.');}}><Tv size={22}/><span><strong>TV 화면 모드</strong><small>{tv?'켜짐 · 리모컨 방향키와 TV 크기에 맞춰요':'꺼짐 · PC·휴대폰 화면'}</small></span></button><button className="settings-item" onClick={()=>{setLayer({type:'help'});}}><ShieldCheck size={22}/><span><strong>TV 이용 도움말</strong><small>인증·재생 문제 해결</small></span></button><button className="settings-item" onClick={()=>setLayer({type:session.admin?'manage':'admin'})}><Settings size={22}/><span><strong>관리자 화면</strong><small>링크·IPTV·PIN 관리 (관리자 PIN)</small></span></button></div></Dialog>}
 {layer?.type==='admin'&&<Dialog title="관리자 접속" onClose={close}><PinForm admin onSuccess={s=>{setSession(s);setLayer({type:'manage'});}} onCancel={close}/></Dialog>}
 {layer?.type==='manage'&&session.admin&&<Dialog title="링크 및 설정 관리" onClose={close} wide><Manage channels={channels} onChange={load} onClose={close} onToast={setToast}/></Dialog>}
 {toast&&<div className="toast" role="status"><Check size={17}/>{toast}</div>}
 </div>;
}
