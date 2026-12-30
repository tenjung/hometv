import {useEffect,useMemo,useRef,useState} from 'react';
import {connectBookmarks,type Bookmark,type BookmarkBridge} from '../shared/native-bookmarks.mjs';
import type {Channel} from './types';

export function useNativeBookmarks(){
 const [items,setItems]=useState<Bookmark[]>([]);
 const connection=useRef<ReturnType<typeof connectBookmarks>|null>(null);
 useEffect(()=>{
  const bridge=(window as Window&{HomeTVBookmarks?:BookmarkBridge}).HomeTVBookmarks;
  if(!bridge)return;
  const current=connectBookmarks(bridge,setItems);connection.current=current;
  const refresh=()=>current.refresh();
  window.addEventListener('pageshow',refresh);
  return()=>{current.dispose();connection.current=null;window.removeEventListener('pageshow',refresh);};
 },[]);
 const channels=useMemo<Channel[]>(()=>items.map((b,index)=>({
  ...b,subtitle:new URL(b.url).hostname,category:'vod',kind:'external',originalUrl:b.url,
  art:'custom',badge:'저장한 페이지',verified:false,visible:true,order:index,description:'상단 ☆에서 저장한 페이지',alternatives:[],revision:0,nativeBookmark:true
 })),[items]);
 return {channels,remove:(url:string)=>connection.current?.remove(url)};
}
