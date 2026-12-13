import {test} from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import net from 'node:net';
import {spawn} from 'node:child_process';
import {mkdtempSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import path from 'node:path';

test('machine-generated course translations require confirmation before review',async()=>{
 const dir=mkdtempSync(path.join(tmpdir(),'ugani-translation-'));
 const service=http.createServer((req,res)=>{let raw='';req.on('data',c=>raw+=c);req.on('end',()=>{let d=JSON.parse(raw);res.setHeader('content-type','application/json');res.end(JSON.stringify({translatedText:'Kiswahili: '+d.q}));});});await new Promise(r=>service.listen(0,'127.0.0.1',r));
 const port=await new Promise(resolve=>{let s=net.createServer();s.listen(0,'127.0.0.1',()=>{let p=s.address().port;s.close(()=>resolve(p));});});
 const proc=spawn(process.execPath,['server/index.js'],{env:{...process.env,NODE_ENV:'test',DATABASE_URL:'',DB_PATH:path.join(dir,'db.sqlite'),UPLOAD_DIR:path.join(dir,'uploads'),PORT:String(port),TRANSLATE_URL:`http://127.0.0.1:${service.address().port}/translate`},stdio:['ignore','pipe','pipe']});
 try{
  await new Promise((resolve,reject)=>{let timeout=setTimeout(()=>reject(Error('Startup timed out')),15000);proc.stdout.on('data',x=>{if(String(x).includes('API listening')){clearTimeout(timeout);resolve()}});proc.on('exit',()=>{clearTimeout(timeout);reject(Error('Server exited'))});});
  const api=async(route,method='GET',body,cookie)=>{let r=await fetch(`http://127.0.0.1:${port}/api`+route,{method,headers:{...(body?{'content-type':'application/json'}:{}),...(cookie?{cookie}:{})},...(body?{body:JSON.stringify(body)}:{})});return {status:r.status,data:await r.json(),cookie:r.headers.get('set-cookie')?.split(';')[0]};};
  let trainer=await api('/login','POST',{email:'trainer@demo.uganilink.local',password:'DemoPass123!'}),cookie=trainer.cookie;
  let course=await api('/lms/courses','POST',{title:'Tomatoes'},cookie),id=course.data.id;
  let saved=await api(`/lms/courses/${id}`,'PATCH',{title:'Tomatoes',description:'Learn about tomato production basics.',objectives:'Learn about growing crops.',audience:'Farmers'},cookie);assert.ok(saved.data.machineTranslated.includes('title_sw'));
  let details=await api(`/lms/courses/${id}`,'GET',null,cookie);assert.equal(details.data.course.translation_source,'machine');assert.match(details.data.course.title_sw,/^Kiswahili:/);
  assert.equal((await api(`/lms/courses/${id}/status`,'POST',{status:'review'},cookie)).status,400);
  let reviewed=await api(`/lms/courses/${id}`,'PATCH',{translation_reviewed:true},cookie);assert.equal(reviewed.status,200);
  let section=await api(`/lms/courses/${id}/sections`,'POST',{title:'Introduction'},cookie),lesson=await api(`/lms/courses/${id}/sections/${section.data.id}/lessons`,'POST',{title:'First lesson'},cookie);assert.ok(section.data.machineTranslated.includes('title_sw'));
  saved=await api(`/lms/courses/${id}/lessons/${lesson.data.id}`,'PATCH',{title:'First lesson',body:'Learning material.'},cookie);assert.ok(saved.data.machineTranslated.includes('body_sw'));
  assert.equal((await api(`/lms/courses/${id}/status`,'POST',{status:'review'},cookie)).status,400);
  await api(`/lms/courses/${id}/lessons/${lesson.data.id}`,'PATCH',{translation_reviewed:true},cookie);
  assert.equal((await api(`/lms/courses/${id}/status`,'POST',{status:'review'},cookie)).status,400);
  let details2=await api(`/lms/courses/${id}`,'GET',null,cookie);const sectionSw=details2.data.sections[0].title_sw;
  await api(`/lms/courses/${id}/sections/${section.data.id}`,'PATCH',{title:'Introduction',title_sw:sectionSw,translation_reviewed:true},cookie);
  const quiz=await api(`/lms/courses/${id}/lessons/${lesson.data.id}/quiz`,'POST',{question:'What is soil?',options:['A growing medium','A fruit'],correct_index:0},cookie);assert.equal(quiz.status,201);assert.ok(quiz.data.machineTranslated.includes('question_sw'));
  assert.equal((await api(`/lms/courses/${id}/status`,'POST',{status:'review'},cookie)).status,400);
  let q=(await api(`/lms/courses/${id}/lessons/${lesson.data.id}/quiz`,'GET',null,cookie)).data.questions[0];assert.match(q.question_sw,/^Kiswahili:/);assert.equal(q.options_sw.length,2);
  assert.equal((await api(`/lms/courses/${id}/lessons/${lesson.data.id}/quiz/${q.id}`,'PATCH',{...q,translation_reviewed:true},cookie)).status,200);
  assert.equal((await api(`/lms/courses/${id}/status`,'POST',{status:'review'},cookie)).status,200);
  const admin=await api('/login','POST',{email:'admin@demo.uganilink.local',password:'DemoPass123!'});
  const farmer=await api('/login','POST',{email:'farmer@demo.uganilink.local',password:'DemoPass123!'});
  assert.equal((await api('/site-content/translate','POST',{value:'Soil',source:'en',target:'sw'},farmer.cookie)).status,403);
  const suggestion=await api('/site-content/translate','POST',{value:'Soil',source:'en',target:'sw'},admin.cookie);assert.equal(suggestion.data.suggestion,'Kiswahili: Soil');
  assert.equal((await api('/site-content?language=sw')).data.items.some(x=>x.value==='Kiswahili: Soil'),false);
  assert.equal((await api('/site-content','PUT',{key:'linkel.123',language:'en',value:'javascript:alert(1)'},admin.cookie)).status,400);
  assert.equal((await api('/site-content','PUT',{key:'navlink.about',language:'en',value:'//evil.test'},admin.cookie)).status,400);
 }finally{proc.kill();await new Promise(r=>service.close(r));rmSync(dir,{recursive:true,force:true});}
});
