import fs from 'node:fs';
import {transformSync} from '@babel/core';
import uiTextPlugin from './ui-text-plugin.js';
const entries={};
for(const file of ['src/main.jsx','src/lms.jsx','src/lms-extras.jsx','src/payments.jsx'])transformSync(fs.readFileSync(file,'utf8'),{filename:file,configFile:false,babelrc:false,parserOpts:{plugins:['jsx']},plugins:[[uiTextPlugin,{collectOnly:true,record:(key,text,sw,kind,location)=>{if(entries[key]&&entries[key].text!==text)throw new Error('UI key collision');entries[key]={text,sw:sw||entries[key]?.sw||'',kind:kind||entries[key]?.kind||'text',...(location?{location}:{})};}}]]});
fs.writeFileSync('src/ui-catalog.json',JSON.stringify(Object.entries(entries).map(([key,item])=>({key,...item})),null,2)+'\n');
console.log(`Collected ${Object.keys(entries).length} editable static UI strings.`);
