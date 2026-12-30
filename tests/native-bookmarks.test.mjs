import {test} from 'node:test';
import assert from 'node:assert/strict';
import {parseBookmarks,connectBookmarks} from '../shared/native-bookmarks.mjs';

test('legacy native bookmarks preserve exact page URLs and reject unsafe or malformed entries',()=>{
 const url='https://example.org/video/작품?episode=2#player';
 const bookmarks=parseBookmarks([{title:'작품 2회',url},{title:'중복',url},{title:'',url:'http://example.org/'},
  {title:'bad',url:'javascript:alert(1)'},{title:'bad',url:'file:///etc/passwd'},{title:'bad',url:'https://name:password@example.org/'},null,{url}]);
 assert.equal(bookmarks.length,2);
 assert.equal(bookmarks[0].url,url);
 assert.equal(bookmarks[0].title,'작품 2회');
 assert.notEqual(bookmarks[0].id,'example');
 assert.equal(bookmarks[1].title,'http://example.org/');
 assert.deepEqual(parseBookmarks({}),[]);
});

test('bridge reads existing bookmarks, updates on native changes, and removes by exact URL',()=>{
 const sent=[],listeners=new Set(),updates=[];
 const bridge={postMessage:data=>sent.push(JSON.parse(data)),addEventListener:(_,f)=>listeners.add(f),removeEventListener:(_,f)=>listeners.delete(f)};
 const connection=connectBookmarks(bridge,items=>updates.push(items));
 const receive=data=>listeners.forEach(f=>f({data}));
 assert.deepEqual(sent,[{type:'list'}]);
 const url='https://example.org/video/2?x=1';
 receive(JSON.stringify([{title:'저장한 작품',url}]));
 assert.equal(updates[0][0].url,url);
 receive('bad JSON');receive('{}');assert.equal(updates.length,1);
 connection.remove(url);assert.deepEqual(sent[1],{type:'remove',url});
 receive('[]');assert.deepEqual(updates[1],[]);
 connection.refresh();assert.deepEqual(sent[2],{type:'list'});
 connection.dispose();assert.equal(listeners.size,0);
});
