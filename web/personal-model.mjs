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
