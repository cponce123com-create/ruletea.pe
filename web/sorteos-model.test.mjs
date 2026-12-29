import {test} from 'node:test';
import assert from 'node:assert/strict';
import {participantes, sortear} from './sorteos-model.mjs';

test('normaliza nombres y evita duplicados sin confundir nombres distintos', () => {
  assert.deepEqual(participantes(' Ana  \nANA\n José Pérez\nJosé Ruiz\n'), ['Ana', 'José Pérez', 'José Ruiz']);
});
test('sortea ganadores y suplentes sin repetir y rechaza el residuo sesgado', () => {
  const valores = [4294967295, 1, 0];
  const azar = {getRandomValues(a) { a[0] = valores.shift(); return a; }};
  assert.deepEqual(sortear(['Ana', 'Beto', 'Ceci'], 1, 1, azar), {ganadores:['Beto'], suplentes:['Ana']});
});
test('impide sorteos sin participantes, con exceso de premios o sin azar', () => {
  assert.throws(() => sortear(['Ana'], 1, 0));
  assert.throws(() => sortear(['Ana','Beto'], 2, 1));
  assert.throws(() => sortear(['Ana','Beto'], 1, 0, {}));
});
