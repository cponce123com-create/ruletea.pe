import {newPersonalRound,addPersonalEntry,removePersonalEntry,addPersonalWager,closePersonalRound,previewPersonalRound,personalSlots} from './personal-model.mjs';
import {randomIndex} from './model.mjs';
const DB='ruletea-personal-local', STORE='rounds', KEY='active', HISTORY_LIMIT=100;
export const personalNameKey=value=>value.normalize('NFC').trim().replace(/\s+/g,' ').toLocaleLowerCase('es');
export function openPersonalStore() {
  return new Promise((resolve,reject)=>{
    const request=indexedDB.open(DB,1);
    request.onupgradeneeded=()=>request.result.createObjectStore(STORE);
    request.onerror=()=>reject(Error('No se pudo abrir el almacenamiento local.'));
    request.onblocked=()=>reject(Error('Cierra otras pestañas de Ruletea para abrir el registro.'));
    request.onsuccess=()=>{const db=request.result;db.onversionchange=()=>db.close();resolve(db);};
  });
}
function validRound(round) {
  if(!round || !['open','previewed'].includes(round.status) || !Array.isArray(round.wagers) || round.wagers.length>1000) throw Error('El registro no es compatible; no se modificó.');
  let verified=newPersonalRound(round.id);
  for(const wager of round.wagers) verified=addPersonalWager(verified,wager);
  const persons=new Set(verified.wagers.map(w=>w.personId));
  const collected=round.collected ?? [], delivered=round.delivered ?? [];
  if(!Array.isArray(collected) || new Set(collected).size!==collected.length || collected.some(id=>!persons.has(id)) || !Array.isArray(delivered) || new Set(delivered).size!==delivered.length) throw Error('Confirmaciones inconsistentes; no se modificó el registro.');
  if(round.status==='open') {if(round.slot!==null || round.preview!==null || delivered.length) throw Error('Registro inconsistente.');return {...verified,collected,delivered};}
  const rebuilt=previewPersonalRound(closePersonalRound(verified),round.slot);
  if(JSON.stringify(rebuilt.preview)!==JSON.stringify(round.preview) || delivered.some(id=>!rebuilt.preview.people.some(p=>p.personId===id && p.matchedCents>0))) throw Error('El resultado guardado no es coherente; no se modificó.');
  return {...rebuilt,collected,delivered};
}
export function readPersonalRound(db) {
  return new Promise((resolve,reject)=>{const tx=db.transaction(STORE,'readonly');let value;const req=tx.objectStore(STORE).get(KEY);req.onsuccess=()=>{try{value=req.result===undefined?newPersonalRound(crypto.randomUUID()):validRound(req.result);}catch(e){reject(e);}};tx.oncomplete=()=>{if(value)resolve(value);};tx.onerror=()=>reject(Error('No se pudo leer el registro.'));});
}
export function readPersonalHistory(db) {
  return new Promise((resolve,reject)=>{const tx=db.transaction(STORE,'readonly'),req=tx.objectStore(STORE).getAll();let values=[];req.onsuccess=()=>{try{values=req.result.filter(r=>r.status==='previewed').map(validRound);}catch(e){reject(e);}};tx.oncomplete=()=>resolve(values);tx.onerror=()=>reject(Error('No se pudo leer el historial.'));});
}
export function changePersonalRound(db,action) {
  return new Promise((resolve,reject)=>{
    let tx;try {tx=db.transaction(STORE,'readwrite',{durability:'strict'});}catch{tx=db.transaction(STORE,'readwrite');}
    let result, failure;const store=tx.objectStore(STORE), req=store.get(KEY);
    function abort(error){failure=error;tx.abort();}
    req.onsuccess=()=>{try{
      const current=req.result===undefined?{...newPersonalRound(crypto.randomUUID()),collected:[],delivered:[]}:validRound(req.result);
      if(action.type==='new') {
        if(current.status!=='previewed') throw Error('Termina la ronda antes de comenzar otra.');
        if(current.preview.people.some(p=>p.matchedCents>0 && !current.delivered.includes(p.personId))) throw Error('Confirma las entregas de prueba pendientes antes de iniciar otra ronda.');
        const count=store.count();count.onsuccess=()=>{try{if(count.result>HISTORY_LIMIT)throw Error('Límite de historial alcanzado. Conserva los datos antes de continuar.');store.add(current,`history:${current.id}`);result={...newPersonalRound(crypto.randomUUID()),collected:[],delivered:[]};store.put(result,KEY);}catch(e){abort(e);}};
      } else {
        if(action.type==='add') {if(current.wagers.some(w=>personalNameKey(w.name)===personalNameKey(action.entry.name)) && !action.allowDuplicate)throw Error('Ya existe ese nombre. Revisa y confirma si es otra persona.');result=addPersonalEntry(current,action.entry);}
        else if(action.type==='remove') {if(current.collected?.includes(action.personId))throw Error('La entrada tiene un cobro de prueba confirmado y no se puede retirar.');result=removePersonalEntry(current,action.personId);}
        else if(action.type==='collect') {if(current.status!=='open' || !current.wagers.some(w=>w.personId===action.personId) || current.collected?.includes(action.personId))throw Error('No se puede confirmar el cobro.');result={...current,collected:[...(current.collected||[]),action.personId]};}
        else if(action.type==='deliver') {if(current.status!=='previewed' || !current.preview.people.some(p=>p.personId===action.personId && p.matchedCents>0) || current.delivered?.includes(action.personId))throw Error('No se puede confirmar la entrega.');result={...current,delivered:[...(current.delivered||[]),action.personId]};}
        else if(action.type==='spin') {if(current.wagers.some(w=>!current.collected?.includes(w.personId)))throw Error('Confirma todos los cobros de prueba antes de girar.');const slots=personalSlots();result=previewPersonalRound(closePersonalRound(current),slots[randomIndex(slots.length)].slot);}
        else throw Error('Acción desconocida');
        store.put(result,KEY);
      }
    }catch(e){abort(e);}};
    tx.oncomplete=()=>resolve(result);tx.onerror=()=>reject(failure || Error('No se confirmó el guardado.'));tx.onabort=()=>reject(failure || Error('Guardado cancelado.'));
  });
}

/** Validates the complete backup before a single atomic write; never overwrites a populated store. */
export function restorePersonalBackup(db,raw) {
  if(typeof raw!=='string' || raw.length>12*1024*1024) return Promise.reject(Error('El archivo supera el límite permitido.'));
  let records;
  try {
    const obj=JSON.parse(raw);
    if(!obj || obj.format!=='ruletea-personal-preview' || obj.version!==1 || !Array.isArray(obj.rounds) || obj.rounds.length<1 || obj.rounds.length>101) throw Error('Formato de respaldo incompatible.');
    records=obj.rounds.map(validRound);
    if(records.slice(1).some(r=>r.status!=='previewed') || new Set(records.map(r=>r.id)).size!==records.length) throw Error('El respaldo contiene rondas inválidas o duplicadas.');
  } catch(e) {return Promise.reject(Error(e.message || 'No se pudo leer el respaldo.'));}
  return new Promise((resolve,reject)=>{
    let tx;try{tx=db.transaction(STORE,'readwrite',{durability:'strict'});}catch{tx=db.transaction(STORE,'readwrite');}
    const store=tx.objectStore(STORE), count=store.count();let failure;
    count.onsuccess=()=>{try{if(count.result!==0)throw Error('Ya hay datos en este navegador. Usa un navegador o perfil vacío para restaurar.');store.add(records[0],KEY);for(const round of records.slice(1))store.add(round,`history:${round.id}`);}catch(e){failure=e;tx.abort();}};
    tx.oncomplete=()=>resolve(records[0]);tx.onerror=()=>reject(failure || Error('No se pudo restaurar.'));tx.onabort=()=>reject(failure || Error('Restauración cancelada.'));
  });
}
