import {participantes, sortear} from './sorteos-model.mjs';

const $ = id => document.getElementById(id), clave = 'ruletea-sorteos-v1';
function cargar() {
  try { const valor = JSON.parse(localStorage.getItem(clave) || '[]'); if (!Array.isArray(valor) || !valor.every(x => x && typeof x.fecha === 'string' && typeof x.premio === 'string' && Array.isArray(x.ganadores) && Array.isArray(x.suplentes))) throw Error(); return valor; }
  catch { throw new Error('No se pudo leer el historial local.'); }
}
function mostrar(historial) {
  $('historial').replaceChildren();
  for (const item of historial) {
    const li = document.createElement('li');
    li.textContent = `${item.fecha} · ${item.premio} · Ganadores: ${item.ganadores.join(', ')}${item.suplentes.length ? ` · Suplentes: ${item.suplentes.join(', ')}` : ''}`;
    $('historial').append(li);
  }
}
try { mostrar(cargar()); } catch (error) { $('error').textContent = error.message; }
$('form').addEventListener('submit', e => {
  e.preventDefault(); $('error').textContent = '';
  try {
    const premio = $('premio').value.trim();
    if (!premio) throw new Error('Escribe el premio.');
    const lista = participantes($('personas').value);
    const resultado = sortear(lista, Number($('ganadores').value), Number($('suplentes').value));
    const item = {fecha:new Date().toLocaleString('es-PE'), premio, cantidad:lista.length, ...resultado};
    const historial = [item, ...cargar()].slice(0, 50);
    localStorage.setItem(clave, JSON.stringify(historial));
    $('resultado').textContent = `Ganadores: ${resultado.ganadores.join(', ')}${resultado.suplentes.length ? ` · Suplentes: ${resultado.suplentes.join(', ')}` : ''} · Premio: ${premio}`;
    mostrar(historial);
  } catch (error) { $('error').textContent = `No se realizó el sorteo: ${error.message}`; }
});
$('borrar').addEventListener('click', () => {
  if (!confirm('¿Borrar todo el historial de sorteos de este navegador?')) return;
  try { localStorage.removeItem(clave); mostrar([]); $('error').textContent = ''; }
  catch { $('error').textContent = 'No se pudo borrar el historial local.'; }
});
