import http from 'node:http';
import {randomBytes, randomInt, timingSafeEqual} from 'node:crypto';
import {readFile} from 'node:fs/promises';
import {resolve} from 'node:path';
import {fileURLToPath} from 'node:url';

const root = resolve(fileURLToPath(new URL('../web', import.meta.url)));
const assets = new Map([
  ['/sorteos.html',['sorteos.html','text/html; charset=utf-8']], ['/sorteos.mjs',['sorteos.mjs','text/javascript; charset=utf-8']], ['/sorteos-model.mjs',['sorteos-model.mjs','text/javascript; charset=utf-8']],
  ['/public.html',['public.html','text/html; charset=utf-8']],
  ['/show.mjs',['show.mjs','text/javascript; charset=utf-8']],
  ['/public.mjs',['public.mjs','text/javascript; charset=utf-8']],
  ['/stage.mjs',['stage.mjs','text/javascript; charset=utf-8']],['/', ['index.html','text/html; charset=utf-8']], ['/index.html',['index.html','text/html; charset=utf-8']], ['/app.mjs',['app.mjs','text/javascript; charset=utf-8']], ['/live-client.mjs',['live-client.mjs','text/javascript; charset=utf-8']], ['/model.mjs',['model.mjs','text/javascript; charset=utf-8']], ['/styles.css',['styles.css','text/css; charset=utf-8']], ['/personal.html',['personal.html','text/html; charset=utf-8']], ['/personal-app.mjs',['personal-app.mjs','text/javascript; charset=utf-8']], ['/personal-store.mjs',['personal-store.mjs','text/javascript; charset=utf-8']], ['/personal-model.mjs',['personal-model.mjs','text/javascript; charset=utf-8']]]);
const token = () => randomBytes(32).toString('base64url');
const same = (a,b) => typeof a === 'string' && a.length === b.length && timingSafeEqual(Buffer.from(a),Buffer.from(b));
const validText = (s,max) => typeof s === 'string' && s.trim().length > 0 && s.length <= max && !/[\u0000-\u001f\u007f]/.test(s);
export function validSnapshot(s) {
  return !!s && validText(s.title,80) && Array.isArray(s.segments) && s.segments.length>=2 && s.segments.length<=60 && s.segments.every(x=>x && validText(x.label,40) && Number.isSafeInteger(x.color) && x.color>=0xff000000 && x.color<=0xffffffff) && Number.isFinite(s.angle) && Math.abs(s.angle)<=1e7 && typeof s.running==='boolean' && (s.selected===null || (Number.isInteger(s.selected) && s.selected>=0 && s.selected<s.segments.length)) && !(s.running && s.selected!==null && s.confirming) && typeof s.confirming==='boolean' && Number.isSafeInteger(s.sequence) && s.sequence>0 && (s.mode===undefined || validText(s.mode,80)) && (s.fixedPrize===undefined || s.fixedPrize===null || validText(s.fixedPrize,40)) && (s.phase===undefined || ['INTRO','LAUNCH','CRUISE','BRAKE','REVEAL','CELEBRATION','COMPLETE'].includes(s.phase)) && (s.phaseProgress===undefined || (Number.isFinite(s.phaseProgress) && s.phaseProgress>=0 && s.phaseProgress<=1));
}
export function createApp({now=()=>Date.now(), ttl=10*60*1000, maxSessions=100}={}) {
  const sessions=new Map(), ips=new Map(), codes=new Map();
  let pairWindow={start:now(),count:0};
  function cleanup(){ const t=now(); for(const [id,s] of sessions) if(t-s.updated>ttl) { sessions.delete(id); if(s.code) codes.delete(s.code); } for(const [ip,v] of ips) if(t-v.start>60000) ips.delete(ip); }
  function response(res,status,data){res.writeHead(status,{'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store'});res.end(JSON.stringify(data));}
  async function body(req){let size=0,chunks=[];for await(const chunk of req){size+=chunk.length;if(size>16384) throw Error('too large');chunks.push(chunk);}return JSON.parse(Buffer.concat(chunks).toString('utf8'));}
  return http.createServer(async(req,res)=>{
    res.setHeader('X-Content-Type-Options','nosniff');res.setHeader('X-Frame-Options','DENY');res.setHeader('Referrer-Policy','no-referrer');res.setHeader('Content-Security-Policy',"default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; connect-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'");
    try {
      cleanup(); const path=new URL(req.url,'http://localhost').pathname;
      if(req.method==='GET' && path==='/health') return response(res,200,{ok:true});
      if(req.method==='POST' && path==='/api/sessions') {
        const ip=req.socket.remoteAddress || 'unknown'; const limit=ips.get(ip) || {start:now(),count:0}; limit.count++;ips.set(ip,limit);
        if(limit.count>10 || sessions.size>=maxSessions) return response(res,429,{error:'capacity'});
        let code; do { code=String(randomInt(1000000)).padStart(6,'0'); } while(codes.has(code));
        const id=token(), host=token(), viewer=token();sessions.set(id,{host,viewer,updated:now(),snapshot:null,code,codeExpires:now()+120000});codes.set(code,id);return response(res,201,{id,host,viewer,code});
      }
      if(req.method==='POST' && path==='/api/pair') {
        if(now()-pairWindow.start>=120000) pairWindow={start:now(),count:0};
        if(++pairWindow.count>20) return response(res,429,{error:'try later'});
        const input=await body(req), code=input?.code;
        if(typeof code!=='string' || !/^[0-9]{6}$/.test(code)) return response(res,400,{error:'invalid code'});
        const id=codes.get(code), session=sessions.get(id);
        if(!session || now()>=session.codeExpires) {if(id) codes.delete(code);return response(res,404,{error:'invalid code'});}
        codes.delete(code);session.code=null;return response(res,200,{id,viewer:session.viewer});
      }
      const match=path.match(/^\/api\/sessions\/([A-Za-z0-9_-]{43})$/); if(match) {
        const session=sessions.get(match[1]); const auth=(req.headers.authorization || '').match(/^Bearer ([A-Za-z0-9_-]{43})$/)?.[1];
        if(!session || !auth) return response(res,404,{error:'not found'});
        if(req.method==='PUT' && same(auth,session.host)) {const snapshot=await body(req);if(!validSnapshot(snapshot) || snapshot.sequence <= (session.snapshot?.sequence || 0)) return response(res,400,{error:'invalid snapshot'});session.snapshot=snapshot;session.updated=now();return response(res,200,{ok:true});}
        if(req.method==='DELETE' && same(auth,session.host)) {sessions.delete(match[1]);if(session.code) codes.delete(session.code);return response(res,200,{ok:true});}
        if(req.method==='GET' && same(auth,session.viewer)) return response(res,200,{snapshot:session.snapshot,ageMs:Math.max(0,now()-session.updated)});
        return response(res,404,{error:'not found'});
      }
      if(req.method==='GET' && assets.has(path)){const [name,type]=assets.get(path);const data=await readFile(resolve(root,name));res.writeHead(200,{'Content-Type':type,'Cache-Control':'no-cache'});return res.end(data);}
      return response(res,404,{error:'not found'});
    } catch { if(!res.headersSent) response(res,400,{error:'invalid request'}); else res.destroy(); }
  });
}
if(process.argv[1] && resolve(process.argv[1])===fileURLToPath(import.meta.url)) {const port=Number(process.env.PORT || 10000);createApp().listen(port,'0.0.0.0');}
