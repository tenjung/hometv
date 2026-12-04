import {test} from 'node:test';
import assert from 'node:assert/strict';
import {nextDramaUrl,savedDramaUrl} from '../shared/drama-links.mjs';

test('directory numbers increase one at a time without changing path or query',()=>{
 assert.equal(nextDramaUrl('https://yugiyu8.com/drama'),'https://yugiyu9.com/drama');
 assert.equal(nextDramaUrl('https://yugiyu9.com/drama'),'https://yugiyu10.com/drama');
 assert.equal(nextDramaUrl('https://wdwd16.com/bbs/ContentsList.php?idx=5'),'https://wdwd17.com/bbs/ContentsList.php?idx=5');
 for(const url of ['https://example16.com/drama','https://yugiyu8.com.evil.com/drama','http://wdwd16.com/','https://user:pass@wdwd16.com/','https://wdwd16.com:444/','bad'])assert.equal(nextDramaUrl(url),null);
});
test('saved addresses must belong to the same directory and preserve the requested page',()=>{
 const base='https://yugiyu8.com/drama';
 assert.equal(savedDramaUrl(base,'https://yugiyu10.com/drama'),'https://yugiyu10.com/drama');
 for(const saved of [null,{},'https://yugiyu7.com/drama','https://wdwd17.com/drama','https://yugiyu9.com/other','https://yugiyu9.com/drama?ad=1','https://example.com/'])assert.equal(savedDramaUrl(base,saved),base);
});
