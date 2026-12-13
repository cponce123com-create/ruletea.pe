import test from 'node:test';
import assert from 'node:assert/strict';
import {parseConfiguration, randomIndex, targetRotation, simpleWheel, shuffleSegments, wheelTravel, pointerContactDepth} from './model.mjs';
const event = {title:'Fiesta',seconds:10,segments:[{label:'Premio A',color:4294901760},{label:'Premio B',color:4278190335}]};
const file = JSON.stringify({format:'ruletea-events',version:1,events:[event]});
test('lee la configuración Android y transforma colores',()=>{const [e]=parseConfiguration(file); assert.equal(e.segments[0].color,'#ff0000'); assert.equal(e.segments[1].label,'Premio B');});
test('rechaza archivos incompatibles o con casillas incorrectas',()=>{for(const input of ['{}','not json',JSON.stringify({format:'ruletea-events',version:1,events:[{...event,segments:[event.segments[0]]}]}), JSON.stringify({format:'ruletea-events',version:1,events:[{...event,segments:[{label:'',color:1},event.segments[1]]}]})]) assert.throws(()=>parseConfiguration(input));});
test('muestreo rechaza el residuo sesgado',()=>{let n=0; const crypto={getRandomValues(a){a[0]=n++===0?4294967295:7;}}; assert.equal(randomIndex(3,crypto),1); assert.equal(n,2);});
test('el ángulo apunta al centro para todos los tamaños',()=>{for(let n=2;n<=60;n++) for(let i=0;i<n;i++){const angle=targetRotation(713.2,n,i); const position=((angle+(i+.5)*360/n)%360+360)%360; assert.ok(position<1e-8 || 360-position<1e-8);}});

test('ruleta sencilla valida opciones y usa treinta segundos',()=>{const wheel=simpleWheel('Evento','Lupita\nIrina\nNicoll','Canasta');assert.equal(wheel.seconds,30);assert.equal(wheel.prize,'Canasta');assert.deepEqual(wheel.segments.map(s=>s.label),['Lupita','Irina','Nicoll']);assert.throws(()=>simpleWheel('','solo una',''));assert.throws(()=>simpleWheel('',Array(61).fill('A').join('\n'),''));});

test('mezcla con Fisher-Yates preservando cada casilla sin alterar el original',()=>{const original=[{label:'A'},{label:'B'},{label:'B'},{label:'C'}];const values=[0,1,0];const crypto={getRandomValues(a){a[0]=values.shift();}};const mixed=shuffleSegments(original,crypto);assert.deepEqual(mixed.map(s=>s.label),['B','C','B','A']);assert.deepEqual(original.map(s=>s.label),['A','B','B','C']);assert.throws(()=>shuffleSegments([{label:'A'}]));});

test('frenado continuo durante los últimos diez segundos y fuerza conserva ganador',()=>{let previous=0;for(let i=0;i<=1000;i++){const n=wheelTravel(i/1000);assert.ok(n>=previous-1e-12 && n<=1+1e-12);previous=n;}assert.equal(wheelTravel(1),1);assert.ok(Math.abs(wheelTravel(2/3)-.75)<1e-10);for(let turns=3;turns<=7;turns++){const a=targetRotation(0,54,17,turns);const p=(a+17.5*360/54)%360;assert.ok(p<1e-8 || 360-p<1e-8);} });

test('parada cerca de bordes permanece en la casilla seleccionada',()=>{for(let count=2;count<=60;count++)for(let selected=0;selected<count;selected++)for(const fraction of [.1,.5,.9]){const a=targetRotation(0,count,selected,4,fraction);const p=((a+(selected+fraction)*360/count)%360+360)%360;assert.ok(p<1e-8 || 360-p<1e-8);}assert.throws(()=>targetRotation(0,3,1,4,.99));});

test('el extremo del puntero coincide con la longitud del tope en tamaños y zoom diferentes',()=>{for(const width of [200,320,490])for(const scale of [1,1.65]){const depth=pointerContactDepth(width,8,scale),outer=scale*(8+(width-16)*8/900),inner=scale*(8+(width-16)*39/900);assert.ok(depth>outer && depth<inner);}assert.throws(()=>pointerContactDepth(10,8,1));});

import {pegMotion,shortIds} from './stage.mjs';

test('Detecta cada paso por la aguja incluso al pasar por cero',()=>{
  for(const count of [2,12,54,60]){
    const step=360/count;
    assert.equal(pegMotion(0.2,359.8,count).hit,true);
    assert.equal(pegMotion(step+.1,step-.1,count).hit,true);
    assert.equal(pegMotion(step+.1,step+.1,count).hit,false);
    assert.equal(pegMotion(step/2,0,count).load,0);
    assert.equal(pegMotion(step,step,count).load,1);
  }
});
test('Identificadores breves distinguen prefijos compartidos',()=>{
  const ids=shortIds(['abcde12','abcde13','abcf000','0123456'].values());
  assert.deepEqual([...ids.values()],['0123','abcde12','abcde13','abcf']);
});

import {publicFrame} from './show.mjs';
test('La proyección excluye cuentas y oculta el resultado hasta terminar',()=>{
  const round={status:'previewed',slot:'2-1',readyAt:500,finished:false,
    wagers:[{name:'Privado',balance:90}],bonus:{active:true,category:'2',factor:4}};
  assert.deepEqual(publicFrame(round,120,true,true,null,100),
    {phase:'moving',angle:120,zoom:true,winner:null,bonus:''});
  assert.deepEqual(publicFrame(round,120,false,true,null,501),
    {phase:'pending',angle:0,zoom:false,winner:null,bonus:''});
  round.finished=true;
  assert.equal(publicFrame(round,120,false,true,null,499).winner,null);
  assert.deepEqual(publicFrame(round,120,false,true,null,500),
    {phase:'done',angle:120,zoom:true,winner:'2',bonus:'Multiplicador 4× para el número 2'});
});
