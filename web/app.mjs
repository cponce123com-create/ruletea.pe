import {createStage} from './stage.mjs';
import { readLiveSession, liveMessage, liveBrakeZoom } from './live-client.mjs';
import { MAX_BYTES, parseConfiguration, randomIndex, targetRotation, simpleWheel, shuffleSegments, wheelTravel } from './model.mjs';
const $ = id => document.getElementById(id);
const file = $('config'), select = $('event'), canvas = $('wheel'), spin = $('spin');
let events = [], active = null, rotation = 0, spinning = false, liveMoving = false;
const stage=createStage(canvas);
let face=Array.from({length:12},(_,i)=>({color:i%2?'#68417b':'#bd8059',label:''}));
function draw() {
  stage.draw(face,rotation,spinning||liveMoving);
}
function chooseEvent(index) {
  active = events[index];
  face=active.segments.map((item,i)=>({...item,label:active.segments.length>20?String(i+1):item.label})); rotation = 0; $('title').textContent = active.title; $('count').textContent = `${active.segments.length} casillas · selección uniforme`; $('result').textContent = 'Todo listo para girar';
  const list = $('legend'); list.replaceChildren();
  active.segments.forEach((item, i) => { const li = document.createElement('li'), number = document.createElement('span'), dot = document.createElement('span'), label = document.createElement('span'); number.className = 'legend-index'; number.textContent = String(i + 1).padStart(2, '0'); dot.className = 'dot'; dot.style.backgroundColor = item.color; label.textContent = item.label; li.append(number, dot, label); list.append(li); });
  $('live-legend-list').replaceChildren(...Array.from(list.children, item => item.cloneNode(true)));
  $('wheel-space').classList.remove('zoom');
  spin.disabled = false; $('shuffle').disabled = false; draw();
}
$('pair-form').addEventListener('submit', async event => {
  event.preventDefault(); const code=$('pair-code').value.trim();
  if(!/^[0-9]{6}$/.test(code)) { $('pair-status').textContent='Escribe un código de seis dígitos.'; return; }
  const button=event.currentTarget.querySelector('button');button.disabled=true;$('pair-status').textContent='Conectando…';
  const controller=new AbortController(), timer=setTimeout(()=>controller.abort(),8000);
  try {
    const response=await fetch('/api/pair',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({code}),cache:'no-store',signal:controller.signal});
    if(response.status===429) throw Error('Demasiados intentos. Espera dos minutos y vuelve a intentar.');
    if(!response.ok) throw Error('Código inválido, usado o vencido. Genera otro en la app.');
    const result=await response.json();
    if(!/^[A-Za-z0-9_-]{43}$/.test(result.id) || !/^[A-Za-z0-9_-]{43}$/.test(result.viewer)) throw Error('No se pudo conectar.');
    location.hash=new URLSearchParams({session:result.id,view:result.viewer}).toString();location.reload();
  } catch(error) { $('pair-status').textContent=error.name==='AbortError' ? 'No hubo respuesta. Si el código ya se usó, genera otro.' : (error.message || 'Sin conexión.'); }
  finally {clearTimeout(timer);button.disabled=false;}
});
$('simple-create').addEventListener('click', () => {
  if(spinning) return;
  try {
    const wheel=simpleWheel($('simple-title').value,$('simple-options').value,$('simple-prize').value);
    events=[wheel]; select.replaceChildren();const option=document.createElement('option');option.textContent=wheel.title;option.value='0';select.append(option);select.disabled=false;
    chooseEvent(0);$('live-prize').hidden=!wheel.prize;$('live-prize').textContent=wheel.prize ? `Premio: ${wheel.prize}` : '';$('error').textContent='';
  } catch(error) { $('error').textContent=error.message; }
});
file.addEventListener('change', async () => {
  const chosen = file.files?.[0]; if (!chosen || spinning) return;
  try {
    if (chosen.size > MAX_BYTES) throw Error('El archivo supera el límite de 512 KB.');
    const parsed = parseConfiguration(await chosen.text()); events = parsed; select.replaceChildren();
    events.forEach((event, i) => { const option = document.createElement('option'); option.value = String(i); option.textContent = event.title; select.append(option); });
    select.disabled = false; $('error').textContent = ''; $('live-prize').hidden=true; chooseEvent(0);
  } catch (error) { $('error').textContent = error.message || 'No se pudo leer el archivo.'; }
  finally { file.value = ''; }
});
select.addEventListener('change', () => { if (!spinning) chooseEvent(Number(select.value)); });
$('spin-strength').addEventListener('input', event => { $('strength-value').textContent = `${event.target.value} / 5`; });
$('shuffle').addEventListener('click', () => {
  if (!active || spinning) return;
  try {
    const shuffled = shuffleSegments(active.segments);
    const selected = Number(select.value) || 0;
    events[selected] = {...active, segments: shuffled};
    chooseEvent(selected); $('result').textContent = 'Casillas mezcladas. Todo listo para girar.'; $('error').textContent = '';
  } catch (error) { $('error').textContent = error.message; }
});
spin.addEventListener('click', () => {
  if (!active || spinning) return;
  let winner, landingFraction;
  try { winner = randomIndex(active.segments.length); landingFraction = .1 + randomIndex(41)*.02; } catch (error) { $('error').textContent = error.message; return; }
  $('wheel-space').classList.remove('zoom');
  spinning = true; spin.disabled = true; $('spin-strength').disabled = true; $('shuffle').disabled = true; select.disabled = true; file.disabled = true; $('error').textContent = ''; $('result').textContent = 'Girando…';
  const turns=2 + Number($('spin-strength').value);
  const start = rotation, end = targetRotation(rotation, active.segments.length, winner,turns,landingFraction), reduced = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const duration = reduced ? 0 : 30000; let first;
  function animate(now) {
    if (first === undefined) first = now;
    const t = duration ? Math.min(1, (now - first) / duration) : 1;
    if (t >= 2/3 && t < 1 && !reduced && $('zoom-enabled').checked) $('wheel-space').classList.add('zoom');
    rotation = start + (end - start) * wheelTravel(t); draw();
    if (t < 1) requestAnimationFrame(animate);
    else { rotation = end % 360; spinning=false; draw(); stage.finish(); $('result').textContent = `¡Resultado: ${active.segments[winner].label}!`; spin.disabled = false; $('spin-strength').disabled = false; $('shuffle').disabled = false; select.disabled = false; file.disabled = false; }
  }
  requestAnimationFrame(animate);
});
$('fullscreen').addEventListener('click', async () => { try { if (document.fullscreenElement) await document.exitFullscreen(); else await document.documentElement.requestFullscreen(); } catch { $('error').textContent = 'La pantalla completa no está disponible en este navegador.'; } });
draw();

// A viewer URL keeps its credentials in the fragment, which browsers do not send in HTTP requests.
const fragment = new URLSearchParams(location.hash.slice(1));
const liveId = fragment.get('session'), liveKey = fragment.get('view');
if (liveId && liveKey && /^[A-Za-z0-9_-]{43}$/.test(liveId) && /^[A-Za-z0-9_-]{43}$/.test(liveKey)) {
  document.querySelector('.setup').hidden = true;
  document.querySelector('.workspace').classList.add('live-workspace');
  document.querySelector('.notice').replaceChildren();
  const note = document.createElement('span'); note.textContent = 'Pantalla en vivo: la app controla la ruleta y confirma el resultado.'; document.querySelector('.notice').append(note);
  spin.hidden = true; $('standalone-controls').hidden = true; $('fairness-note').hidden = true; $('live-legend').hidden = false; let lastShape = '', lastSequence = 0;
  async function pollLive() {
    try {
      const data = await readLiveSession(liveId, liveKey), snapshot = data.snapshot;
      if (data.closed) { $('result').textContent = liveMessage(data, []); return; }
      if (!snapshot) { $('result').textContent = liveMessage(data, []); }
      else if (snapshot.sequence >= lastSequence) {
        const eventsFromPhone = parseConfiguration(JSON.stringify({format:'ruletea-events',version:1,events:[{title:snapshot.title,seconds:10,segments:snapshot.segments}]}));
        const shape = JSON.stringify(eventsFromPhone[0]);
        if (shape !== lastShape) { events = eventsFromPhone; chooseEvent(0); spin.hidden = true; lastShape = shape; }
        lastSequence = snapshot.sequence;
        const reduced = matchMedia('(prefers-reduced-motion: reduce)').matches;
        if (liveBrakeZoom(snapshot,reduced)) $('wheel-space').classList.add('zoom');
        else if (snapshot.selected === null && !snapshot.confirming) $('wheel-space').classList.remove('zoom');
        liveMoving = snapshot.running && ['LAUNCH','CRUISE','BRAKE'].includes(snapshot.phase) && !snapshot.confirming;
        rotation = snapshot.angle % 360; draw();
        $('live-mode').hidden = !snapshot.mode; $('live-mode').textContent = snapshot.mode || '';
        $('live-prize').hidden = !snapshot.fixedPrize; $('live-prize').textContent = snapshot.fixedPrize ? `Premio: ${snapshot.fixedPrize}` : '';
        $('result').textContent = liveMessage(data, active.segments.map(item => item.label));
      }
    } catch (error) { $('result').textContent = 'Sin conexión. Comprueba la red o solicita un nuevo enlace.'; }
    setTimeout(pollLive, 500);
  }
  pollLive();
}
