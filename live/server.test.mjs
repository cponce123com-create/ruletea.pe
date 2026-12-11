import {test} from 'node:test';
import assert from 'node:assert/strict';
import {createApp} from './server.mjs';
test('sesión privada publica, protege, invalida y caduca',async()=>{
 let clock=1; const server=createApp({now:()=>clock,ttl:1000}); await new Promise(r=>server.listen(0,'127.0.0.1',r)); const base=`http://127.0.0.1:${server.address().port}`;
 try {const request=(path,method='GET',key,body)=>fetch(base+path,{method,headers:{...(key?{Authorization:`Bearer ${key}`} : {}),'Content-Type':'application/json'},body:body&&JSON.stringify(body)});
 const session=await (await request('/api/sessions','POST')).json();const path=`/api/sessions/${session.id}`;
 assert.equal((await request(path,'GET',session.host)).status,404);assert.equal((await request(path,'PUT',session.viewer,{})).status,404);
 const data={title:'Fiesta',segments:[{label:'Uno',color:4294967295},{label:'Dos',color:4278190080}],angle:25,running:true,selected:null,confirming:false,sequence:1};
 assert.equal((await request(path,'PUT',session.host,{...data,mode:'RUEDA NUMÉRICA',fixedPrize:'Canasta',sequence:0})).status,400);
 assert.equal((await request(path,'PUT',session.host,data)).status,200);assert.deepEqual((await (await request(path,'GET',session.viewer)).json()).snapshot,data);
 assert.equal((await request(path,'PUT',session.host,data)).status,400);assert.equal((await request(path,'PUT',session.host,{...data,sequence:2,selected:9})).status,400);
 assert.equal((await request(path,'PUT',session.host,{...data,mode:'PARTICIPANTES',fixedPrize:'Canasta',sequence:2})).status,200);
 assert.equal((await (await request(path,'GET',session.viewer)).json()).snapshot.fixedPrize,'Canasta');
 clock=1002;assert.equal((await request(path,'GET',session.viewer)).status,404);
 }finally{await new Promise(r=>server.close(r));}
});
test('proyección con 50 casillas conserva resultado y cierre sin dar permisos de edición al espectador',async()=>{
 const server=createApp();await new Promise(r=>server.listen(0,'127.0.0.1',r));const base=`http://127.0.0.1:${server.address().port}`;
 try {
  const session=await (await fetch(base+'/api/sessions',{method:'POST'})).json(), path=`${base}/api/sessions/${session.id}`;
  const headers=key=>({Authorization:`Bearer ${key}`,'Content-Type':'application/json'});
  const frame={title:'Evento de prueba',segments:Array.from({length:50},(_,i)=>({label:`Premio ${i+1}`,color:4294901760})),angle:25,running:true,selected:null,confirming:true,sequence:1,mode:'PARTICIPANTES',fixedPrize:'Canasta'};
  assert.equal((await fetch(path,{method:'PUT',headers:headers(session.host),body:JSON.stringify(frame)})).status,200);
  assert.equal((await (await fetch(path,{headers:headers(session.viewer)})).json()).snapshot.selected,null);
  assert.equal((await fetch(path,{method:'PUT',headers:headers(session.viewer),body:JSON.stringify({...frame,sequence:2})})).status,404);
  const confirmed={...frame,sequence:2,running:false,confirming:false,selected:9};
  assert.equal((await fetch(path,{method:'PUT',headers:headers(session.host),body:JSON.stringify(confirmed)})).status,200);
  const visible=(await (await fetch(path,{headers:headers(session.viewer)})).json()).snapshot;
  assert.equal(visible.segments.length,50);assert.equal(visible.segments[visible.selected].label,'Premio 10');assert.equal(visible.fixedPrize,'Canasta');
  assert.equal((await fetch(path,{method:'DELETE',headers:headers(session.viewer)})).status,404);
  assert.equal((await fetch(path,{method:'DELETE',headers:headers(session.host)})).status,200);
  assert.equal((await fetch(path,{headers:headers(session.viewer)})).status,404);
 } finally {await new Promise(r=>server.close(r));}
});
