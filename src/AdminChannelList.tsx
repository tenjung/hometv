import {useLayoutEffect,useMemo,useRef,useState} from 'react';
import {Download,Pencil,Plus,Search,Trash2,X} from 'lucide-react';
import {adminCategories,adminCategoryCounts,adminReturnId,adminStatus,adminStatuses,filterAdminChannels,type AdminCategory,type AdminStatus} from '../shared/admin-catalog.mjs';
import {menuGroup} from '../shared/catalog.mjs';
import type {Channel} from './types';

type Position={id:string;ids:string[];top:number;offset:number;action:'edit'|'delete'|'add'};
export function AdminChannelList({channels,active,editing,busy,onEdit,onAdd,onDelete,onBackup}:{channels:Channel[];active:boolean;editing:boolean;busy:boolean;onEdit:(c:Channel)=>void;onAdd:()=>void;onDelete:(c:Channel)=>Promise<boolean>;onBackup:()=>void}){
 const [category,setCategory]=useState<AdminCategory>('all'),[query,setQuery]=useState(''),[status,setStatus]=useState<AdminStatus>('all');
 const [remove,setRemove]=useState<string|null>(null),[notice,setNotice]=useState(''),[restoreVersion,setRestoreVersion]=useState(0);
 const root=useRef<HTMLDivElement>(null),heading=useRef<HTMLParagraphElement>(null),add=useRef<HTMLButtonElement>(null);
 const position=useRef<Position|null>(null),restoreReady=useRef(false),wasEditing=useRef(editing);
 const counts=useMemo(()=>adminCategoryCounts(channels),[channels]);
 const filtered=useMemo(()=>filterAdminChannels(channels,{category,status,query}),[channels,category,status,query]);
 const categoryName=(c:Channel)=>adminCategories.find(([id])=>id===menuGroup(c))![1];

 function capture(id:string,action:Position['action']){
  const dialog=root.current?.closest('dialog');
  const row=Array.from(root.current?.querySelectorAll<HTMLElement>('[data-admin-id]')||[]).find(el=>el.dataset.adminId===id);
  position.current={id,ids:filtered.map(c=>c.id),top:dialog?.scrollTop||0,offset:row&&dialog?row.getBoundingClientRect().top-dialog.getBoundingClientRect().top:0,action};
  restoreReady.current=false;
 }
 function reset(){setCategory('all');setQuery('');setStatus('all');setRemove(null);setNotice('');}
 async function destroy(c:Channel){
  capture(c.id,'delete');
  if(await onDelete(c)){setRemove(null);restoreReady.current=true;setRestoreVersion(v=>v+1);}
  else position.current=null;
 }

 useLayoutEffect(()=>{
  const entered=!wasEditing.current&&editing;
  if(wasEditing.current&&!editing)restoreReady.current=true;
  wasEditing.current=editing;
  const saved=position.current,dialog=root.current?.closest('dialog');
  if(!saved||!dialog)return;
  if(editing){if(entered){dialog.scrollTop=0;dialog.querySelector<HTMLInputElement>('.editor input')?.focus({preventScroll:true});}return;}
  if(!active||busy||!restoreReady.current)return;
  const moved=saved.id&&!filtered.some(c=>c.id===saved.id)?channels.find(c=>c.id===saved.id):null;
  const message=moved?`${moved.title} 항목은 현재 검색·필터 조건에서 제외됐어요. ${categoryName(moved)} 분류에서 조건을 해제해 확인할 수 있어요.`:'';
  if(notice!==message){setNotice(message);return;}
  dialog.scrollTop=saved.top;
  const id=adminReturnId(saved.ids,saved.id,filtered.map(c=>c.id));
  const row=Array.from(root.current?.querySelectorAll<HTMLElement>('[data-admin-id]')||[]).find(el=>el.dataset.adminId===id);
  if(saved.action==='add')add.current?.focus({preventScroll:true});
  else if(row){
   dialog.scrollTop+=row.getBoundingClientRect().top-dialog.getBoundingClientRect().top-saved.offset;
   row.querySelector<HTMLButtonElement>(`[data-admin-action="${saved.action}"]`)?.focus({preventScroll:true});
  }else heading.current?.focus({preventScroll:true});
  position.current=null;restoreReady.current=false;
 },[active,editing,busy,filtered,channels,notice,restoreVersion]);

 return <div ref={root} hidden={!active} className="admin-channel-list">
  <div className="manage-toolbar"><div><h3>우리집 시청 목록 <span>{channels.length}</span></h3><p>링크는 모든 기기에 공유되고, 즐겨찾기는 기기별로 저장돼요.</p></div><div>
   <button className="icon-button" onClick={onBackup} aria-label="링크 목록 JSON 다운로드"><Download size={18}/></button>
   <button ref={add} className="primary" disabled={busy} onClick={()=>{capture('','add');onAdd();}}><Plus size={17}/>링크 추가</button>
  </div></div>
  <div className="admin-categories" role="group" aria-label="시청 목록 카테고리">{adminCategories.map(([id,label])=><button key={id} disabled={busy} aria-pressed={category===id} onClick={()=>{setCategory(id);setRemove(null);setNotice('');}}>{label}<span>{counts[id]}</span></button>)}</div>
  <div className="admin-filters">
   <label className="admin-search"><Search size={18}/><input aria-label="시청 목록 제목·주소 검색" placeholder="제목·주소 검색" value={query} disabled={busy} onChange={e=>{setQuery(e.target.value);setRemove(null);setNotice('');}}/>{query&&<button className="icon-button" disabled={busy} onClick={()=>setQuery('')} aria-label="목록 검색 지우기"><X size={16}/></button>}</label>
   <label className="admin-status-filter">표시 상태<select aria-label="표시 상태" value={status} disabled={busy} onChange={e=>{setStatus(e.target.value as AdminStatus);setRemove(null);setNotice('');}}>{adminStatuses.map(([id,label])=><option key={id} value={id}>{label}</option>)}</select></label>
  </div>
  <p ref={heading} tabIndex={-1} className="admin-result-count" role="status">검색 결과 {filtered.length}개 / 전체 {channels.length}개</p>
  {notice&&<p className="admin-list-notice" role="status">{notice}</p>}
  {filtered.length?<div className="admin-list">{filtered.map(c=>{
   const state=adminStatus(c);
   return <div className={'admin-row '+(state==='hidden'?'hidden-row':'')} key={c.id} data-admin-id={c.id}>
    <span className={'admin-logo art-'+c.art}>{c.art==='solo'?'SOLO':c.art==='sbs'?'SBS':c.art==='kbs'?'KBS':c.art==='ebs'?'EBS':c.art==='mbc'?'MBC':'TV'}</span>
    <div className="admin-row-copy"><strong>{c.title}</strong><span>{categoryName(c)} · {c.kind==='external'?'웹페이지':'내부 재생'} · 순서 {c.order}</span><small className={'admin-state '+state}>{adminStatuses.find(([id])=>id===state)![1]}</small></div>
    {remove===c.id?<div className="delete-confirm"><span>삭제할까요?</span><button className="danger-button" disabled={busy} onClick={()=>void destroy(c)}>삭제</button><button className="text-button" disabled={busy} onClick={()=>setRemove(null)}>취소</button></div>:<div className="row-actions">
     <button className="icon-button" disabled={busy} data-admin-action="edit" onClick={()=>{capture(c.id,'edit');onEdit(c);}} aria-label={`${c.title} 수정`}><Pencil size={17}/></button>
     <button className="icon-button" disabled={busy} data-admin-action="delete" onClick={()=>setRemove(c.id)} aria-label={`${c.title} 삭제`}><Trash2 size={17}/></button>
    </div>}
   </div>;
  })}</div>:<div className="empty-state"><Search/><h3>조건에 맞는 항목이 없어요</h3><p>카테고리·검색어·표시 상태를 바꿔 다시 찾아보세요.</p><button className="secondary" onClick={reset}>검색 조건 초기화</button></div>}
  <div className="notice"><strong>표시 대상과 실제 시청은 다를 수 있어요</strong><p>표시 대상은 시청 목록의 표시 조건을 통과한 항목이에요. 같은 채널의 중복 정리나 사이트의 실제 접속·재생 결과는 별도로 확인해 주세요.</p></div>
 </div>;
}
