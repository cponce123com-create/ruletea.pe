/** Rules foundation for a future in-person mode. This module does not record or process payments. */
export const PERSONAL_LAYOUT = Object.freeze([
  Object.freeze({id:'1', count:21}), Object.freeze({id:'2', count:13}),
  Object.freeze({id:'5', count:7}), Object.freeze({id:'10', count:4}),
  Object.freeze({id:'usd10', count:4}), Object.freeze({id:'usd20', count:2}),
  Object.freeze({id:'phone', count:2}), Object.freeze({id:'cheque', count:1}),
]);
const numeric = Object.freeze({'1':1,'2':2,'5':5,'10':10});
const categories = new Set(PERSONAL_LAYOUT.map(entry=>entry.id));
export function personalSlots() {
  return PERSONAL_LAYOUT.flatMap(({id,count}) => Array.from({length:count}, (_,i)=>({id,slot:`${id}-${i+1}`})));
}
/** Positive integer cents only. Special outcomes remain unsettled pending an explicit rule. */
export function previewPersonalSettlement(wagers, result) {
  if (!Array.isArray(wagers) || wagers.length===0 || wagers.length>1000 || !categories.has(result)) throw Error('Datos inválidos');
  let total=0, matched=0;
  for (const wager of wagers) {
    if (!wager || !categories.has(wager.category) || !Number.isSafeInteger(wager.cents) || wager.cents<=0) throw Error('Apuesta inválida');
    total+=wager.cents;
    if (wager.category===result) matched+=wager.cents;
    if (!Number.isSafeInteger(total) || !Number.isSafeInteger(matched)) throw Error('Monto demasiado grande');
  }
  if (!(result in numeric)) return {totalCents:total,matchedCents:matched,status:'special_rule_pending'};
  const payment=matched*numeric[result];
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
export function addPersonalWager(round, wager) {
  if(!round || round.status!=='open') throw Error('La ronda no admite apuestas');
  if(!wager || typeof wager.id!=='string' || !idPattern.test(wager.id) || typeof wager.personId!=='string' || !idPattern.test(wager.personId) ||
     typeof wager.name!=='string' || !wager.name.trim() || wager.name.length>60 || /[\u0000-\u001f\u007f]/.test(wager.name) ||
     !categories.has(wager.category) || !Number.isSafeInteger(wager.cents) || wager.cents<=0) throw Error('Apuesta inválida');
  if(round.wagers.length>=1000 || round.wagers.some(x=>x.id===wager.id)) throw Error('Apuesta duplicada o límite alcanzado');
  const existing=round.wagers.find(x=>x.personId===wager.personId);
  if(existing && existing.name!==wager.name.trim()) throw Error('El participante tiene otro nombre');
  if(!existing && new Set(round.wagers.map(x=>x.personId)).size>=500) throw Error('Límite de participantes');
  const copy=Object.freeze({id:wager.id,personId:wager.personId,name:wager.name.trim(),category:wager.category,cents:wager.cents});
  round.wagers.reduce((sum,x)=>safeAdd(sum,x.cents),copy.cents);
  return Object.freeze({...round,wagers:Object.freeze([...round.wagers,copy])});
}
export function closePersonalRound(round) {
  if(!round || round.status!=='open' || round.wagers.length===0) throw Error('No se puede cerrar la ronda');
  return Object.freeze({...round,status:'closed'});
}
/** Slot must come from the event's recorded selection; no random number is generated here. */
export function previewPersonalRound(round, slotId) {
  if(!round || round.status!=='closed') throw Error('La ronda debe estar cerrada');
  const slot=personalSlots().find(x=>x.slot===slotId);
  if(!slot) throw Error('Casilla inválida');
  const grouped=new Map();
  for(const wager of round.wagers) {
    if(!grouped.has(wager.personId)) grouped.set(wager.personId,{personId:wager.personId,name:wager.name,wagers:[]});
    grouped.get(wager.personId).wagers.push(wager);
  }
  const people=Object.freeze(Array.from(grouped.values(),person=>Object.freeze({personId:person.personId,name:person.name,...previewPersonalSettlement(person.wagers,slot.id)})));
  const totalCents=people.reduce((sum,p)=>safeAdd(sum,p.totalCents),0);
  const special=people.some(p=>p.status==='special_rule_pending');
  const preview={status:special?'special_rule_pending':'numeric_preview',totalCents,people};
  if(!special) preview.paymentCents=people.reduce((sum,p)=>safeAdd(sum,p.paymentCents),0);
  return Object.freeze({...round,status:'previewed',slot:slot.slot,preview:Object.freeze(preview)});
}
