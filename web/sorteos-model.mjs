// Sorteos locales: una entrada por persona, sin premios monetarios.
export function participantes(texto) {
  const encontrados = new Set();
  const personas = [];
  for (const linea of texto.split(/\r?\n/)) {
    const nombre = linea.trim().replace(/\s+/g, ' ');
    if (!nombre) continue;
    if (nombre.length > 80) throw new Error('Cada nombre debe tener como máximo 80 caracteres.');
    const clave = nombre.normalize('NFKC').toLocaleLowerCase('es');
    if (!encontrados.has(clave)) { encontrados.add(clave); personas.push(nombre); }
    if (personas.length > 5000) throw new Error('Se admiten hasta 5000 participantes.');
  }
  return personas;
}

export function sortear(personas, ganadores, suplentes, azar = globalThis.crypto) {
  if (!Array.isArray(personas) || personas.length < 2) throw new Error('Ingresa al menos dos participantes distintos.');
  if (![ganadores, suplentes].every(Number.isSafeInteger) || ganadores < 1 || suplentes < 0 || ganadores + suplentes > personas.length)
    throw new Error('Revisa la cantidad de ganadores y suplentes.');
  if (!azar?.getRandomValues) throw new Error('El navegador no ofrece un generador seguro.');
  const lista = [...personas], resultado = [];
  for (let i = 0; i < ganadores + suplentes; i++) {
    const restante = lista.length, limite = 0x100000000 - 0x100000000 % restante, dato = new Uint32Array(1);
    do { azar.getRandomValues(dato); } while (dato[0] >= limite);
    resultado.push(lista.splice(dato[0] % restante, 1)[0]);
  }
  return {ganadores: resultado.slice(0, ganadores), suplentes: resultado.slice(ganadores)};
}
