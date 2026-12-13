import {pointerContactDepth} from './model.mjs';

// A prefix is unique if it differs from both neighbors in sorted order.
export function shortIds(ids) {
  const sorted = [...new Set(ids)].sort();
  return new Map(sorted.map((id,i) => {
    let n=4;
    while(n<id.length && (sorted[i-1]?.startsWith(id.slice(0,n)) || sorted[i+1]?.startsWith(id.slice(0,n)))) n++;
    return [id,id.slice(0,n)];
  }));
}

export function pegMotion(angle, previous, count) {
  const step=360/count;
  const delta=((angle-previous)%360+540)%360-180;
  const phase=angle-Math.round(angle/step)*step;
  const contact=Math.min(1.65,step*.32);
  const hit=delta>0 && Math.floor(angle/step)>Math.floor((angle-delta)/step);
  // Load on approach, release after the peg clears the flexible tip.
  const load=Math.max(0,1-Math.abs(phase)/contact);
  return {hit,load:load*load*(3-2*load)};
}

function soundControl(space) {
  const button=document.createElement('button');
  button.className='ghost stage-audio';
  button.type='button';
  button.textContent='Activar sonido';
  button.setAttribute('aria-pressed','false');
  space.after(button);
  let audio, enabled=false, last=-1;
  function note(hz,length,delay=0,level=.07) {
    if(!enabled || document.hidden || audio.state!=='running') return;
    try {
      const start=audio.currentTime+delay, osc=audio.createOscillator(), gain=audio.createGain();
      osc.type='triangle';
      osc.frequency.value=hz;
      gain.gain.setValueAtTime(0,start);
      gain.gain.linearRampToValueAtTime(level,start+.002);
      gain.gain.exponentialRampToValueAtTime(.0001,start+length);
      osc.connect(gain).connect(audio.destination);
      osc.start(start);osc.stop(start+length);
    } catch { /* Sound is optional and must never interrupt a spin. */ }
  }
  button.onclick=async()=>{
    button.disabled=true;
    try {
      audio??=new AudioContext();
      if(enabled) await audio.suspend();
      else await audio.resume();
      enabled=!enabled;
      button.setAttribute('aria-pressed',String(enabled));
      button.textContent=enabled?'Silenciar':'Activar sonido';
      note(620,.09);
      button.disabled=false;
    } catch { enabled=false;button.textContent='Sonido no disponible'; }
  };
  return {
    tick(){
      if(!enabled || audio.currentTime-last<.032) return;
      last=audio.currentTime;
      note(470,.056);note(1290,.025,0,.035);
    },
    stop(){note(315,.1);},
    finish(){note(523,.25);note(659,.28,.1);note(784,.38,.21);}
  };
}

function paintFace(c,items) {
  const step=2*Math.PI/items.length;
  c.translate(450,450);
  const glaze=c.createRadialGradient(0,0,35,0,0,450);
  for(const [at,color] of [[0,'#150b2855'],[.56,'#ffffff13'],[.88,'#ffffff00'],[1,'#140619aa']]) glaze.addColorStop(at,color);
  items.forEach(({label,color},i)=>{
    c.save();c.rotate(i*step-Math.PI/2);
    c.beginPath();c.moveTo(0,0);c.arc(0,0,449,0,step);c.closePath();
    c.fillStyle=color;c.fill();c.fillStyle=glaze;c.fill();
    c.strokeStyle='#ffe9b699';c.lineWidth=2;c.stroke();
    c.rotate(step/2);
    c.textAlign='right';c.textBaseline='middle';
    const font=Math.min(42,Math.floor(1740/items.length));
    c.font='800 '+font+'px system-ui';
    const rgb=parseInt(color.slice(1),16);
    c.fillStyle=.299*(rgb>>16)+.587*((rgb>>8)&255)+.114*(rgb&255)>145?'#181426':'white';
    c.fillText(label,396,0,225);c.restore();
  });
  for(const [radius,width,color] of [[438,23,'#512c19'],[438,18,'#bf8140'],[445,3,'#ffe6a2'],[430,3,'#ffe0a1']]){
    c.beginPath();c.arc(0,0,radius,0,2*Math.PI);c.lineWidth=width;c.strokeStyle=color;c.stroke();
  }
  items.forEach((_,i)=>{
    c.save();c.rotate(i*step);
    const wood=c.createLinearGradient(-7,0,7,0);
    ['#482417','#965529','#ffd69a','#c48746','#65371c'].forEach((v,j)=>wood.addColorStop(j/4,v));
    c.lineCap='round';
    for(const [x,width,color] of [[3,19,'#15091677'],[0,16,'#482316'],[0,13,wood],[-2,1.5,'#fff3cc']]){
      c.beginPath();c.moveTo(x,-441);c.lineTo(x,-411);c.lineWidth=width;c.strokeStyle=color;c.stroke();
    }
    c.restore();
  });
}

export function createStage(canvas) {
  const space=canvas.parentElement, pointer=space.querySelector('.pointer');
  const audio=soundControl(space), reduced=matchMedia('(prefers-reduced-motion: reduce)');
  const face=document.createElement('canvas'), c=canvas.getContext('2d');
  face.width=face.height=900;
  let cached, previous=null, impact=-Infinity;
  function resize(){
    const width=canvas.offsetWidth, border=parseFloat(getComputedStyle(canvas).borderTopWidth)||0;
    if(width>2*border) pointer.style.setProperty('--stem-length',pointerContactDepth(width,border)+'px');
  }
  if(window.ResizeObserver) new ResizeObserver(resize).observe(canvas);
  else window.addEventListener('resize',resize);
  resize();
  function draw(items,angle,moving){
    if(cached!==items){
      face.width=900;
      paintFace(face.getContext('2d'),items);
      cached=items;previous=null;
    }
    c.clearRect(0,0,900,900);
    c.save();c.translate(450,450);c.rotate(angle*Math.PI/180);
    c.drawImage(face,-450,-450);c.restore();
    let flex=0;
    if(moving && !reduced.matches){
      const {hit,load}=pegMotion(angle,previous??angle,items.length);
      const now=performance.now();
      if(hit){impact=now;audio.tick();}
      const age=now-impact;
      const bounce=age<230?Math.sin(age*.052)*Math.exp(-age/70)*8:0;
      flex=load*19+bounce*(1-load);
      previous=angle;
    } else {previous=null;impact=-Infinity;}
    pointer.style.setProperty('--flex',flex.toFixed(2)+'deg');
  }
  return {draw,audio,finish(){
    audio.finish();
    if(!reduced.matches) space.animate?.([{filter:'brightness(1)'},{filter:'brightness(1.22)'},{filter:'brightness(1)'}],{duration:650});
  }};
}
