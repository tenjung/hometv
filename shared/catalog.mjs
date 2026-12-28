import {getOfficialChannel,SOLO_PAGE} from './playback.mjs';
// Evidence is bound to the exact site URL. Legacy TV verification is unrelated.
export function watchable(c){
 if(!c.visible)return false;
 const o=getOfficialChannel(c);
 let host='';try{host=new URL(c.url).hostname;}catch{return false;}
 // The iMBC desktop main channel ends its preview with a mandatory login.
 if(host==='onair.imbc.com'&&new URL(c.url).pathname==='/')return false;
 if(c.kind==='external'&&(c.category!=='vod'||/(^|\.)(kbs\.co\.kr|sbs\.co\.kr|ebs\.co\.kr|imbc\.com|jtbc\.co\.kr|tvchosun\.com|mbn\.co\.kr|yonhapnewstv\.co\.kr|youtube\.com|youtu\.be)$/.test(host)))return false;
 if(/(^|\.)(wavve\.com|tving\.com)$/.test(host))return false;
 if((o&&o.mode!=='full')||c.access==='login'||c.access==='subscription'||/^ott-/.test(c.id)||/로그인.*필요|이용권.*필요/.test(c.group||''))return false;
 if(c.kind==='external'&&c.category==='vod')return c.playbackCheck?.anonymous===true&&c.playbackCheck?.played===true&&c.playbackCheck?.url===c.url&&Number.isFinite(Date.parse(c.playbackCheck?.checkedAt));
 return true;
}
// Provider IDs observed in the configured playlists and their official channel pages.
// Keep this explicit: similar display names are insufficient evidence.
const providerIdentity={
 'KR5100001TH':'official:KBS:tv:KBS NEWS 24',
 'KRBD2400001XD':'official:YTN:tv', 'YTN.kr':'official:YTN:tv',
 'KRBD1400001ED':'official:Yonhap:tv', 'YonhapNewsTV.kr':'official:Yonhap:tv'
};
const officialPages={
 'https://www.youtube.com/@ytnnews24/live':'official:YTN:tv',
 'https://www.yonhapnewstv.co.kr/live':'official:Yonhap:tv'
};
function identities(c){
 const keys=[c.url].filter(Boolean).map(value=>{try{const u=new URL(value);u.hash='';u.pathname=u.pathname.replace(/\/$/,'')||'/';return 'url:'+u.href;}catch{return 'url:'+value;}});
 if(c.iptv?.tvgId){const id=c.iptv.tvgId.replace(/@[^@]+$/,'');keys.push('tvg:'+id);if(providerIdentity[id])keys.push(providerIdentity[id]);}
 if(officialPages[c.url])keys.push(officialPages[c.url]);
 const o=getOfficialChannel(c);
 if(o)keys.push(`official:${o.broadcaster}:${o.group}:${o.name}`);
 if(c.url===SOLO_PAGE)keys.push('official:SBS:tv:SBS Plus');
 // These two seeded links identify the same official MBC on-air page.
 if(['mbc','ext-mbc'].includes(c.id)&&/^https:\/\/onair\.imbc\.com\/?$/.test(c.url))keys.push('official:MBC:tv');
 return keys;
}
export function viewingCatalog(channels){
 const seen=new Set();return channels.filter(watchable).filter(c=>{const keys=identities(c);if(keys.some(k=>seen.has(k)))return false;keys.forEach(k=>seen.add(k));return true;});
}
export function menuGroup(c){return getOfficialChannel(c)?.group==='radio'?'radio':c.kind==='external'?'external':c.category==='live'?'tv':'home';}
export const mainMenus=[['home','홈'],['tv','TV'],['radio','라디오'],['external','외부 사이트'],['favorites','즐겨찾기']];
