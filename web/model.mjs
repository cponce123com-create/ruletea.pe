export const MAX_BYTES = 512 * 1024;
const integer = (n, min, max) => Number.isSafeInteger(n) && n >= min && n <= max;
export function parseConfiguration(raw) {
  if (typeof raw !== 'string' || new TextEncoder().encode(raw).length > MAX_BYTES) throw Error('El archivo supera el límite de 512 KB.');
  let root;
  try { root = JSON.parse(raw); } catch { throw Error('El archivo no es un JSON válido.'); }
  if (!root || root.format !== 'ruletea-events' || root.version !== 1 || !Array.isArray(root.events) || !integer(root.events.length, 1, 20)) throw Error('El archivo no es una configuración compatible de Ruletea.');
  return root.events.map(event => {
    if (!event || typeof event.title !== 'string' || !event.title.trim() || event.title.length > 80 || !integer(event.seconds, 10, 90) || !Array.isArray(event.segments) || !integer(event.segments.length, 2, 60)) throw Error('La configuración contiene un evento inválido.');
    return {title: event.title, seconds: event.seconds, segments: event.segments.map(segment => {
      if (!segment || typeof segment.label !== 'string' || !segment.label.trim() || segment.label.length > 40 || !integer(segment.color, 0xff000000, 0xffffffff)) throw Error('La configuración contiene una casilla inválida.');
      return { label: segment.label, color: `#${(segment.color & 0xffffff).toString(16).padStart(6, '0')}` };
    })};
  });
}
export function randomIndex(count, cryptoSource = globalThis.crypto) {
  if (!integer(count, 2, 60) || !cryptoSource?.getRandomValues) throw Error('El navegador no ofrece un generador seguro.');
  const range = 0x100000000, limit = range - range % count, value = new Uint32Array(1);
  do { cryptoSource.getRandomValues(value); } while (value[0] >= limit);
  return value[0] % count;
}
export function targetRotation(current, count, selected, turns = 7, landingFraction = .5) {
  if (!Number.isFinite(current) || !integer(count, 2, 60) || !integer(selected, 0, count - 1) || !integer(turns, 1, 20) || !Number.isFinite(landingFraction) || landingFraction < .1 || landingFraction > .9) throw Error('Giro inválido.');
  const center = (selected + landingFraction) * 360 / count;
  const offset = ((360 - center - (current % 360)) % 360 + 360) % 360;
  return current + turns * 360 + offset;
}
export function simpleWheel(title, lines, prize) {
  const name=title.trim() || 'Ruleta de premios';
  if(name.length>80 || prize.trim().length>40) throw Error('El título o premio es demasiado largo.');
  const labels=lines.split(/\r?\n/).map(value=>value.trim()).filter(Boolean);
  if(labels.length<2 || labels.length>60) throw Error('Escribe entre 2 y 60 opciones, una por línea.');
  if(labels.some(label=>label.length>40 || /[\u0000-\u001f\u007f]/.test(label))) throw Error('Cada opción debe tener hasta 40 caracteres y no contener caracteres de control.');
  const colors=['#e97062','#ebad51','#6fc49c','#5885d8','#aa77c5','#e382ad'];
  return {title:name,seconds:30,prize:prize.trim(),segments:labels.map((label,i)=>({label,color:colors[i%colors.length]}))};
}

/** Fisher–Yates; each position uses the same cryptographically strong sampler as a draw. */
export function shuffleSegments(segments, cryptoSource = globalThis.crypto) {
  if (!Array.isArray(segments) || !integer(segments.length, 2, 60)) throw Error('La ruleta debe tener entre 2 y 60 casillas.');
  const shuffled = segments.slice();
  for (let i=shuffled.length-1; i>0; i--) {
    const j = randomIndex(i+1, cryptoSource);
    [shuffled[i], shuffled[j]] = [shuffled[j], shuffled[i]];
  }
  return shuffled;
}

/** Accelerate gently, then decelerate continuously through the last ten seconds. */
export function wheelTravel(progress) {
  if (!Number.isFinite(progress)) throw Error('Progreso inválido.');
  const t=Math.max(0,Math.min(1,progress));
  if (t<=2/3) {
    const x=t/(2/3);
    return .75 * (x<.1 ? x*x/.2 : x-.05)/.95;
  }
  const u=(t-2/3)/(1/3),c=30/19;
  return .75 + .25*((c-2)*u*u*u+(3-2*c)*u*u+c*u);
}

/** Pointer tip targets the middle of a peg as the wheel viewport scales. */
export function pointerContactDepth(width, border, scale = 1) {
  if (![width,border,scale].every(Number.isFinite) || width<=0 || border<0 || 2*border>=width || scale<=0) throw Error('Geometría inválida.');
  return scale*(border+(width-2*border)*25/900);
}
