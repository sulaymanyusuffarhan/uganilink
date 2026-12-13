import {test} from 'node:test';
import assert from 'node:assert/strict';
import {transformSync} from '@babel/core';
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

test('catalogued interface strings have Kiswahili translations or are unchanged names',()=>{const unchanged=new Set(['ugani','link','TANZANIA','Kiswahili','PDF','English, Kiswahili']);assert.deepEqual(catalog.filter(x=>x.kind!=='link'&&!sw[x.text]&&!x.sw&&!unchanged.has(x.text)).map(x=>x.text),[])});
