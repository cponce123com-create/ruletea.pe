import {newPersonalRound,addPersonalEntry,removePersonalEntry,restorePersonalRound,closePersonalRound,previewPersonalRound,personalSlots} from './personal-model.mjs';
import {randomIndex} from './model.mjs';
const LOG='movements';
const DB='ruletea-personal-saldo-v3', STORE='rounds', ACCOUNTS='accounts', KEY='active', HISTORY_LIMIT=100;
export const personalNameKey=value=>value.normalize('NFC').trim().replace(/\s+/g,' ').toLocaleLowerCase('es');
export function openPersonalStore() {
  return new Promise((resolve,reject)=>{
    const request=indexedDB.open(DB,2);
    request.onupgradeneeded=event=>{
      const db=request.result;
      if(event.oldVersion===0){
        db.createObjectStore(STORE);
        db.createObjectStore(ACCOUNTS);
      }
      const log=db.createObjectStore(LOG,{autoIncrement:true});
      log.createIndex('person','personId');
      if(event.oldVersion===1){
        const tx=request.transaction, all=tx.objectStore(ACCOUNTS).getAll();
        all.onsuccess=()=>{
          for(const account of all.result) record(tx,account,'previous',account.balance);
        };
      }
    };
    request.onerror=()=>reject(Error('No se pudo abrir el almacenamiento local.'));
    request.onblocked=()=>reject(Error('Cierra otras pestañas de Ruletea para abrir el registro.'));
    request.onsuccess=()=>{const db=request.result;db.onversionchange=()=>db.close();resolve(db);};
  });
}
export function validRound(round) {
  if(!round || !['open','previewed'].includes(round.status) || !Array.isArray(round.wagers) || round.wagers.length>1000) throw Error('El registro no es compatible; no se modificó.');
  const verified=restorePersonalRound(round.id,round.wagers);
  const persons=new Set(verified.wagers.map(w=>w.personId));
  const collected=round.collected ?? [], delivered=round.delivered ?? [];
  if(!Array.isArray(collected) || new Set(collected).size!==collected.length || collected.some(id=>!persons.has(id)) || !Array.isArray(delivered) || new Set(delivered).size!==delivered.length) throw Error('Confirmaciones inconsistentes; no se modificó el registro.');
  if(round.status==='open') {if(round.slot!==null || round.preview!==null || delivered.length) throw Error('Registro inconsistente.');return {...verified,collected,delivered};}
  const slot=personalSlots().find(s=>s.slot===round.slot);
  if(!slot || (['1','2','5','10','tesoro'].includes(slot.id) && round.multiplier!=null)) throw Error('Multiplicador inconsistente.');
  const rebuilt=previewPersonalRound(closePersonalRound(verified),round.slot,round.multiplier??null,round.bonus??null);
  const prizes=round.prizes??{};
  if(!prizes || Array.isArray(prizes) || typeof prizes!=='object' || Object.keys(prizes).some(id=>slot.id!=='tesoro' || !delivered.includes(id) || !['Celular','Cheque','US$10','US$20'].includes(prizes[id])) || (slot.id==='tesoro' && delivered.some(id=>!prizes[id])) || (rebuilt.preview.status==='manual_pending' && delivered.length)) throw Error('Entregas inconsistentes.');
  if(JSON.stringify(rebuilt.preview)!==JSON.stringify(round.preview) || delivered.some(id=>!rebuilt.preview.people.some(p=>p.personId===id && p.matchedCents>0))) throw Error('El resultado guardado no es coherente; no se modificó.');
  if(typeof round.settled!=='boolean'||(round.settled&&rebuilt.preview.status==='manual_pending')||(round.readyAt!==undefined&&(!Number.isSafeInteger(round.readyAt)||round.readyAt<0))||(round.finished!==undefined&&typeof round.finished!=='boolean')||(round.finished===false&&round.settled))throw Error('Estado de saldo inválido.');return {...rebuilt,collected,delivered,prizes,settled:round.settled,...(round.readyAt===undefined?{}:{readyAt:round.readyAt}),...(round.finished===undefined?{}:{finished:round.finished})};
}
export function readPersonalRound(db) {
  return new Promise((resolve,reject)=>{const tx=db.transaction(STORE,'readonly');let value;const req=tx.objectStore(STORE).get(KEY);req.onsuccess=()=>{try{value=req.result===undefined?newPersonalRound(crypto.randomUUID()):validRound(req.result);}catch(e){reject(e);}};tx.oncomplete=()=>{if(value)resolve(value);};tx.onerror=()=>reject(Error('No se pudo leer el registro.'));});
}
export function readPersonalHistory(db) {
  return new Promise((resolve,reject)=>{const tx=db.transaction(STORE,'readonly'),req=tx.objectStore(STORE).getAll();let values=[];req.onsuccess=()=>{try{values=req.result.filter(r=>r.status==='previewed' && r.finished!==false && (r.readyAt??0)<=Date.now()).map(validRound);}catch(e){reject(e);}};tx.oncomplete=()=>resolve(values);tx.onerror=()=>reject(Error('No se pudo leer el historial.'));});
}
export function changePersonalRound(db,action) {
  return new Promise((resolve,reject)=>{
    let tx;try {tx=db.transaction([STORE,ACCOUNTS,LOG],'readwrite',{durability:'strict'});}catch{tx=db.transaction([STORE,ACCOUNTS,LOG],'readwrite');}
    let result, failure;const store=tx.objectStore(STORE), accounts=tx.objectStore(ACCOUNTS), req=store.get(KEY);
    function abort(error){failure=error;tx.abort();}
    req.onsuccess=()=>{try{
      const current=req.result===undefined?{...newPersonalRound(crypto.randomUUID()),collected:[],delivered:[]}:validRound(req.result);
      if(action.type==='new') {
        if(current.status!=='previewed') throw Error('Termina la ronda antes de comenzar otra.');
        if(current.preview.status==='manual_pending' || !current.settled) throw Error('Finaliza el resultado antes de iniciar otra ronda.');

        const count=store.count();count.onsuccess=()=>{try{if(count.result>HISTORY_LIMIT)throw Error('Límite de historial alcanzado. Conserva los datos antes de continuar.');store.add(current,`history:${current.id}`);result={...newPersonalRound(crypto.randomUUID()),collected:[],delivered:[]};store.put(result,KEY);}catch(e){abort(e);}};
      } else {
        if(action.type==='add') {const entry=action.entry,accountReq=accounts.get(entry.personId);accountReq.onsuccess=()=>{try{const account=validateAccount(accountReq.result);if(account.name!==entry.name)throw Error('Participante inválido.');const used=entry.chips.reduce((sum,n)=>sum+n,0);if(!Number.isSafeInteger(used)||used>account.balance)throw Error('Saldo insuficiente. Revisa las fichas disponibles.');result=addPersonalEntry(current,entry);adjust(tx,account,'entry',-used,current.id);store.put(result,KEY);}catch(e){abort(e);}};return;}
        else if(action.type==='remove') {const wagers=current.wagers.filter(w=>w.personId===action.personId),accountReq=accounts.get(action.personId);accountReq.onsuccess=()=>{try{const account=validateAccount(accountReq.result),refund=wagers.reduce((sum,w)=>sum+w.cents/50,0);if(!Number.isSafeInteger((account.balance+refund)*50))throw Error('Saldo demasiado grande.');result={...removePersonalEntry(current,action.personId),collected:(current.collected||[]).filter(id=>id!==action.personId)};adjust(tx,account,'refund',refund,current.id);store.put(result,KEY);}catch(e){abort(e);}};return;}
        else if(action.type==='finish') {if(current.status!=='previewed'||(current.readyAt??0)>Date.now())throw Error('El giro aún no ha terminado.');result={...current,finished:true};}
        else if(action.type==='settle') {if(current.finished===false||current.status!=='previewed'||current.settled||current.preview.status==='manual_pending'||(current.readyAt??0)>Date.now())throw Error('La ronda no está lista para acreditar fichas.');let remaining=current.preview.people.length;result={...current,settled:true};if(!remaining)throw Error('No hay participantes.');for(const person of current.preview.people){const request=accounts.get(person.personId);request.onsuccess=()=>{try{const account=validateAccount(request.result),credit=person.paymentCents/50;if(!Number.isSafeInteger(credit)||!Number.isSafeInteger((account.balance+credit)*50))throw Error('Saldo demasiado grande.');adjust(tx,account,'prize',credit,current.id);if(--remaining===0)store.put(result,KEY);}catch(e){abort(e);}};}return;}
        else if(action.type==='collect') {if(current.status!=='open' || !current.wagers.some(w=>w.personId===action.personId) || current.collected?.includes(action.personId))throw Error('No se puede confirmar el cobro.');result={...current,collected:[...(current.collected||[]),action.personId]};}
        else if(action.type==='bonus') {if(current.status!=='previewed'||!current.bonus||current.bonus.active||current.delivered.length||current.settled||current.finished===true)throw Error('El multiplicador no está disponible.');const bonus={...current.bonus,active:true};result=previewPersonalRound(closePersonalRound({...current,status:'open'}),current.slot,current.multiplier,bonus);}
        else if(action.type==='multiplier') {if(current.status!=='previewed' || current.preview.status!=='manual_pending' || current.settled || current.finished===false || (current.readyAt??0)>Date.now())throw Error('La ronda no espera un multiplicador.');if(!Number.isSafeInteger(action.multiplier) || action.multiplier<1)throw Error('Introduce un multiplicador entero positivo.');const base=closePersonalRound({...current,status:'open'});result=previewPersonalRound(base,current.slot,action.multiplier,current.bonus??null);}
        else if(action.type==='deliver') {if(current.status!=='previewed' || current.preview.status==='manual_pending' || current.finished===false || (current.readyAt??0)>Date.now() || !current.preview.people.some(p=>p.personId===action.personId && p.matchedCents>0) || current.delivered?.includes(action.personId))throw Error('No se puede confirmar la entrega.');const special=current.preview.status==='special_preview';if(special&&!['Celular','Cheque','US$10','US$20'].includes(action.prize))throw Error('Selecciona el premio entregado.');result={...current,delivered:[...(current.delivered||[]),action.personId],prizes:special?{...(current.prizes||{}),[action.personId]:action.prize}:current.prizes||{}};}
        else if(action.type==='spin') {const slots=personalSlots(),bonus={category:['1','2','5','10'][randomIndex(4)],factor:1+randomIndex(5),active:action.activateBonus===true};result={...previewPersonalRound(closePersonalRound(current),slots[randomIndex(slots.length)].slot,null,bonus),settled:false,finished:false,readyAt:Date.now()+(action.reducedMotion===true?0:30000)};}
        else throw Error('Acción desconocida');
        store.put(result,KEY);
      }
    }catch(e){abort(e);}};
    tx.oncomplete=()=>resolve(result);tx.onerror=()=>reject(failure || Error('No se confirmó el guardado.'));tx.onabort=()=>reject(failure || Error('Guardado cancelado.'));
  });
}

function record(tx,account,kind,delta,roundId=null){
  tx.objectStore(LOG).add({personId:account.id,kind,delta,balance:account.balance,roundId,at:Date.now()});
}
function adjust(tx,account,kind,delta,roundId){
  if(!delta) return;
  const next=validateAccount({...account,balance:account.balance+delta});
  tx.objectStore(ACCOUNTS).put(next,next.id);
  record(tx,next,kind,delta,roundId);
}
export function readMovements(db,id){
  return new Promise((resolve,reject)=>{
    const req=db.transaction(LOG).objectStore(LOG).index('person').getAll(id);
    req.onsuccess=()=>resolve(req.result);
    req.onerror=()=>reject(Error('No se pudo consultar el historial de fichas.'));
  });
}

function validateLog(rows,people,rounds){
  const totals=new Map(), ids=new Set(people.map(p=>p.id));
  const roundIds=new Set(rounds.map(r=>r.id));
  const invalid=()=>{throw Error('Historial de fichas inconsistente.');};
  if(!Array.isArray(rows)) invalid();
  const safe=rows.map(row=>{
    const {personId,kind,delta,balance,roundId,at}=row;
    const first=!totals.has(personId);
    if(!ids.has(personId)||!Number.isSafeInteger(at)||at<0||at>8640000000000000||
       !Number.isSafeInteger(delta)||!Number.isSafeInteger(balance*50)||balance<0||
       balance!==(totals.get(personId)??0)+delta) invalid();
    if(first){
      if(!['initial','previous'].includes(kind)||roundId!==null) invalid();
    }else{
      if(!['entry','prize','refund','refill'].includes(kind)||
         (kind==='entry'?delta>=0:delta<=0)||
         (kind==='refill'?roundId!==null:!roundIds.has(roundId))) invalid();
    }
    totals.set(personId,balance);
    return {personId,kind,delta,balance,roundId,at};
  });
  if(people.some(p=>totals.get(p.id)!==p.balance)) invalid();
  return safe;
}

function validateAccount(account){if(!account||typeof account.id!=='string'||!/^[A-Za-z0-9_-]{1,64}$/.test(account.id)||typeof account.name!=='string'||!account.name.trim()||account.name.length>60||/[\u0000-\u001f\u007f]/.test(account.name)||!Number.isSafeInteger(account.balance)||account.balance<0||!Number.isSafeInteger(account.balance*50))throw Error('Saldo de participante inválido.');return {id:account.id,name:account.name,balance:account.balance};}
export function readAccounts(db){return new Promise((resolve,reject)=>{const tx=db.transaction(ACCOUNTS,'readonly'),req=tx.objectStore(ACCOUNTS).getAll();req.onsuccess=()=>{try{resolve(req.result.map(validateAccount));}catch(e){reject(e);}};req.onerror=()=>reject(Error('No se pudieron leer los saldos.'));});}
export function createAccount(db,{id,name,balance,allowDuplicate=false}){let account;try{account=validateAccount({id,name:name.trim(),balance});}catch(e){return Promise.reject(e);}return new Promise((resolve,reject)=>{const tx=db.transaction([ACCOUNTS,LOG],'readwrite'),store=tx.objectStore(ACCOUNTS),all=store.getAll();let failure;all.onsuccess=()=>{try{if(!allowDuplicate&&all.result.some(x=>personalNameKey(x.name)===personalNameKey(account.name)))throw Error('Ese nombre ya existe. Revisa y confirma que sea otra persona.');store.add(account,account.id);record(tx,account,'initial',account.balance);}catch(e){failure=e;tx.abort();}};tx.oncomplete=()=>resolve(account);tx.onabort=()=>reject(failure||Error('No se pudo guardar el saldo.'));tx.onerror=()=>reject(failure||Error('No se pudo guardar el saldo.'));});}
export function addAccountChips(db,id,chips){if(!Number.isSafeInteger(chips)||chips<1)return Promise.reject(Error('Ingresa una cantidad positiva de fichas.'));return new Promise((resolve,reject)=>{const tx=db.transaction([ACCOUNTS,LOG],'readwrite'),store=tx.objectStore(ACCOUNTS),req=store.get(id);let result,failure;req.onsuccess=()=>{try{const account=validateAccount(req.result);if(!Number.isSafeInteger((account.balance+chips)*50))throw Error('Saldo demasiado grande.');result={...account,balance:account.balance+chips};store.put(result,id);record(tx,result,'refill',chips);}catch(e){failure=e;tx.abort();}};tx.oncomplete=()=>resolve(result);tx.onabort=()=>reject(failure||Error('No se pudo agregar fichas.'));tx.onerror=()=>reject(failure||Error('No se pudo agregar fichas.'));});}

/** Single consistent snapshot of rounds and balances. */
export function readPersonalBackup(db){return new Promise((resolve,reject)=>{const tx=db.transaction([STORE,ACCOUNTS,LOG],'readonly'),rounds=tx.objectStore(STORE).getAll(),activeReq=tx.objectStore(STORE).get(KEY),people=tx.objectStore(ACCOUNTS).getAll(),log=tx.objectStore(LOG).getAll();let result;tx.oncomplete=()=>{try{const active=activeReq.result?validRound(activeReq.result):newPersonalRound(crypto.randomUUID()),all=rounds.result.map(validRound);result={format:'ruletea-personal-saldo',version:4,movements:log.result,createdAt:new Date().toISOString(),rounds:[active,...all.filter(r=>r.id!==active.id)],accounts:people.result.map(validateAccount)};resolve(result);}catch(e){reject(e);}};tx.onerror=()=>reject(Error('No se pudo leer el respaldo.'));});}
/** Validates all records before writing them in one transaction; never overwrites. */
export function restorePersonalBackup(db,raw){
  if(typeof raw!=='string'||raw.length>12*1024*1024)return Promise.reject(Error('El archivo supera el límite permitido.'));
  let active,history,people,movements;
  try{const obj=JSON.parse(raw);if(!obj||obj.format!=='ruletea-personal-saldo'||![3,4].includes(obj.version)||!Array.isArray(obj.rounds)||obj.rounds.length<1||obj.rounds.length>101||!Array.isArray(obj.accounts)||obj.accounts.length>500)throw Error('Formato de respaldo incompatible.');[active,...history]=obj.rounds.map(validRound);people=obj.accounts.map(validateAccount);movements=obj.version===4?validateLog(obj.movements,people,[active,...history]):null;const ids=new Set(people.map(p=>p.id));if(ids.size!==people.length||new Set(obj.rounds.map(r=>r.id)).size!==obj.rounds.length||history.some(r=>r.status!=='previewed'||!r.settled)||obj.rounds.some(r=>r.wagers.some(w=>!ids.has(w.personId))))throw Error('El respaldo contiene datos inconsistentes.');}catch(e){return Promise.reject(Error(e.message||'No se pudo leer el respaldo.'));}
  return new Promise((resolve,reject)=>{const tx=db.transaction([STORE,ACCOUNTS,LOG],'readwrite'),rounds=tx.objectStore(STORE),accounts=tx.objectStore(ACCOUNTS),count=rounds.count(),other=accounts.count();let failure;other.onsuccess=()=>{try{if(count.result!==0||other.result!==0)throw Error('Ya hay datos en este navegador. Usa un perfil vacío para restaurar.');rounds.add(active,KEY);for(const r of history)rounds.add(r,`history:${r.id}`);for(const person of people){
    accounts.add(person,person.id);
    if(!movements) record(tx,person,'previous',person.balance);
  }
  if(movements) for(const row of movements)tx.objectStore(LOG).add(row);}catch(e){failure=e;tx.abort();}};tx.oncomplete=()=>resolve(active);tx.onabort=()=>reject(failure||Error('Restauración cancelada.'));tx.onerror=()=>reject(failure||Error('No se pudo restaurar.'));});
}

/** Export old records without interpreting them as account balances. */
export function readLegacyPersonalBackup(){return new Promise((resolve,reject)=>{const request=indexedDB.open('ruletea-personal-manual-v2');request.onupgradeneeded=()=>request.transaction.abort();request.onerror=()=>reject(Error('No se encontraron registros anteriores en este navegador.'));request.onsuccess=()=>{const db=request.result;if(!db.objectStoreNames.contains('rounds')){db.close();reject(Error('No se encontraron registros anteriores.'));return;}const tx=db.transaction('rounds','readonly'),store=tx.objectStore('rounds'),active=store.get('active'),all=store.getAll();tx.oncomplete=()=>{try{if(!active.result)throw Error('No se encontraron registros anteriores.');resolve({format:'ruletea-personal-manual',version:2,createdAt:new Date().toISOString(),rounds:[active.result,...all.result.filter(r=>r.id!==active.result.id)]});}catch(e){reject(e);}finally{db.close();}};tx.onerror=()=>{db.close();reject(Error('No se pudieron leer los registros anteriores.'));};};});}
