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
export function targetRotation(current, count, selected) {
  if (!Number.isFinite(current) || !integer(count, 2, 60) || !integer(selected, 0, count - 1)) throw Error('Giro inválido.');
  const center = (selected + .5) * 360 / count;
  const offset = ((360 - center - (current % 360)) % 360 + 360) % 360;
  return current + 7 * 360 + offset;
}
