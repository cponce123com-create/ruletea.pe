/** Rules foundation for a future in-person mode. This module does not record or process payments. */
export const PERSONAL_LAYOUT = Object.freeze([
  Object.freeze({id:'1', count:21}), Object.freeze({id:'2', count:13}),
  Object.freeze({id:'5', count:7}), Object.freeze({id:'10', count:4}),
  Object.freeze({id:'moneda', count:4}), Object.freeze({id:'cofres', count:2}),
  Object.freeze({id:'ruta', count:2}), Object.freeze({id:'tesoro', count:1}),
]);
const numeric = Object.freeze({'1':1,'2':2,'5':5,'10':10});
const categories = new Set(PERSONAL_LAYOUT.map(entry=>entry.id));
export function personalSlots() {
  // Spread repeated categories around the wheel with deterministic weighted round-robin.
  const weights=PERSONAL_LAYOUT.map(x=>x.count), current=weights.map(()=>0), taken=weights.map(()=>0), out=[];
  for(let n=0;n<54;n++) {
    let best=-1;
    for(let i=0;i<weights.length;i++) { current[i]+=weights[i];if(taken[i]<weights[i] && (best<0 || current[i]>current[best])) best=i; }
    current[best]-=54;taken[best]++;out.push({id:PERSONAL_LAYOUT[best].id,slot:`${PERSONAL_LAYOUT[best].id}-${taken[best]}`});
  }
  return out;
}
/** Positive integer cents only. Special outcomes award one physical prize per matching person, without returning the stake. */
export function previewPersonalSettlement(wagers, result, multiplier=null, bonus=null) {
  if (!Array.isArray(wagers) || wagers.length===0 || wagers.length>1000 || !categories.has(result)) throw Error('Datos inválidos');
  let total=0, matched=0;
  for (const wager of wagers) {
    if (!wager || !categories.has(wager.category) || !Number.isSafeInteger(wager.cents) || wager.cents<=0 || wager.cents%50!==0) throw Error('Apuesta inválida');
    total+=wager.cents;
    if (wager.category===result) matched+=wager.cents;
    if (!Number.isSafeInteger(total) || !Number.isSafeInteger(matched)) throw Error('Monto demasiado grande');
  }
  if (result==='tesoro') return {totalCents:total,matchedCents:matched,paymentCents:0,netCents:-total,prizeCount:matched>0?1:0,status:'special_preview'};
  if (!(result in numeric) && multiplier===null) return {totalCents:total,matchedCents:matched,paymentCents:0,netCents:-total,status:'manual_pending'};
  if (!(result in numeric) && (!Number.isSafeInteger(multiplier) || multiplier<1)) throw Error('Multiplicador inválido');
  const extra=bonus?.active && bonus.category===result ? bonus.factor : 1;
  const payment=matched*(numeric[result] ?? multiplier)*extra;
  if (!Number.isSafeInteger(payment)) throw Error('Monto demasiado grande');
  return {totalCents:total,matchedCents:matched,paymentCents:payment,netCents:payment-total,status:'numeric_preview'};
}

// Pure state-machine prototype: callers are responsible for durability, identity and access control.
const idPattern=/^[A-Za-z0-9_-]{1,64}$/;
const safeAdd=(a,b)=>{const v=a+b;if(!Number.isSafeInteger(v)) throw Error('Monto demasiado grande');return v;};
export function newPersonalRound(id) {
  if(typeof id!=='string' || !idPattern.test(id)) throw Error('Identificador inválido');
  return Object.freeze({id,status:'open',wagers:Object.freeze([]),slot:null,preview:null});
}
function validatePersonalWager(wager) {
  if(!wager || typeof wager.id!=='string' || !idPattern.test(wager.id) || typeof wager.personId!=='string' || !idPattern.test(wager.personId) ||
     typeof wager.name!=='string' || !wager.name.trim() || wager.name.length>60 || /[\u0000-\u001f\u007f]/.test(wager.name) ||
     !categories.has(wager.category) || !Number.isSafeInteger(wager.cents) || wager.cents<=0 || wager.cents%50!==0) throw Error('Apuesta inválida');
  return Object.freeze({id:wager.id,personId:wager.personId,name:wager.name.trim(),category:wager.category,cents:wager.cents});
}

/** Rebuild a saved round in one pass while retaining all input validation. */
export function restorePersonalRound(id, wagers) {
  const round=newPersonalRound(id);
  if(!Array.isArray(wagers) || wagers.length>1000) throw Error('Apuesta duplicada o límite alcanzado');
  const ids=new Set(), people=new Map(), safe=[];let total=0;
  for(const wager of wagers){
    const item=validatePersonalWager(wager);
    if(ids.has(item.id))throw Error('Apuesta duplicada o límite alcanzado');
    ids.add(item.id);
    if(people.has(item.personId) && people.get(item.personId)!==item.name)throw Error('El participante tiene otro nombre');
    if(!people.has(item.personId) && people.size>=500)throw Error('Límite de participantes');
    people.set(item.personId,item.name);total=safeAdd(total,item.cents);safe.push(item);
  }
  return Object.freeze({...round,wagers:Object.freeze(safe)});
}
export function addPersonalWager(round, wager) {
  if(!round || round.status!=='open') throw Error('La ronda no admite apuestas');
  const copy=validatePersonalWager(wager);
  if(round.wagers.length>=1000 || round.wagers.some(x=>x.id===wager.id)) throw Error('Apuesta duplicada o límite alcanzado');
  const existing=round.wagers.find(x=>x.personId===wager.personId);
  if(existing && existing.name!==wager.name.trim()) throw Error('El participante tiene otro nombre');
  if(!existing && new Set(round.wagers.map(x=>x.personId)).size>=500) throw Error('Límite de participantes');
  round.wagers.reduce((sum,x)=>safeAdd(sum,x.cents),copy.cents);
  return Object.freeze({...round,wagers:Object.freeze([...round.wagers,copy])});
}
export function closePersonalRound(round) {
  if(!round || round.status!=='open' || round.wagers.length===0) throw Error('No se puede cerrar la ronda');
  return Object.freeze({...round,status:'closed'});
}
/** Slot must come from the event's recorded selection; no random number is generated here. */
export function previewPersonalRound(round, slotId, multiplier=null, bonus=null) {
  if(bonus!==null && (!bonus || !['1','2','5','10'].includes(bonus.category) || !Number.isInteger(bonus.factor) || bonus.factor<1 || bonus.factor>5 || typeof bonus.active!=='boolean')) throw Error('Multiplicador de rueda inválido');
  if(!round || round.status!=='closed') throw Error('La ronda debe estar cerrada');
  const slot=personalSlots().find(x=>x.slot===slotId);
  if(!slot) throw Error('Casilla inválida');
  const grouped=new Map();
  for(const wager of round.wagers) {
    if(!grouped.has(wager.personId)) grouped.set(wager.personId,{personId:wager.personId,name:wager.name,wagers:[]});
    grouped.get(wager.personId).wagers.push(wager);
  }
  const people=Object.freeze(Array.from(grouped.values(),person=>Object.freeze({personId:person.personId,name:person.name,...previewPersonalSettlement(person.wagers,slot.id,multiplier,bonus)})));
  const totalCents=people.reduce((sum,p)=>safeAdd(sum,p.totalCents),0);
  const special=people.some(p=>p.status==='special_preview');
  const pending=people.some(p=>p.status==='manual_pending');
  const preview={status:special?'special_preview':pending?'manual_pending':'numeric_preview',totalCents,people};
  preview.paymentCents=people.reduce((sum,p)=>safeAdd(sum,p.paymentCents),0);
  if(special) preview.prizeCount=people.reduce((sum,p)=>safeAdd(sum,p.prizeCount),0);
  return Object.freeze({...round,status:'previewed',slot:slot.slot,multiplier,bonus,preview:Object.freeze(preview)});
}

/** One participant, one atomic entry containing one or more S/0.50 chip selections. */
export function addPersonalEntry(round, {personId, name, chips, ids}) {
  if (!Array.isArray(chips) || chips.length!==PERSONAL_LAYOUT.length || !Array.isArray(ids) || ids.length!==PERSONAL_LAYOUT.length) throw Error('Selección inválida');
  if (chips.some((n,i)=>!Number.isSafeInteger(n) || n<0 || n>(PERSONAL_LAYOUT[i].id==='tesoro'?1:5)) || !chips.some(n=>n>0)) throw Error('Máximo 5 fichas por opción y 1 en El Gran Tesoro.');
  if (round.wagers.some(w=>w.personId===personId)) throw Error('Participante ya registrado');
  let next=round;
  for(let i=0;i<chips.length;i++) if(chips[i]>0) next=addPersonalWager(next,{id:ids[i],personId,name,category:PERSONAL_LAYOUT[i].id,cents:chips[i]*50});
  return next;
}
export function removePersonalEntry(round,personId) {
  if (!round || round.status!=='open') throw Error('La ronda no admite cambios');
  if (!round.wagers.some(w=>w.personId===personId)) throw Error('Participante no encontrado');
  return Object.freeze({...round,wagers:Object.freeze(round.wagers.filter(w=>w.personId!==personId))});
}
