import {test} from 'node:test';
import assert from 'node:assert/strict';
import express from 'express';
import {openDatabase} from '../server/db.js';
import {createDpo,createPayments,hasCourseAccess} from '../server/payments.js';
import {createLms} from '../server/lms.js';

test('DPO XML transport validates settings, escapes XML and rejects malformed responses',async()=>{
 let sent='';let provider=createDpo({env:{DPO_COMPANY_TOKEN:'a&b',DPO_SERVICE_TYPE:'1',APP_URL:'https://example.test'},fetcher:async(url,opts)=>{sent=opts.body;assert.equal(url,'https://secure.3gdirectpay.com/API/v6/');assert.equal(opts.redirect,'error');return {ok:true,text:async()=>'<API3G><Result>000</Result><TransToken>abc-123</TransToken></API3G>'}}});
 assert.equal(provider.enabled,true);assert.equal(await provider.create({course_id:1,ref:'abc',amount:1000}),'abc-123');assert.match(sent,/a&amp;b/);assert.match(sent,/PaymentAmount>1000/);
 assert.equal(createDpo({env:{DPO_COMPANY_TOKEN:'x',DPO_SERVICE_TYPE:'1',APP_URL:'http://example.test'}}).enabled,false);
 let bad=createDpo({env:{DPO_COMPANY_TOKEN:'x',DPO_SERVICE_TYPE:'1',APP_URL:'https://example.test'},fetcher:async()=>({ok:true,text:async()=>'<!DOCTYPE x><API3G></API3G>'})});await assert.rejects(()=>bad.verify({ref:'abc'}));
});

test('paid course access requires matching verified payment; subscriptions expire and verification is idempotent',async()=>{
 const old=process.env.DB_PATH;process.env.DB_PATH=':memory:';const db=await openDatabase();process.env.DB_PATH=old;
 const {run,one}=db;const suffix=String(Date.now())+Math.random();
 const trainer=(await run("INSERT INTO users(name,email,password,role) VALUES(?,?,?,?)",'Trainer','t'+suffix+'@x','x','trainer')).lastInsertRowid;
 const farmer=(await run("INSERT INTO users(name,email,password,role) VALUES(?,?,?,?)",'Farmer','f'+suffix+'@x','x','farmer')).lastInsertRowid;
 const other=(await run("INSERT INTO users(name,email,password,role) VALUES(?,?,?,?)",'Other','o'+suffix+'@x','x','farmer')).lastInsertRowid;
 const course=(await run("INSERT INTO courses(owner_id,title,status,one_time_price,subscription_price) VALUES(?,?,'published',5000,1000)",trainer,'Paid')).lastInsertRowid;
 const section=(await run("INSERT INTO course_sections(course_id,title) VALUES(?,'Intro')",course)).lastInsertRowid;
 const lesson=(await run("INSERT INTO course_lessons(section_id,title,body) VALUES(?,'Lesson','content')",section)).lastInsertRowid;
 let reply={Result:'003'},acks=0,sequence=0;const dpo={enabled:true,create:async()=> 'abc-'+(++sequence),verify:async(o,ack)=>{if(ack)acks++;return reply}};
 const app=express();app.use(express.json());const wrap=f=>(q,s,n)=>Promise.resolve(f(q,s,n)).catch(n);const auth=(req,res,next)=>{let id=Number(req.get('x-user'));if(!id)return res.status(401).json({error:'Sign in'});req.user={id,role:id===trainer?'trainer':'farmer'};next()};const permit=(...roles)=>(req,res,next)=>roles.includes(req.user.role)?next():res.status(403).end();
 app.use('/pay',createPayments({db,auth,permit,wrap,dpo}));app.use('/lms',createLms({db,auth,permit,wrap,user:async req=>req.get('x-user')?{id:Number(req.get('x-user')),role:'farmer'}:null,audit:async()=>{},text:x=>x||'',translator:{missing:async v=>({values:v})}}));const server=app.listen(0);await new Promise(r=>server.once('listening',r));
 const req=async(url,method='GET',body,user=farmer)=>{const res=await fetch(`http://127.0.0.1:${server.address().port}`+url,{method,headers:{'x-user':String(user),'content-type':'application/json'},...(body?{body:JSON.stringify(body)}:{})});return {status:res.status,data:await res.json()}};
 try{
  assert.equal((await req(`/lms/courses/${course}/enroll`,'POST',{})).status,403);assert.equal((await req(`/lms/courses/${course}/lessons/${lesson}`)).status,403);
  assert.equal((await req('/pay/checkout','POST',{courseId:course,kind:'subscription',amount:1})).status,200);let order=await one('SELECT * FROM payment_orders WHERE user_id='+farmer);assert.equal(order.amount,1000);assert.equal((await req('/pay/checkout','POST',{courseId:course,kind:'subscription'})).status,409);
  assert.equal((await req('/pay/orders/'+order.ref+'/verify','POST',{},other)).status,404);assert.equal((await req('/pay/orders/'+order.ref+'/resume','POST',{},other)).status,404);assert.match((await req('/pay/orders/'+order.ref+'/resume','POST',{})).data.url,/^https:\/\/secure\.3gdirectpay\.com\//);assert.equal((await req('/pay/orders/'+order.ref+'/verify','POST',{})).data.status,'pending');
  reply={Result:'000',TransactionAmount:'1.00',TransactionCurrency:'TZS'};assert.equal((await req('/pay/orders/'+order.ref+'/verify','POST',{})).status,502);assert.equal(await hasCourseAccess(db,course,farmer),false);
  reply={Result:'000',TransactionAmount:'1000.00',TransactionCurrency:'USD'};assert.equal((await req('/pay/orders/'+order.ref+'/verify','POST',{})).status,502);
  reply={Result:'000',TransactionAmount:'1000.00',TransactionCurrency:'TZS',CompanyRef:'wrong'};assert.equal((await req('/pay/orders/'+order.ref+'/verify','POST',{})).status,502);
  reply={Result:'000',TransactionAmount:'1000.00',TransactionCurrency:'TZS'};let verified=await req('/pay/orders/'+order.ref+'/verify','POST',{});assert.equal(verified.data.status,'paid');assert.equal((await req(`/lms/courses/${course}/lessons/${lesson}`)).status,200);assert.equal((await req(`/lms/courses/${course}/lessons/${lesson}/complete`,'POST',{})).status,200);assert.ok((await req('/lms/enrolled')).data.items.some(c=>c.id===course));
  let paid=await one('SELECT * FROM payment_orders WHERE user_id='+farmer);assert.ok(paid.expires_at_ms-paid.paid_at_ms===30*86400000);await req('/pay/orders/'+order.ref+'/verify','POST',{});assert.equal((await one('SELECT * FROM payment_orders WHERE user_id='+farmer)).expires_at_ms,paid.expires_at_ms);assert.ok(acks>=1);
  await run('UPDATE payment_orders SET expires_at_ms=? WHERE ref=?',Date.now()-1,order.ref);assert.equal((await req(`/lms/courses/${course}/lessons/${lesson}`)).status,403);assert.equal((await req(`/lms/courses/${course}/lessons/${lesson}/complete`,'POST',{})).status,403);assert.ok(!(await req('/lms/enrolled')).data.items.some(c=>c.id===course));assert.equal((await req('/pay/checkout','POST',{courseId:course,kind:'one_time'})).status,200);
 }finally{await new Promise(r=>server.close(r));await db.close()}
});
