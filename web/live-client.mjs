/** A bounded request prevents a stalled connection from freezing the displayed status forever. */
export async function readLiveSession(id, key, {fetcher=fetch, timeoutMs=4000}={}) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const response = await fetcher(`/api/sessions/${id}`, {headers:{Authorization:`Bearer ${key}`},cache:'no-store',redirect:'error',signal:controller.signal});
    if (response.status === 404) return {closed:true};
    if (!response.ok) throw Error('connection');
    return await response.json();
  } finally { clearTimeout(timer); }
}
export function liveMessage(data, labels) {
  if (data.closed) return 'La sesión terminó o caducó. Solicita un nuevo enlace.';
  if (!data.snapshot) return 'Esperando a la app…';
  const s=data.snapshot;
  if (data.ageMs>2500) return 'Conexión interrumpida. Esperando a la app…';
  if (s.confirming) return 'Confirmando registro…';
  if (s.selected !== null) return `¡Resultado: ${labels[s.selected] ?? ''}!`;
  return s.running ? 'Girando…' : 'Lista para girar';
}

/** In a live session the app supplies the stage phase; old app versions simply omit it. */
export function liveBrakeZoom(snapshot, reducedMotion) {
  return !reducedMotion && snapshot?.phase === 'BRAKE' && Number.isFinite(snapshot.phaseProgress) && snapshot.phaseProgress >= .7 && snapshot.running && !snapshot.confirming;
}
