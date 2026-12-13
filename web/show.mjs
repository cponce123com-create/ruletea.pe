import {personalSlots} from './personal-model.mjs';
export const labels={'1':'1×','2':'2×','5':'5×','10':'10×',moneda:'La Moneda Dorada',cofres:'Los Cofres del Inca',ruta:'La Ruta del Tesoro',tesoro:'El Gran Tesoro'},
  short={'1':'1','2':'2','5':'5','10':'10',moneda:'MON',cofres:'COF',ruta:'RUTA',tesoro:'GRAN'},
  colors={'1':'#507abf','2':'#d5a34e','5':'#b373aa','10':'#56a894',moneda:'#d7695d',cofres:'#bf8654',ruta:'#d48fb7',tesoro:'#6e9dbe'};
const slots=personalSlots();
export const wheelFace=slots.map(slot=>({color:colors[slot.id],label:short[slot.id]}));

// Only presentation data crosses this boundary. Never forward the source round.
export function publicFrame(round,angle,moving,zoom,bonus,now=Date.now()){
  const closed=round?.status==='previewed';
  const finished=closed && round.finished!==false && (round.readyAt??0)<=now && !moving;
  const winner=finished?slots.find(item=>item.slot===round.slot)?.id:null;
  const phase=moving?'moving':winner?'done':closed?'pending':'idle';
  const extra=finished?round.bonus:moving?bonus:null;
  return {
    phase, winner, angle:phase==='pending'?0:angle, zoom:zoom&&(moving||!!winner),
    bonus:extra?.active?'Multiplicador '+extra.factor+'× para el número '+extra.category:''
  };
}
