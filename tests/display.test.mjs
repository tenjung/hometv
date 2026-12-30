import {test} from 'node:test';
import assert from 'node:assert/strict';
import {displayMode,isTvAgent,keyboardOpen,savedTvByMistake} from '../shared/display.mjs';

const phone={tvMode:false,tvDevice:false,touch:true,shortSide:390};
test('phones use the mobile menu in either orientation; screen size and touch decide together',()=>{
 assert.equal(displayMode(phone),'mobile');
 assert.equal(displayMode({...phone,shortSide:820}),'desktop');
 assert.equal(displayMode({...phone,touch:false}),'desktop');
});
test('the saved TV choice wins, and a TV never falls into the phone layout',()=>{
 assert.equal(displayMode({...phone,tvMode:true}),'tv');
 assert.equal(displayMode({tvMode:false,tvDevice:true,touch:true,shortSide:540}),'desktop');
});
test('TV agents are recognised consistently',()=>{
 assert.ok(isTvAgent('Mozilla/5.0 (Linux; Android 14) HomeTVApp/1.1 AndroidTV'));
 assert.ok(isTvAgent('Mozilla/5.0 (Linux; Android 9; BRAVIA 4K)'));
 assert.ok(!isTvAgent('Mozilla/5.0 (Linux; Android 14; Pixel 6) Mobile HomeTVApp/1.1'));
});
test('only a field with a visibly reduced screen counts as an open keyboard',()=>{
 assert.ok(keyboardOpen({editing:true,height:500,fullHeight:844}));
 assert.ok(!keyboardOpen({editing:true,height:844,fullHeight:844}));
 assert.ok(!keyboardOpen({editing:false,height:500,fullHeight:844}));
 assert.ok(!keyboardOpen({editing:true,height:788,fullHeight:844}));
});
test('the phone app drops only the TV mode it saved by mistake, once',()=>{
 const app={agent:'Mozilla/5.0 (Linux; Android 14; Pixel 6) Mobile HomeTVApp/1.1',touch:true,shortSide:412,checked:false};
 assert.ok(savedTvByMistake(app));
 assert.ok(!savedTvByMistake({...app,checked:true}));
 assert.ok(!savedTvByMistake({...app,agent:'Mozilla/5.0 (Linux; Android 14) HomeTVApp/1.1 AndroidTV'}));
 assert.ok(!savedTvByMistake({...app,agent:'Mozilla/5.0 (Linux; Android 14; Pixel 6) Mobile'}));
 assert.ok(!savedTvByMistake({...app,touch:false,shortSide:540}));
});
