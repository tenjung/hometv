import {useEffect,useRef,useState} from 'react';
import {ExternalLink,Heart,LoaderCircle,QrCode,X} from 'lucide-react';
import {Dialog,validHttps} from './lib';
import type {Channel} from './types';

export function ExternalActions({channel,url,favorite,onFavorite,onOpen,onClose}:{channel:Channel;url:string;favorite:boolean;onFavorite:()=>void;onOpen:(url:string)=>void;onClose:()=>void}){
 const favoriteButton=useRef<HTMLButtonElement>(null),qrPanel=useRef<HTMLDivElement>(null);
 useEffect(()=>{favoriteButton.current?.focus({preventScroll:true});},[]);
 const [showQr,setShowQr]=useState(false),[qr,setQr]=useState(''),[error,setError]=useState(''),[retry,setRetry]=useState(0);
 useEffect(()=>{if(qr){qrPanel.current?.focus({preventScroll:true});qrPanel.current?.scrollIntoView({block:'nearest'});}},[qr]);
 const alternatives=channel.alternatives.filter((a,i,list)=>validHttps(a.url)&&a.url!==url&&list.findIndex(b=>b.url===a.url)===i);
 useEffect(()=>{
  if(!showQr)return;
  let alive=true;setError('');setQr('');
  import('qrcode').then(({default:QRCode})=>QRCode.toDataURL(url,{width:240,margin:2,errorCorrectionLevel:'M'}))
   .then(data=>{if(alive)setQr(data);}).catch(()=>{if(alive)setError('QR 코드를 만들지 못했어요. 다시 시도해 주세요.');});
  return()=>{alive=false;};
 },[showQr,url,retry]);
 function returnFocus(){return Array.from(document.querySelectorAll<HTMLElement>('#main-content .gtv-tile')).find(el=>el.dataset.channelId===channel.id)||document.getElementById('main-content');}
 return <Dialog title={`${channel.title} 더 보기`} onClose={onClose} returnFocus={returnFocus} className={'external-actions-dialog'+(showQr?' has-qr':'')}>
  <div className={'external-actions'+(showQr?' has-qr':'')}>
   <div className="external-actions-head"><div><h2>{channel.title}</h2><p>{new URL(url).hostname}</p></div><button className="icon-button" onClick={onClose} aria-label="닫기"><X/></button></div>
   <div className="external-action-list">
    <button className="secondary" ref={favoriteButton} aria-pressed={favorite} onClick={onFavorite}><Heart size={20} fill={favorite?'currentColor':'none'}/>{favorite?'즐겨찾기 해제':'즐겨찾기 추가'}</button>
    {alternatives.length>0&&<div className="external-alternatives"><h3>등록된 대체 주소</h3>{alternatives.map(a=><button key={a.url} className="secondary" onClick={()=>onOpen(a.url)}><ExternalLink size={20}/><span>{a.title||'대체 주소'}<small>{new URL(a.url).hostname}</small></span></button>)}</div>}
    <button className="secondary" aria-expanded={showQr} aria-controls="external-qr" onClick={()=>setShowQr(v=>!v)}><QrCode size={20}/>{showQr?'QR 코드 접기':'휴대폰으로 열기 QR'}</button>
   </div>
   {showQr&&<div id="external-qr" className="external-qr" ref={qrPanel} tabIndex={0} role="region" aria-label="휴대폰으로 열기 QR 코드" aria-live="polite">{qr?<><img src={qr} width="200" height="200" alt={`${channel.title} 사이트 QR 코드`}/><p>휴대폰 카메라로 스캔해 사이트를 여세요.</p></>:error?<><p role="alert">{error}</p><button className="secondary" onClick={()=>setRetry(v=>v+1)}>다시 시도</button></>:<><LoaderCircle className="spin" size={24}/><p>QR 코드 준비 중</p></>}</div>}
  </div>
 </Dialog>;
}
