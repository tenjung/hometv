import {menuGroup,watchable} from './catalog.mjs';

export const adminCategories=[['all','전체'],['tv','TV'],['radio','라디오'],['external','외부 사이트'],['home','다시보기/기타']];
export const adminStatuses=[['all','전체'],['eligible','표시 대상'],['hidden','직접 숨김'],['excluded','조건 제외']];

export function adminStatus(channel){
 if(!channel.visible)return 'hidden';
 return watchable(channel)?'eligible':'excluded';
}

export function adminCategoryCounts(channels){
 const counts={all:channels.length,tv:0,radio:0,external:0,home:0};
 for(const channel of channels)counts[menuGroup(channel)]++;
 return counts;
}

export function filterAdminChannels(channels,{category='all',status='all',query=''}={}){
 const term=query.trim().toLocaleLowerCase('ko');
 return channels.filter(channel=>(category==='all'||menuGroup(channel)===category)
  &&(status==='all'||adminStatus(channel)===status)
  &&(!term||[channel.title,channel.url,channel.originalUrl,...(channel.alternatives||[]).map(a=>a.url)]
   .some(value=>(value||'').toLocaleLowerCase('ko').includes(term))));
}

// Keep the same row when possible; otherwise prefer its next surviving neighbour.
export function adminReturnId(previousIds,anchorId,currentIds){
 const remaining=new Set(currentIds);
 if(remaining.has(anchorId))return anchorId;
 const index=previousIds.indexOf(anchorId);
 const candidates=index<0?previousIds:[...previousIds.slice(index+1),...previousIds.slice(0,index).reverse()];
 return candidates.find(id=>remaining.has(id))||currentIds[0]||null;
}
