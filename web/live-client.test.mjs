import test from 'node:test';
import assert from 'node:assert/strict';
import {readLiveSession,liveMessage,liveBrakeZoom} from './live-client.mjs';
test('sesión cerrada tiene aviso claro y no se confunde con desconexión', async()=>{
 const result=await readLiveSession('id','key',{fetcher:async()=>({status:404,ok:false})});
 assert.equal(liveMessage(result,[]),'La sesión terminó o caducó. Solicita un nuevo enlace.');
});
test('petición bloqueada se cancela y permite reintentar',async()=>{
 const fetcher=(_url,{signal})=>new Promise((_resolve,reject)=>signal.addEventListener('abort',()=>reject(Error('timeout'))));
 await assert.rejects(readLiveSession('id','key',{fetcher,timeoutMs:10}),/timeout/);
});
test('muestra solo resultado confirmado y distingue estados',()=>{
 const frame={snapshot:{confirming:true,selected:1,running:true},ageMs:0};
 assert.equal(liveMessage(frame,['A','B']),'Confirmando registro…');
 frame.snapshot.confirming=false;assert.equal(liveMessage(frame,['A','B']),'¡Resultado: B!');
 frame.ageMs=3000;assert.match(liveMessage(frame,['A','B']),/interrumpida/);
});

test('el acercamiento sincronizado sigue la fase de frenado y respeta movimiento reducido',()=>{const s={phase:'BRAKE',phaseProgress:.8,running:true,confirming:false};assert.equal(liveBrakeZoom(s,false),true);assert.equal(liveBrakeZoom(s,true),false);assert.equal(liveBrakeZoom({...s,phase:'CRUISE'},false),false);assert.equal(liveBrakeZoom({...s,phaseProgress:.2},false),false);assert.equal(liveBrakeZoom({},false),false);});
