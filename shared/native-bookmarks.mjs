// Native bookmarks are device-local page URLs, separate from catalog channel IDs.
export function validBookmarkUrl(value){
 try{const url=new URL(value);return ['https:','http:'].includes(url.protocol)&&!url.username&&!url.password;}catch{return false;}
}
export function parseBookmarks(value){
 if(!Array.isArray(value))return [];
 const seen=new Set();
 return value.flatMap(item=>{
  if(!item||typeof item.url!=='string'||typeof item.title!=='string')return [];
  if(!validBookmarkUrl(item.url)||seen.has(item.url))return [];
  seen.add(item.url);
  return [{id:'bookmark:'+encodeURIComponent(item.url),title:item.title.trim()||item.url,url:item.url}];
 });
}

export function connectBookmarks(bridge,onChange){
 const receive=event=>{try{const items=JSON.parse(event.data);if(Array.isArray(items))onChange(parseBookmarks(items));}catch{/* Ignore invalid bridge messages. */}};
 bridge.addEventListener('message',receive);
 const refresh=()=>bridge.postMessage(JSON.stringify({type:'list'}));
 refresh();
 return {refresh,remove:url=>bridge.postMessage(JSON.stringify({type:'remove',url})),dispose:()=>bridge.removeEventListener('message',receive)};
}
