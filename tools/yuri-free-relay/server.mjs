/**
 * Optional operator-hosted relay for Yuri DeepSeek Free.
 * Store MEO_API_KEY in server secrets, never GitHub or Android assets.
 * Budget/rate limit are intentionally conservative and NOT an authentication mechanism.
 * For multiple instances use a shared durable rate limiter or API gateway.
 */
import http from 'node:http';
const MODEL='deepseek/deepseek-v4.1-flash-1214-jb';
const UPSTREAM='https://api.meoai.top/v1/chat/completions';
const KEY=process.env.MEO_API_KEY;
if(!KEY)throw Error('Set MEO_API_KEY in the server secret store');
const perMinute=Math.max(1,Math.min(30,Number(process.env.PER_IP_PER_MINUTE)||6));
const perDay=Math.max(1,Math.min(10000,Number(process.env.DAILY_REQUEST_LIMIT)||250));
let day=Math.floor(Date.now()/86400000),total=0,inflight=0;const ips=new Map();
function reply(res,status,data){res.writeHead(status,{'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store'});res.end(JSON.stringify(data));}
function allowed(ip){
 const now=Date.now(),d=Math.floor(now/86400000);if(d!==day){day=d;total=0;}
 for(const [k,v] of ips)if(v.until<=now)ips.delete(k);
 if(ips.size>=10000&&!ips.has(ip))return false;
 const bucket=ips.get(ip)||{n:0,until:now+60000};if(bucket.n>=perMinute||total>=perDay||inflight>=8)return false;
 bucket.n++;ips.set(ip,bucket);total++;return true;
}
async function body(req){let len=0;const chunks=[];for await(const chunk of req){len+=chunk.length;if(len>128*1024)throw Error('too_large');chunks.push(chunk);}return JSON.parse(Buffer.concat(chunks).toString('utf8'));}
const server=http.createServer(async(req,res)=>{
 if(req.method!=='POST'||req.url!=='/v1/chat/completions')return reply(res,404,{error:{message:'Not found'}});
 let data;
 try{data=await body(req);}catch{return reply(res,400,{error:{message:'Invalid JSON'}});}
 if(data.model!==MODEL||!Array.isArray(data.messages)||data.messages.length<2||data.messages.length>16||data.messages.some(m=>!m||!['system','user','assistant'].includes(m.role)||typeof m.content!=='string'||m.content.length>32000))return reply(res,400,{error:{message:'Unsupported request or model'}});
 if(!allowed(req.socket.remoteAddress||'unknown'))return reply(res,429,{error:{message:'Yuri DeepSeek Free rate limit'}});
 inflight++;
 try{
  const upstream=await fetch(UPSTREAM,{method:'POST',redirect:'error',signal:AbortSignal.timeout(60000),headers:{Authorization:'Bearer '+KEY,'Content-Type':'application/json'},body:JSON.stringify({model:MODEL,messages:data.messages.map(({role,content})=>({role,content})),temperature:.2,max_tokens:4096,stream:false})});
  if(!upstream.ok)return reply(res,upstream.status===429?429:502,{error:{message:'Yuri DeepSeek Free is temporarily unavailable'}});
  const content=await upstream.text();if(content.length>512*1024)return reply(res,502,{error:{message:'Response too large'}});
  const parsed=JSON.parse(content);const text=parsed.choices?.[0]?.message?.content;if(typeof text!=='string')return reply(res,502,{error:{message:'Invalid model response'}});
  reply(res,200,{model:MODEL,choices:[{message:{role:'assistant',content:text}}]});
 }catch{return reply(res,502,{error:{message:'Yuri DeepSeek Free is temporarily unavailable'}});}
 finally{inflight--;}
});
server.requestTimeout=20000;server.headersTimeout=10000;server.listen(Number(process.env.PORT)||8080);
