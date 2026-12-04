export function isTvDevice(){
 return /Android.*(TV|BRAVIA|AFT|SHIELD)|GoogleTV|AndroidTV/i.test(navigator.userAgent)||document.documentElement.classList.contains('hometv-lite');
}
export function instantNavigation(){
 return isTvDevice()||document.documentElement.classList.contains('tv-mode')||window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}
export function revealFocus(el:HTMLElement){
 const rect=el.getBoundingClientRect();
 const track=el.closest('.gtv-track,.channel-strip')?.getBoundingClientRect();
 const left=Math.max(0,track?.left??0),right=Math.min(innerWidth,track?.right??innerWidth);
 if(rect.top>=0&&rect.bottom<=innerHeight&&rect.left>=left&&rect.right<=right)return;
 el.scrollIntoView({block:'nearest',inline:'nearest',behavior:instantNavigation()?'instant':'smooth'});
}
