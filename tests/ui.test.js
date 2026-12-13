import {test} from 'node:test';
import assert from 'node:assert/strict';
import {transformSync} from '@babel/core';
import fs from 'node:fs';
import uiTextPlugin,{keyFor} from '../scripts/ui-text-plugin.js';
import {configureUiText,uiText,uiLink,sw} from '../src/ui-text.js';
import catalog from '../src/ui-catalog.json' with {type:'json'};

test('static interface text is editable and options retain stable values',()=>{
 const result=transformSync('const C=()=> <><option>English</option><p>Find an expert</p></>;', {configFile:false,babelrc:false,parserOpts:{plugins:['jsx']},plugins:[uiTextPlugin]}).code;
 assert.match(result,/value="English"/);assert.match(result,/__uiText/);
 const key=keyFor('Find an expert');configureUiText('SW',{});assert.equal(uiText(key,'Find an expert'),'Tafuta mtaalamu');
 configureUiText('SW',{[key]:'Pata mshauri'});assert.equal(uiText(key,'Find an expert'),'Pata mshauri');
 configureUiText('EN',{});assert.equal(uiText(key,'Find an expert'),'Find an expert');
});
test('catalogued links can be overridden without changing route defaults',()=>{
 const compiled=transformSync('const C=()=> <a href="/courses">Courses</a>;', {configFile:false,babelrc:false,parserOpts:{plugins:['jsx']},plugins:[uiTextPlugin]}).code;assert.match(compiled,/__uiLink/);
 const key=keyFor('/courses','link');configureUiText('EN',{[key]:'/learning'});assert.equal(uiLink(key,'/courses'),'/learning');configureUiText('EN',{});assert.equal(uiLink(key,'/courses'),'/courses');
});
test('bilingual course labels use their curated Kiswahili fallback',()=>{
 configureUiText('SW',{});assert.equal(uiText(keyFor('Course details'),'Course details','Maelezo ya kozi'),'Maelezo ya kozi');
});

test('catalogued interface strings have Kiswahili translations or are unchanged names',()=>{const unchanged=new Set(['ugani','link','TANZANIA','Kiswahili','PDF','English, Kiswahili']);assert.deepEqual(catalog.filter(x=>!x.kind?.includes('link')&&!sw[x.text]&&!x.sw&&!unchanged.has(x.text)).map(x=>x.text),[])});

test('separate occurrences can be edited independently with legacy fallback',()=>{
 const records=[];const source='const C=()=> <><p>Repeated</p><p>Repeated</p></>;';
 transformSync(source,{filename:'src/example.jsx',configFile:false,babelrc:false,parserOpts:{plugins:['jsx']},plugins:[[uiTextPlugin,{collectOnly:true,record:(key,text,sw,kind,location)=>records.push({key,text,kind,location})}]]});
 const elements=records.filter(r=>r.kind==='element-text');assert.equal(elements.length,2);assert.notEqual(elements[0].key,elements[1].key);
 const legacy=keyFor('Repeated');configureUiText('EN',{[legacy]:'Old shared text',[elements[0].key]:'First only'});
 assert.equal(uiText(elements[0].key,'Repeated','',legacy),'First only');assert.equal(uiText(elements[1].key,'Repeated','',legacy),'Old shared text');
});

test('generated occurrence keys match keys in transformed source',()=>{
 const compiled=transformSync(fs.readFileSync('src/payments.jsx','utf8'),{filename:'src/payments.jsx',configFile:false,babelrc:false,parserOpts:{plugins:['jsx']},plugins:[uiTextPlugin]}).code;
 const keys=catalog.filter(x=>x.location?.startsWith('payments.jsx:')).map(x=>x.key);
 assert.ok(keys.length>0);for(const key of keys)assert.ok(compiled.includes(key),key);
});
