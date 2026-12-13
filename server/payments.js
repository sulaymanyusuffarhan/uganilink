import {Router} from 'express';
import {randomBytes} from 'node:crypto';
import {XMLParser,XMLValidator} from 'fast-xml-parser';

// A payment order is itself the entitlement. A single conditional UPDATE makes
// verification idempotent, including when two verification requests race.
export const hasCourseAccess=async(db,courseId,userId)=>!!(await db.one(`SELECT id FROM course_enrollments WHERE course_id=? AND user_id=?`,courseId,userId)||await db.one(`SELECT ref FROM payment_orders WHERE course_id=? AND user_id=? AND status='paid' AND (kind='one_time' OR expires_at_ms>?) LIMIT 1`,courseId,userId,Date.now()));
const esc=s=>String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&apos;'}[c]));
export function createDpo({env=process.env,fetcher=fetch}={}){
 const company=env.DPO_COMPANY_TOKEN,service=env.DPO_SERVICE_TYPE,appUrl=env.APP_URL;
 let base;try{base=new URL(appUrl);if(base.username||base.password||base.search||base.hash||base.pathname!=='/'||base.protocol!=='https:')base=null}catch{}
 const enabled=!!(company&&/^[0-9]+$/.test(service||'')&&base);
 async function call(body){
  const response=await fetcher('https://secure.3gdirectpay.com/API/v6/',{method:'POST',headers:{'Content-Type':'application/xml; charset=utf-8','Accept':'application/xml'},body:`<?xml version="1.0" encoding="utf-8"?><API3G><CompanyToken>${esc(company)}</CompanyToken>${body}</API3G>`,signal:AbortSignal.timeout(12000),redirect:'error'});
  if(!response.ok)throw Error('Payment provider unavailable');
  const raw=await response.text();if(raw.length>65536||/<!DOCTYPE|<!ENTITY/i.test(raw)||XMLValidator.validate(raw)!==true)throw Error('Invalid provider response');
  const parsed=new XMLParser({parseTagValue:false,processEntities:false}).parse(raw).API3G;
  if(!parsed||typeof parsed!=='object')throw Error('Invalid provider response');return parsed;
 }
 return {enabled,async create(order){const url=new URL('/courses/'+order.course_id,base);url.searchParams.set('payment',order.ref);const date=new Date().toISOString().slice(0,16).replace(/-/g,'/').replace('T',' ');const result=await call(`<Request>createToken</Request><Transaction><PaymentAmount>${order.amount}</PaymentAmount><PaymentCurrency>TZS</PaymentCurrency><CompanyRef>${esc(order.ref)}</CompanyRef><CompanyRefUnique>1</CompanyRefUnique><RedirectURL>${esc(url.href)}</RedirectURL><BackURL>${esc(url.href)}</BackURL></Transaction><Services><Service><ServiceType>${esc(service)}</ServiceType><ServiceDescription>UganiLink course access</ServiceDescription><ServiceDate>${date}</ServiceDate></Service></Services>`);if(result.Result!=='000'||!/^[-a-zA-Z0-9]{1,100}$/.test(result.TransToken||''))throw Error('Payment provider did not create a checkout');return result.TransToken;},
 async verify(order,ack=false){const selector=order.token?`<TransactionToken>${esc(order.token)}</TransactionToken>`:`<CompanyRef>${esc(order.ref)}</CompanyRef>`;return call(`<Request>verifyToken</Request>${selector}<VerifyTransaction>${ack?1:0}</VerifyTransaction>`);}};
}
export function createPayments({db,auth,permit,wrap,dpo}){
 const r=Router(),{one,all,run}=db;
 async function verify(order){
  if(order.status==='paid'){try{await dpo.verify(order,true)}catch{}return 'paid';}
  const result=await dpo.verify(order);
  if(result.Result!=='000'){if(['901','903','904'].includes(result.Result)){await run("UPDATE payment_orders SET status='closed' WHERE ref=? AND status='pending'",order.ref);return (await one('SELECT status FROM payment_orders WHERE ref=?',order.ref)).status;}return 'pending';}
  // DPO v6 may not echo CompanyRef. Its authenticated lookup is tied to the
  // stored token (or unique merchant reference); validate any echoed reference.
  if(result.CompanyRef&&result.CompanyRef!==order.ref)throw Error('Payment reference mismatch');
  if(result.TransactionCurrency!=='TZS'||!/^\d+(?:\.0{1,2})?$/.test(result.TransactionAmount||'')||Number(result.TransactionAmount)!==order.amount)throw Error('Payment amount or currency mismatch');
  const now=Date.now(),expires=order.kind==='subscription'?now+30*86400000:null;
  await run("UPDATE payment_orders SET status='paid',paid_at_ms=?,expires_at_ms=? WHERE ref=? AND status<>'paid'",now,expires,order.ref);
  try{await dpo.verify(order,true)}catch{}
  return (await one('SELECT status FROM payment_orders WHERE ref=?',order.ref)).status;
 }
 r.get('/availability',(req,res)=>res.json({enabled:dpo.enabled}));
 r.get('/orders',auth,wrap(async(req,res)=>{const items=await all('SELECT ref,course_id,kind,amount,currency,status,created_at_ms,expires_at_ms FROM payment_orders WHERE user_id=? ORDER BY created_at_ms DESC LIMIT 100',req.user.id);res.json({items});}));
 r.post('/checkout',auth,wrap(async(req,res)=>{
  if(!dpo.enabled)return res.status(503).json({error:'Payments are not configured yet.'});
  const kind=req.body.kind,course=await one("SELECT id,demo,one_time_price,subscription_price FROM courses WHERE id=? AND status='published'",Number(req.body.courseId));
  if(!course||course.demo||!['one_time','subscription'].includes(kind))return res.status(400).json({error:'Invalid purchase.'});
  const amount=Number(kind==='one_time'?course.one_time_price:course.subscription_price);
  if(!Number.isSafeInteger(amount)||amount<=0)return res.status(400).json({error:'This purchase option is not available.'});
  if(await hasCourseAccess(db,course.id,req.user.id))return res.status(409).json({error:'You already have access. Renew after your subscription expires.'});
  if(await one("SELECT ref FROM payment_orders WHERE user_id=? AND course_id=? AND status='pending'",req.user.id,course.id))return res.status(409).json({error:'A recent payment is pending. Check its status in My learning before trying again.'});
  const order={ref:randomBytes(16).toString('hex'),user_id:req.user.id,course_id:course.id,kind,amount};
  try{await run('INSERT INTO payment_orders(ref,user_id,course_id,kind,amount,created_at_ms) VALUES(?,?,?,?,?,?)',order.ref,order.user_id,order.course_id,kind,amount,Date.now());}catch(e){if(e.code==='23505'||String(e).includes('UNIQUE'))return res.status(409).json({error:'A payment is already pending. Check My learning.'});throw e;}
  try{const token=await dpo.create(order);await run('UPDATE payment_orders SET token=? WHERE ref=?',token,order.ref);res.json({url:'https://secure.3gdirectpay.com/payv3.php?ID='+encodeURIComponent(token)});}catch{res.status(502).json({error:'Checkout could not be started. Check your order status before retrying.'});}
 }));
 r.post('/orders/:ref/resume',auth,wrap(async(req,res)=>{if(!dpo.enabled)return res.status(503).json({error:'Payments are not configured yet.'});const order=await one("SELECT token FROM payment_orders WHERE ref=? AND user_id=? AND status='pending'",req.params.ref,req.user.id);if(!order?.token)return res.status(404).json({error:'This checkout cannot be resumed. Contact an administrator.'});res.json({url:'https://secure.3gdirectpay.com/payv3.php?ID='+encodeURIComponent(order.token)});}));
 r.post('/orders/:ref/verify',auth,wrap(async(req,res)=>{if(!dpo.enabled)return res.status(503).json({error:'Payments are not configured yet.'});const order=await one('SELECT * FROM payment_orders WHERE ref=? AND user_id=?',req.params.ref,req.user.id);if(!order)return res.status(404).json({error:'Order not found.'});try{res.json({status:await verify(order),courseId:order.course_id});}catch{res.status(502).json({error:'Payment could not be verified. Please try again later.'});}}));
 // Operators can reconcile orders even when a customer never returns.
 r.get('/admin/orders',auth,permit('admin','superadmin'),wrap(async(req,res)=>res.json({items:await all("SELECT ref,user_id,course_id,kind,amount,status,created_at_ms FROM payment_orders WHERE status='pending' ORDER BY created_at_ms ASC LIMIT 200")})));
 r.post('/admin/orders/:ref/verify',auth,permit('admin','superadmin'),wrap(async(req,res)=>{if(!dpo.enabled)return res.status(503).json({error:'Payments are not configured yet.'});const order=await one('SELECT * FROM payment_orders WHERE ref=?',req.params.ref);if(!order)return res.status(404).json({error:'Order not found.'});try{res.json({status:await verify(order)});}catch{res.status(502).json({error:'Payment could not be verified.'});}}));
 return r;
}
