import {test} from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import {createTranslator} from '../server/translate.js';

test('configured translation fills only missing text and preserves human translations',async()=>{
 let calls=[];const server=http.createServer((req,res)=>{let raw='';req.on('data',x=>raw+=x);req.on('end',()=>{let input=JSON.parse(raw);calls.push(input);res.setHeader('Content-Type','application/json');res.end(JSON.stringify({translatedText:'Tafsiri: '+input.q}));});});
 await new Promise(r=>server.listen(0,'127.0.0.1',r));try{
 const t=createTranslator({TRANSLATE_URL:`http://127.0.0.1:${server.address().port}/translate`,NODE_ENV:'test'});
 const result=await t.missing({title:'Tomatoes',title_sw:'Nyanya',description:'Farm guide',description_sw:''},[['title','title_sw'],['description','description_sw']]);
 assert.equal(result.values.title_sw,'Nyanya');assert.equal(result.values.description_sw,'Tafsiri: Farm guide');assert.deepEqual(result.machineTranslated,['description_sw']);assert.equal(calls.length,1);assert.equal(calls[0].source,'en');assert.equal(calls[0].target,'sw');
 }finally{await new Promise(r=>server.close(r))}
});
test('translation failures preserve originals and do not invent translations',async()=>{
 const t=createTranslator({TRANSLATE_URL:'http://127.0.0.1:1/translate',NODE_ENV:'test'});let result=await t.missing({title:'Tomatoes',title_sw:''},[['title','title_sw']]);assert.equal(result.values.title_sw,'');assert.match(result.warning,/failed/);
 assert.throws(()=>createTranslator({TRANSLATE_URL:'http://example.test/translate',NODE_ENV:'production'}),/HTTPS/);
});
