export type Bookmark={id:string;title:string;url:string};
export function validBookmarkUrl(value:string):boolean;
export type BookmarkBridge={postMessage:(message:string)=>void;addEventListener:(type:'message',listener:(event:{data:string})=>void)=>void;removeEventListener:(type:'message',listener:(event:{data:string})=>void)=>void};
export function parseBookmarks(value:unknown):Bookmark[];
export function connectBookmarks(bridge:BookmarkBridge,onChange:(items:Bookmark[])=>void):{refresh:()=>void;remove:(url:string)=>void;dispose:()=>void};
