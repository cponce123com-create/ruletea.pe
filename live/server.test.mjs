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
