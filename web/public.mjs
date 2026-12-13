import {createStage} from './stage.mjs';
import {wheelFace, labels, short, colors} from './show.mjs';

const $=id=>document.getElementById(id);
const stage=createStage(document.querySelector('canvas'));
document.querySelector('.show-bar').append(document.querySelector('.stage-audio'));
for(const id of ['moneda','cofres','ruta','tesoro']){
  const row=document.createElement('div'), badge=document.createElement('b');
  badge.textContent=short[id];
  badge.style.backgroundColor=colors[id];
  row.append(badge,labels[id]);
  $('key').append(row);
}
$('expand').onclick=async()=>{
  try {
    if(document.fullscreenElement) await document.exitFullscreen();
    else await document.documentElement.requestFullscreen();
  } catch { $('expand').textContent='Pantalla completa no disponible'; }
};
document.onfullscreenchange=()=>{
  $('expand').textContent=document.fullscreenElement?'Salir':'Pantalla completa';
};
const reduced=matchMedia('(prefers-reduced-motion: reduce)');
let last=null, received=0;
stage.draw(wheelFace,0,false);
function display(frame){
  received=Date.now();
  if(frame.phase!==last?.phase || frame.winner!==last?.winner){
    $('phase').textContent=frame.winner?'RESULTADO':'RULETA DE 54 CASILLAS';
    $('announcement').textContent=labels[frame.winner]??({
      idle:'Próxima ronda',moving:'Girando…',pending:'Esperando resultado'
    })[frame.phase];
    if(frame.winner && last?.phase==='moving') stage.finish();
  }
  if(frame.bonus!==last?.bonus) $('extra').textContent=frame.bonus;
  if(!last || frame.angle!==last.angle || frame.phase!==last.phase || frame.zoom!==last.zoom){
    $('projection').classList.toggle('zoom',frame.zoom&&!reduced.matches);
    if(!reduced.matches || frame.phase!=='moving') stage.draw(wheelFace,frame.angle,frame.phase==='moving');
  }
  last=frame;
}
function offline(){
  last=null;
  $('projection').classList.remove('zoom');
  stage.draw(wheelFace,0,false);
  $('phase').textContent='SIN CONEXIÓN';
  $('announcement').textContent='Abre la pantalla desde el panel del organizador';
  $('extra').textContent='';
}
if(location.hash && window.BroadcastChannel){
  const link=new BroadcastChannel('show-'+location.hash.slice(1));
  link.onmessage=({data})=>{if(data?.phase) display(data);};
  link.postMessage('ready');
  setInterval(()=>link.postMessage('ready'),3000);
  received=Date.now();
  setInterval(()=>{if(received && Date.now()-received>5500){received=0;offline();}},1000);
} else offline();
