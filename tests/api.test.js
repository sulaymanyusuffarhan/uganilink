import {test,before,after} from 'node:test';
import assert from 'node:assert/strict';
import {spawn} from 'node:child_process';
import {mkdtempSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import path from 'node:path';
import net from 'node:net';
import {SMTPServer} from 'smtp-server';
let proc,dir,base,smtp,mails=[];
async function request(url,method='GET',body,cookie){let res=await fetch(base+url,{method,headers:{...(body?{'content-type':'application/json'}:{}),...(cookie?{cookie}:{})},...(body?{body:JSON.stringify(body)}:{})});return {status:res.status,data:await res.json(),cookie:res.headers.get('set-cookie')?.split(';')[0]};}
before(async()=>{smtp=new SMTPServer({disabledCommands:['STARTTLS','AUTH'],onData(stream,session,callback){let body='';stream.on('data',chunk=>body+=chunk);stream.on('end',()=>{mails.push(body);callback()})}});await new Promise(r=>smtp.listen(0,'127.0.0.1',r));dir=mkdtempSync(path.join(tmpdir(),'uganilink-test-'));let port=await new Promise((resolve,reject)=>{let s=net.createServer();s.listen(0,'127.0.0.1',()=>{let p=s.address().port;s.close(()=>resolve(p))});s.on('error',reject)});base=`http://127.0.0.1:${port}/api`;proc=spawn(process.execPath,['server/index.js'],{env:{...process.env,PORT:String(port),DB_PATH:path.join(dir,'test.db'),NODE_ENV:'test',DEMO_MODE:'true',UPLOAD_DIR:path.join(dir,'uploads'),SMTP_HOST:'127.0.0.1',SMTP_ALLOW_INSECURE:'true',SMTP_PORT:String(smtp.server.address().port),SMTP_FROM:'no-reply@example.test',APP_URL:'http://localhost:5173'},stdio:['ignore','pipe','pipe']});await new Promise((resolve,reject)=>{let timer=setTimeout(()=>reject(Error('Server startup timed out')),15000);proc.stdout.on('data',d=>{if(String(d).includes('API listening')){clearTimeout(timer);resolve()}});proc.on('exit',code=>{clearTimeout(timer);reject(Error('Server exited '+code))})})});
after(async()=>{proc?.kill();await new Promise(r=>smtp.close(r));if(dir)rmSync(dir,{recursive:true,force:true})});
test('public content is searchable and demo labelled',async()=>{let r=await request('/content?type=learning&q=tomato');assert.equal(r.status,200);assert.ok(r.data.items.length);assert.ok(r.data.items.every(x=>x.demo===1));});
test('registration validates and cannot grant elevated roles',async()=>{let invalid=await request('/register','POST',{name:'A',email:'bad',password:'short'});assert.equal(invalid.status,400);let r=await request('/register','POST',{name:'Test Farmer',email:'test@example.org',password:'safePassword123',role:'admin'});assert.equal(r.status,201);let me=await request('/me','GET',null,r.cookie);assert.equal(me.data.user.role,'farmer');let denied=await request('/content/1','PATCH',{status:'archived'},r.cookie);assert.equal(denied.status,403);});
test('authorization, workflow, demo safeguards and session logout',async()=>{assert.equal((await request('/dashboard')).status,401);let farmer=await request('/login','POST',{email:'farmer@demo.uganilink.local',password:'DemoPass123!'});assert.equal(farmer.status,200);assert.equal((await request('/registrations','POST',{contentId:5},farmer.cookie)).status,400);assert.equal((await request('/questions','POST',{expertId:1,subject:'Leaves',body:'What is happening to my leaves?'},farmer.cookie)).status,400);let admin=await request('/login','POST',{email:'admin@demo.uganilink.local',password:'DemoPass123!'});assert.equal(admin.status,200);assert.equal((await request('/experts/1','PATCH',{verified:true},admin.cookie)).status,400);let create=await request('/content','POST',{type:'training',title:'New training',description:'A real training description.'},admin.cookie);assert.equal(create.status,201);let dashboard=await request('/dashboard','GET',null,admin.cookie);let draft=dashboard.data.content.find(c=>c.title==='New training');assert.equal(draft.status,'draft');assert.equal((await request('/content?type=training&q=New%20training')).data.items.length,0);assert.equal((await request('/content/'+draft.id,'PATCH',{status:'published'},admin.cookie)).status,200);assert.equal((await request('/registrations','POST',{contentId:draft.id},farmer.cookie)).status,201);assert.equal((await request('/registrations','POST',{contentId:draft.id},farmer.cookie)).status,409);assert.equal((await request('/logout','POST',{},farmer.cookie)).status,200);assert.equal((await request('/dashboard','GET',null,farmer.cookie)).status,401);});

test('CMS authorization and verified expert application flow',async()=>{
 const farmer=await request('/register','POST',{name:'Expert Candidate',email:'candidate@example.org',password:'safePassword123'});
 const admin=await request('/login','POST',{email:'admin@demo.uganilink.local',password:'DemoPass123!'});
 assert.equal((await request('/site-content','PUT',{key:'home.title',language:'sw',value:'Kilimo bora'},farmer.cookie)).status,403);
 assert.equal((await request('/site-content','PUT',{key:'home.title',language:'sw',value:'Kilimo bora'},admin.cookie)).status,200);
 assert.equal((await request('/site-content?language=sw')).data.items.find(x=>x.key==='home.title').value,'Kilimo bora');
 assert.equal((await request('/site-content','PUT',{key:'link.abc',language:'en',value:'javascript:alert(1)'},admin.cookie)).status,400);
 assert.equal((await request('/site-content','PUT',{key:'link.abc',language:'en',value:'/courses'},admin.cookie)).status,200);
 assert.equal((await request('/site-content','DELETE',{key:'link.abc',language:'en'},admin.cookie)).status,200);

 assert.equal((await request('/expert-application','POST',{specialty:'Crop production',region:'Morogoro',qualification:'Agriculture degree',languages:'Kiswahili',experience:'10 years'},farmer.cookie)).status,200);
 let entries=(await request('/experts?q=crop')).data.items;let expert=entries.find(x=>x.name==='Expert Candidate');assert.equal(expert.verified,0);
 assert.equal((await request('/questions','POST',{expertId:expert.id,subject:'Tomatoes',body:'What should I do about these leaves?'},farmer.cookie)).status,400);
 assert.equal((await request('/experts/'+expert.id,'PATCH',{verified:true},admin.cookie)).status,200);
 assert.equal((await request('/me','GET',null,farmer.cookie)).data.user.role,'expert');
 assert.equal((await request('/expert-application','POST',{specialty:'Crop production',region:'Morogoro',qualification:'Agriculture degree',languages:'Kiswahili'},farmer.cookie)).status,200);
 assert.equal((await request('/experts?q=crop')).data.items.find(x=>x.id===expert.id).verified,0);
});
test('upload controls and publication visibility',async()=>{
 const admin=await request('/login','POST',{email:'admin@demo.uganilink.local',password:'DemoPass123!'});
 let bad=new FormData();bad.append('file',new Blob(['<script>'],{type:'image/png'}),'bad.png');let b=await fetch(base+'/media',{method:'POST',headers:{cookie:admin.cookie},body:bad});assert.equal(b.status,400);
 let f=new FormData();f.append('file',new Blob(['%PDF-1.4\ntest'],{type:'application/pdf'}),'guide.pdf');let uploaded=await fetch(base+'/media',{method:'POST',headers:{cookie:admin.cookie},body:f});assert.equal(uploaded.status,201);let u=await uploaded.json();assert.equal((await fetch(base.replace('/api','')+u.url)).status,404);
 assert.equal((await request('/content','POST',{type:'resources',title:'Uploaded guide',description:'An attached learning resource',attachment:u.url},admin.cookie)).status,201);
 let content=(await request('/dashboard','GET',null,admin.cookie)).data.content.find(c=>c.title==='Uploaded guide');
 assert.equal((await request('/content/'+content.id,'PATCH',{category:'Soil health',crop:'Tomato',format:'Guide',language:'English'},admin.cookie)).status,200);
 assert.equal((await request('/content/'+content.id,'PATCH',{image:'/api/media/999999'},admin.cookie)).status,400);
 assert.equal((await request('/content/'+content.id,'PATCH',{status:'published'},admin.cookie)).status,200);
 let edited=(await request('/content?type=resources')).data.items.find(c=>c.id===content.id);assert.equal(edited.category,'Soil health');assert.equal(edited.crop,'Tomato');assert.equal(edited.format,'Guide');
 let response=await fetch(base.replace('/api','')+u.url);assert.equal(response.status,200);assert.match(response.headers.get('content-disposition'),/attachment/);
});
test('password recovery emails have expiring single-use tokens and revoke sessions',async()=>{
 const old=await request('/register','POST',{name:'Recovery Test',email:'recovery@example.org',password:'originalPassword123'});
 assert.equal((await request('/forgot-password','POST',{email:'recovery@example.org'})).status,200);
 const raw=mails.at(-1).replace(/=\r?\n/g,'').replace(/=3D/g,'=');const token=raw.match(/token=([a-f0-9]{64})/)?.[1];assert.ok(token,'recovery email contains token');
 assert.equal((await request('/reset-password','POST',{token,password:'newPassword123'})).status,200);
 assert.equal((await request('/reset-password','POST',{token,password:'newPassword123'})).status,400);
 assert.equal((await request('/dashboard','GET',null,old.cookie)).status,401);
 assert.equal((await request('/login','POST',{email:'recovery@example.org',password:'originalPassword123'})).status,401);
 assert.equal((await request('/login','POST',{email:'recovery@example.org',password:'newPassword123'})).status,200);
});

test('cross-origin mutations are rejected',async()=>{let r=await fetch(base+'/login',{method:'POST',headers:{'content-type':'application/json','origin':'https://other.example'},body:JSON.stringify({email:'farmer@demo.uganilink.local',password:'DemoPass123!'})});assert.equal(r.status,403)});

test('course authoring, approval, enrollment, media privacy and progress',async()=>{
 const trainer=await request('/login','POST',{email:'trainer@demo.uganilink.local',password:'DemoPass123!'}),other=await request('/login','POST',{email:'researcher@demo.uganilink.local',password:'DemoPass123!'}),admin=await request('/login','POST',{email:'admin@demo.uganilink.local',password:'DemoPass123!'}),farmer=await request('/login','POST',{email:'farmer@demo.uganilink.local',password:'DemoPass123!'});
 const created=await request('/lms/courses','POST',{title:'Growing tomatoes'},trainer.cookie);assert.equal(created.status,201);const id=created.data.id;
 assert.equal((await request('/lms/courses/'+id)).status,404);
 assert.equal((await request('/lms/courses/'+id,'PATCH',{title:'Changed'},other.cookie)).status,403);
 assert.equal((await request('/lms/courses/'+id+'/status','POST',{status:'review'},trainer.cookie)).status,400);
 assert.equal((await request('/lms/courses/'+id,'PATCH',{title:'Growing tomatoes',description:'A practical course on growing healthy tomato plants.',objectives:'Grow healthy seedlings',audience:'Smallholder farmers',title_sw:'Kukuza nyanya',description_sw:'Kozi ya utangulizi wa uzalishaji wa nyanya.'},trainer.cookie)).status,200);
 const section=await request('/lms/courses/'+id+'/sections','POST',{title:'Getting started'},trainer.cookie);assert.equal(section.status,201);
 assert.equal((await request('/lms/courses/'+id+'/sections/'+section.data.id,'PATCH',{title:'Getting started',title_sw:'Kuanza'},trainer.cookie)).status,200);assert.equal((await request('/lms/courses/'+id,'GET',null,trainer.cookie)).data.sections[0].title_sw,'Kuanza');
 const lesson=await request('/lms/courses/'+id+'/sections/'+section.data.id+'/lessons','POST',{title:'Planting seeds'},trainer.cookie);assert.equal(lesson.status,201);const lid=lesson.data.id;
 let f=new FormData();f.append('file',new Blob([new Uint8Array([0,0,0,12,102,116,121,112,105,115,111,109])],{type:'video/mp4'}),'video.mp4');let upload=await fetch(base+'/course-media',{method:'POST',headers:{cookie:trainer.cookie},body:f});assert.equal(upload.status,201);let video=await upload.json();
 assert.equal((await request('/lms/courses/'+id+'/lessons/'+lid,'PATCH',{title:'Planting seeds',body:'Plant seeds in a nursery.',title_sw:'Kupanda mbegu',body_sw:'Panda mbegu kwenye kitalu.',media_id:video.id},trainer.cookie)).status,200);
 assert.equal((await fetch(base.replace('/api','')+video.url,{headers:{cookie:farmer.cookie}})).status,404);
 const quizEndpoint='/lms/courses/'+id+'/lessons/'+lid+'/quiz',captionEndpoint='/lms/courses/'+id+'/lessons/'+lid+'/captions/sw';
 assert.equal((await request(quizEndpoint,'POST',{question:'Which is a vegetable?',options:['Tomato','Stone'],correct_index:0},other.cookie)).status,403);
 assert.equal((await request(quizEndpoint,'POST',{question:'Which is a vegetable?',options:['Tomato','Stone'],correct_index:0},trainer.cookie)).status,201);
 assert.equal((await request(captionEndpoint,'PUT',{body:'not a caption'},trainer.cookie)).status,400);
 const vtt='WEBVTT\n\n00:00:00.000 --> 00:00:02.000\nKaribu\n';assert.equal((await request(captionEndpoint,'PUT',{body:vtt},trainer.cookie)).status,200);
 assert.equal((await fetch(base+captionEndpoint,{headers:{cookie:farmer.cookie}})).status,403);
 assert.equal((await request('/lms/courses/'+id+'/status','POST',{status:'review'},trainer.cookie)).status,200);
 assert.equal((await request('/lms/courses/'+id+'/status','POST',{status:'published'},trainer.cookie)).status,400);
 assert.equal((await request('/lms/courses/'+id+'/status','POST',{status:'published'},admin.cookie)).status,200);
 assert.equal((await request('/lms/courses/'+id+'/lessons/'+lid,'GET',null,farmer.cookie)).status,403);
 assert.equal((await request('/lms/courses/'+id+'/enroll','POST',{},farmer.cookie)).status,200);
 let bilingualLesson=(await request('/lms/courses/'+id+'/lessons/'+lid,'GET',null,farmer.cookie)).data.lesson;assert.equal(bilingualLesson.body,'Plant seeds in a nursery.');assert.equal(bilingualLesson.body_sw,'Panda mbegu kwenye kitalu.');assert.equal((await request('/lms/courses/'+id)).data.course.title_sw,'Kukuza nyanya');
 let quiz=await request(quizEndpoint,'GET',null,farmer.cookie);assert.equal(quiz.data.questions.length,1);assert.equal(quiz.data.questions[0].correct_index,undefined);const qid=quiz.data.questions[0].id;
 assert.equal((await request(quizEndpoint+'/attempts','POST',{answers:{}},farmer.cookie)).status,400);
 assert.deepEqual((await request(quizEndpoint+'/attempts','POST',{answers:{[qid]:0}},farmer.cookie)).data,{correct:1,total:1});
 const caption=await fetch(base+captionEndpoint,{headers:{cookie:farmer.cookie}});assert.equal(caption.status,200);assert.match(caption.headers.get('content-type'),/^text\/vtt/);assert.equal(await caption.text(),vtt);
 const media=await fetch(base.replace('/api','')+video.url,{headers:{cookie:farmer.cookie,range:'bytes=0-3'}});assert.equal(media.status,206);
 assert.equal((await request('/lms/courses/'+id+'/lessons/'+lid+'/complete','POST',{},farmer.cookie)).status,200);
 assert.deepEqual((await request('/lms/courses/'+id,'GET',null,farmer.cookie)).data.completed,[lid]);
 assert.equal((await request('/lms/courses/'+id+'/lessons/'+lid,'PATCH',{body:'changed'},trainer.cookie)).status,409);
});
