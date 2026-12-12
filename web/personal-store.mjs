import {newPersonalRound,addPersonalEntry,removePersonalEntry,addPersonalWager,closePersonalRound,previewPersonalRound,personalSlots} from './personal-model.mjs';
import {randomIndex} from './model.mjs';
const DB='ruletea-personal-manual-v2', STORE='rounds', KEY='active', HISTORY_LIMIT=100;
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
export function validRound(round) {
  if(!round || !['open','previewed'].includes(round.status) || !Array.isArray(round.wagers) || round.wagers.length>1000) throw Error('El registro no es compatible; no se modificó.');
  let verified=newPersonalRound(round.id);
  for(const wager of round.wagers) verified=addPersonalWager(verified,wager);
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
  return {...rebuilt,collected,delivered,prizes};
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
        if(current.preview.status==='manual_pending') throw Error('Registra el multiplicador antes de iniciar otra ronda.');

        const count=store.count();count.onsuccess=()=>{try{if(count.result>HISTORY_LIMIT)throw Error('Límite de historial alcanzado. Conserva los datos antes de continuar.');store.add(current,`history:${current.id}`);result={...newPersonalRound(crypto.randomUUID()),collected:[],delivered:[]};store.put(result,KEY);}catch(e){abort(e);}};
      } else {
        if(action.type==='add') {if(current.wagers.some(w=>personalNameKey(w.name)===personalNameKey(action.entry.name)) && !action.allowDuplicate)throw Error('Ya existe ese nombre. Revisa y confirma si es otra persona.');result=addPersonalEntry(current,action.entry);}
        else if(action.type==='remove') {result={...removePersonalEntry(current,action.personId),collected:(current.collected||[]).filter(id=>id!==action.personId)};}
        else if(action.type==='collect') {if(current.status!=='open' || !current.wagers.some(w=>w.personId===action.personId) || current.collected?.includes(action.personId))throw Error('No se puede confirmar el cobro.');result={...current,collected:[...(current.collected||[]),action.personId]};}
        else if(action.type==='bonus') {if(current.status!=='previewed'||!current.bonus||current.bonus.active||current.delivered.length)throw Error('El multiplicador no está disponible.');const bonus={...current.bonus,active:true};result=previewPersonalRound(closePersonalRound({...current,status:'open'}),current.slot,current.multiplier,bonus);}
        else if(action.type==='multiplier') {if(current.status!=='previewed' || current.preview.status!=='manual_pending')throw Error('La ronda no espera un multiplicador.');if(!Number.isSafeInteger(action.multiplier) || action.multiplier<1)throw Error('Introduce un multiplicador entero positivo.');const base=closePersonalRound({...current,status:'open'});result=previewPersonalRound(base,current.slot,action.multiplier,current.bonus??null);}
        else if(action.type==='deliver') {if(current.status!=='previewed' || current.preview.status==='manual_pending' || !current.preview.people.some(p=>p.personId===action.personId && p.matchedCents>0) || current.delivered?.includes(action.personId))throw Error('No se puede confirmar la entrega.');const special=current.preview.status==='special_preview';if(special&&!['Celular','Cheque','US$10','US$20'].includes(action.prize))throw Error('Selecciona el premio entregado.');result={...current,delivered:[...(current.delivered||[]),action.personId],prizes:special?{...(current.prizes||{}),[action.personId]:action.prize}:current.prizes||{}};}
        else if(action.type==='spin') {const slots=personalSlots(),bonus={category:['1','2','5','10'][randomIndex(4)],factor:1+randomIndex(5),active:action.activateBonus===true};result=previewPersonalRound(closePersonalRound(current),slots[randomIndex(slots.length)].slot,null,bonus);}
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
    if(!obj || obj.format!=='ruletea-personal-manual' || obj.version!==2 || !Array.isArray(obj.rounds) || obj.rounds.length<1 || obj.rounds.length>101) throw Error('Formato de respaldo incompatible.');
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
