import 'fake-indexeddb/auto';
import test from 'node:test';
import assert from 'node:assert/strict';
import {readMovements,readPersonalHistory,openPersonalStore,readAccounts,createAccount,addAccountChips,changePersonalRound,readPersonalBackup,restorePersonalBackup,readLegacyPersonalBackup} from './personal-store.mjs';
import {personalSlots} from './personal-model.mjs';

async function reset(){await new Promise((resolve,reject)=>{const q=indexedDB.deleteDatabase('ruletea-personal-saldo-v3');q.onsuccess=resolve;q.onerror=()=>reject(q.error);});return openPersonalStore();}
function entry(id,name,chips){return {personId:id,name,chips,ids:Array.from({length:8},(_,i)=>`${id}-${i}`)};}
test('descuenta, bloquea sobregiros y devuelve fichas al retirar',async()=>{const db=await reset();try{await createAccount(db,{id:'m',name:'Mario',balance:10});await changePersonalRound(db,{type:'add',entry:entry('m','Mario',[1,1,1,1,0,1,1,1])});assert.equal((await readAccounts(db))[0].balance,3);await assert.rejects(changePersonalRound(db,{type:'add',entry:entry('m','Mario',[5,0,0,0,0,0,0,0])}));assert.equal((await readAccounts(db))[0].balance,3);await changePersonalRound(db,{type:'remove',personId:'m'});assert.equal((await readAccounts(db))[0].balance,10);await addAccountChips(db,'m',2);assert.equal((await readAccounts(db))[0].balance,12);}finally{db.close();}});
test('paga a dos ganadores una sola vez, aun con acreditaciones concurrentes',async()=>{const db=await reset(),original=globalThis.crypto;try{for(const [id,name,n] of [['m','Mario',1],['a','Ana',2]]){await createAccount(db,{id,name,balance:10});await changePersonalRound(db,{type:'add',entry:entry(id,name,[0,n,0,0,0,0,0,0])});}const seq=[1,2,personalSlots().findIndex(x=>x.slot==='2-1')];Object.defineProperty(globalThis,'crypto',{configurable:true,value:{randomUUID:()=>original.randomUUID(),getRandomValues(a){a[0]=seq.shift();return a;}}});const r=await changePersonalRound(db,{type:'spin',activateBonus:true,reducedMotion:true});Object.defineProperty(globalThis,'crypto',{configurable:true,value:original});assert.equal(r.bonus.factor,3);assert.deepEqual(r.preview.people.map(p=>p.paymentCents),[300,600]);await changePersonalRound(db,{type:'finish'});const attempts=await Promise.allSettled([changePersonalRound(db,{type:'settle'}),changePersonalRound(db,{type:'settle'})]);assert.equal(attempts.filter(x=>x.status==='fulfilled').length,1);assert.deepEqual(Object.fromEntries((await readAccounts(db)).map(p=>[p.id,p.balance])),{a:20,m:15});assert.deepEqual((await readMovements(db,'m')).map(r=>r.delta),[10,-1,6]);await assert.rejects(changePersonalRound(db,{type:'bonus'}));}finally{Object.defineProperty(globalThis,'crypto',{configurable:true,value:original});db.close();}});
test('respalda y restaura saldos junto a las rondas sin sobrescribir datos',async()=>{let db=await reset();try{await createAccount(db,{id:'p',name:'Persona',balance:7});const backup=await readPersonalBackup(db);assert.equal(backup.accounts[0].balance,7);db.close();db=await reset();await restorePersonalBackup(db,JSON.stringify(backup));assert.equal((await readAccounts(db))[0].balance,7);await assert.rejects(restorePersonalBackup(db,JSON.stringify(backup)));}finally{db.close();}});

test('permite descargar registros previos sin modificarlos',async()=>{await new Promise((resolve,reject)=>{const q=indexedDB.deleteDatabase('ruletea-personal-manual-v2');q.onsuccess=resolve;q.onerror=()=>reject(q.error);});const old=await new Promise((resolve,reject)=>{const q=indexedDB.open('ruletea-personal-manual-v2',1);q.onupgradeneeded=()=>q.result.createObjectStore('rounds');q.onsuccess=()=>resolve(q.result);q.onerror=()=>reject(q.error);});await new Promise((resolve,reject)=>{const tx=old.transaction('rounds','readwrite');tx.objectStore('rounds').put({id:'old',wagers:[],status:'open'},'active');tx.oncomplete=resolve;tx.onerror=()=>reject(tx.error);});old.close();const backup=await readLegacyPersonalBackup();assert.equal(backup.version,2);assert.equal(backup.rounds[0].id,'old');});

test('una pestaña adicional no acredita el giro antes de terminar',async()=>{const db=await reset(),now=Date.now;try{await createAccount(db,{id:'m',name:'Mario',balance:10});await changePersonalRound(db,{type:'add',entry:entry('m','Mario',[1,0,0,0,0,0,0,0])});let instant=1700000000000;Date.now=()=>instant;const round=await changePersonalRound(db,{type:'spin'});assert.equal(round.readyAt,instant+30000);assert.deepEqual(await readPersonalHistory(db),[]);await assert.rejects(changePersonalRound(db,{type:'settle'}));instant+=30000;assert.deepEqual(await readPersonalHistory(db),[]);await assert.rejects(changePersonalRound(db,{type:'settle'}));await changePersonalRound(db,{type:'finish'});await assert.rejects(changePersonalRound(db,{type:'bonus'}));if(round.preview.status==='manual_pending')await changePersonalRound(db,{type:'multiplier',multiplier:2});const result=await changePersonalRound(db,{type:'settle'});assert.equal(result.settled,true);}finally{Date.now=now;db.close();}});
test('no aplica el multiplicador manual antes de terminar el giro',async()=>{const db=await reset(),original=globalThis.crypto,now=Date.now;try{await createAccount(db,{id:'m',name:'Mario',balance:10});await changePersonalRound(db,{type:'add',entry:entry('m','Mario',[0,0,0,0,1,0,0,0])});let instant=1700000000000;Date.now=()=>instant;const seq=[0,0,personalSlots().findIndex(x=>x.slot==='moneda-1')];Object.defineProperty(globalThis,'crypto',{configurable:true,value:{randomUUID:()=>original.randomUUID(),getRandomValues(a){a[0]=seq.shift();return a;}}});const round=await changePersonalRound(db,{type:'spin'});assert.equal(round.preview.status,'manual_pending');await assert.rejects(changePersonalRound(db,{type:'multiplier',multiplier:3}));await assert.rejects(changePersonalRound(db,{type:'finish'}));instant+=30000;await changePersonalRound(db,{type:'finish'});await changePersonalRound(db,{type:'multiplier',multiplier:3});await changePersonalRound(db,{type:'settle'});assert.equal((await readAccounts(db))[0].balance,12);}finally{Date.now=now;Object.defineProperty(globalThis,'crypto',{configurable:true,value:original});db.close();}});

test('conserva movimientos, rechaza cambios de saldo incoherentes y acepta v3',async()=>{
  let db=await reset();
  try{
    await createAccount(db,{id:'a',name:'Ana',balance:4});
    await addAccountChips(db,'a',2);
    await changePersonalRound(db,{type:'add',entry:entry('a','Ana',[3,0,0,0,0,0,0,0])});
    await assert.rejects(changePersonalRound(db,{type:'add',entry:entry('a','Ana',[0,5,0,0,0,0,0,0])}));
    await changePersonalRound(db,{type:'remove',personId:'a'});
    const rows=await readMovements(db,'a');
    assert.deepEqual(rows.map(r=>r.delta),[4,2,-3,3]);
    const backup=await readPersonalBackup(db);
    db.close();db=await reset();
    const bad=structuredClone(backup);
    bad.movements[2].balance++;
    await assert.rejects(restorePersonalBackup(db,JSON.stringify(bad)));
    assert.deepEqual(await readAccounts(db),[]);
    await restorePersonalBackup(db,JSON.stringify(backup));
    assert.deepEqual(await readMovements(db,'a'),rows);
    db.close();db=await reset();
    delete backup.movements;backup.version=3;
    await restorePersonalBackup(db,JSON.stringify(backup));
    assert.deepEqual((await readMovements(db,'a')).map(r=>[r.kind,r.balance]),[['previous',6]]);
  }finally{db.close();}
});

test('migra una base anterior manteniendo su saldo sin inventar recargas',async()=>{
  const name='ruletea-personal-saldo-v3';
  await new Promise((resolve,reject)=>{
    const del=indexedDB.deleteDatabase(name);
    del.onerror=()=>reject(del.error);
    del.onsuccess=()=>{
      const legacy=indexedDB.open(name,1);
      legacy.onupgradeneeded=()=>{
        legacy.result.createObjectStore('rounds');
        legacy.result.createObjectStore('accounts').add({id:'a',name:'Ana',balance:8},'a');
      };
      legacy.onerror=()=>reject(legacy.error);
      legacy.onsuccess=()=>{legacy.result.close();resolve();};
    };
  });
  const db=await openPersonalStore();
  try{
    await addAccountChips(db,'a',1);
    assert.deepEqual((await readMovements(db,'a')).map(r=>[r.kind,r.balance]),[['previous',8],['refill',9]]);
  }finally{db.close();}
});
