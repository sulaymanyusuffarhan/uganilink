// Optional operator-configured LibreTranslate-compatible service. Public course
// and resource text only; private questions, credentials and user data are not sent.
export function createTranslator(env=process.env){
 let url=env.TRANSLATE_URL;
 if(url){const parsed=new URL(url);if(!['https:','http:'].includes(parsed.protocol)||parsed.username||parsed.password)throw new Error('Invalid TRANSLATE_URL.');if(env.NODE_ENV==='production'&&parsed.protocol!=='https:')throw new Error('TRANSLATE_URL must use HTTPS in production.');}
 const enabled=!!url;
 async function missing(values,pairs){
  const pending=pairs.filter(([source,target])=>values[source]&&!values[target]);
  if(!pending.length)return {values};
  if(!enabled)return {values,warning:'Automatic translation is not configured. Add Kiswahili text manually.'};
  try{
   const results=await Promise.all(pending.map(async([source,target])=>{
    const response=await fetch(url,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({q:values[source],source:'en',target:'sw',format:'text',...(env.TRANSLATE_API_KEY?{api_key:env.TRANSLATE_API_KEY}:{})}),signal:AbortSignal.timeout(12000),redirect:'error'});
    if(!response.ok)throw new Error('Translation provider returned an error.');
    const data=await response.json();if(typeof data.translatedText!=='string'||!data.translatedText.trim()||data.translatedText.length>20000)throw new Error('Invalid translation result.');
    return [target,data.translatedText.trim()];
   }));
   return {values:{...values,...Object.fromEntries(results)},machineTranslated:results.map(([key])=>key)};
  }catch{return {values,warning:'Automatic translation failed. Original text was saved; retry or add Kiswahili manually.'};}
 }
 return {enabled,missing};
}
