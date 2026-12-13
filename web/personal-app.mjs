import {createStage,shortIds} from './stage.mjs';
import {PERSONAL_LAYOUT,personalSlots,closePersonalRound,previewPersonalRound} from './personal-model.mjs';
import {targetRotation,wheelTravel,randomIndex} from './model.mjs';
import {readMovements,openPersonalStore,readPersonalRound,readPersonalHistory,changePersonalRound,restorePersonalBackup,readAccounts,createAccount,addAccountChips,readPersonalBackup,readLegacyPersonalBackup,personalNameKey} from './personal-store.mjs';
import {labels,wheelFace,publicFrame} from './show.mjs';
const $=id=>document.getElementById(id);
const slots=personalSlots(),canvas=$('personal-wheel'),stage=createStage(canvas);let chips=Array(8).fill(0), db=null, busy=false, current=null, rotation=0, wheelSpinning=false, bonusPromise=null, accounts=[], revealTimer=null;
const money=cents=>`S/ ${(cents/100).toFixed(2).replace('.',',')}`;
const updates=typeof BroadcastChannel==='function'?new BroadcastChannel('ruletea-personal-saldo-v3'):null;let updatePending=false;
async function syncOtherTab(){if(!db)return;if(busy){updatePending=true;return;}try{const next=await readPersonalRound(db);
if(busy){updatePending=true;return;}
current=next;
await refreshAccounts();
if(busy||current!==next){updatePending=true;return;}
if(next.status==='open'){
  rotation=0;
  $('personal-wheel-space').classList.remove('zoom');
  $('spin-bonus-result').replaceChildren();
}else if(next.finished!==false && (next.readyAt??0)<=Date.now()){
  const winner=slots.findIndex(s=>s.slot===next.slot);
  if(winner>=0) rotation=targetRotation(0,slots.length,winner,1)%360;
}
drawWheel();renderRound(next);await refreshHistory();}catch(e){busy=true;renderChips();$('close-spin').disabled=true;error(e.message || 'No se pudo verificar el registro.');}}
if(updates)updates.onmessage=()=>syncOtherTab();
let projection=null, visibleBonus=null, audienceUntil=0;
if(window.BroadcastChannel && crypto.randomUUID){
  const token=crypto.randomUUID();
  $('project').href='public.html#'+token;
  $('project').hidden=$('project-tip').hidden=false;
  projection=new BroadcastChannel('show-'+token);
  projection.onmessage=({data})=>{if(data==='ready'){audienceUntil=Date.now()+8000;project();}};
  setInterval(project,1500);
}
function project(){
  if(!projection || Date.now()>audienceUntil) return;
  const zoom=$('personal-wheel-space').classList.contains('zoom');
  projection.postMessage(publicFrame(current,rotation,wheelSpinning,zoom,visibleBonus));
}
async function animateBonus(bonus) {
  const output=$('spin-bonus-result');
  const machine=document.createElement('div');
  machine.className='bonus-machine';
  machine.setAttribute('aria-hidden','true');
  output.replaceChildren(machine);
  const reduced=matchMedia('(prefers-reduced-motion: reduce)').matches;
  async function reel(options,final,duration) {
    const windowEl=document.createElement('div'), strip=document.createElement('div');
    windowEl.className='bonus-reel';
    windowEl.append(strip);machine.append(windowEl);
    const values=reduced?[final]:[...options,...options,...options,final];
    for(const value of values){
      const cell=document.createElement('span');
      cell.textContent=value;strip.append(cell);
    }
    if(!reduced && strip.animate){
      windowEl.classList.add('spinning');
      const animation=strip.animate([{transform:'translateY(0)'},{transform:'translateY(calc(-100% + 68px))'}],
        {duration,easing:'cubic-bezier(.18,.48,.23,1)'});
      await animation.finished.catch(()=>{});
      windowEl.classList.remove('spinning');
      stage.audio.stop();
    }
    strip.replaceChildren(strip.lastElementChild);
  }
  await Promise.all([reel(['1×','2×','3×','4×','5×'],bonus.factor+'×',1450),
                     reel(['1','2','5','10'],bonus.category,2100)]);
  const spoken=document.createElement('p');
  spoken.textContent='Multiplicador '+bonus.factor+'× para el número '+bonus.category;
  output.append(spoken);visibleBonus=bonus;project();
}
let accountIds=new Map();
function showAccounts(){
  const select=$('person-select'), old=select.value, roster=$('account-list');
  const query=personalNameKey($('person-search').value);
  const matches=accounts.filter(a=>personalNameKey(a.name+' #'+accountIds.get(a.id)).includes(query));
  select.replaceChildren(new Option(matches.length?'Selecciona un participante':'Sin coincidencias',''));
  roster.replaceChildren();
  for(const person of matches){
    const name=person.name+' · #'+accountIds.get(person.id);
    const balance=person.balance+' fichas';
    select.append(new Option(name+' · '+balance,person.id));
    const item=document.createElement('p');
    item.textContent=name+': '+balance+' · '+money(person.balance*50)+(person.balance===0?' · Sin saldo':'');
    roster.append(item);
  }
  if(matches.some(a=>a.id===old))select.value=old;
  if(!matches.length){
    const item=document.createElement('p');
    item.className='hint';
    item.textContent=query?'Sin coincidencias.':'Todavía no hay saldos registrados.';
    roster.append(item);
  }
  renderBalance();
}
$('person-search').oninput=showAccounts;
async function refreshAccounts(){
  accounts=await readAccounts(db);
  accountIds=shortIds(accounts.map(a=>a.id));
  showAccounts();
}
const movementLabels={initial:'Saldo inicial',previous:'Saldo anterior',refill:'Recarga',entry:'Registro de ronda',refund:'Devolución',prize:'Premio'};
const dateFormat=new Intl.DateTimeFormat('es-PE',{dateStyle:'short',timeStyle:'medium'});
let movementVersion=0;
async function refreshMovements(){
  const version=++movementVersion, id=$('person-select').value;
  const panel=$('movement-panel'), list=$('movement-list'), more=$('more-movements');
  const stats=$('movement-stats'), download=$('movement-export');
  panel.hidden=!id;
  list.replaceChildren();
  more.hidden=download.disabled=true;
  download.onclick=more.onclick=null;
  if(!id||!panel.open)return;
  stats.textContent='Consultando movimientos…';
  try{
    const rows=await readMovements(db,id);
    if(version!==movementVersion)return;
    if(!rows.length){stats.textContent='Sin movimientos.';return;}
    const total=kind=>rows.reduce((sum,r)=>r.kind===kind?sum+BigInt(r.delta):sum,0n);
    stats.textContent='Inicio '+rows[0].balance+' · Recargas '+total('refill')+
      ' · Usadas '+(-total('entry'))+' · Devueltas '+total('refund')+
      ' · Premios '+total('prize')+' · Saldo '+rows.at(-1).balance;
    let offset=rows.length;
    function showPage(){
      const start=Math.max(0,offset-15);
      while(offset>start){
        const row=rows[--offset], item=document.createElement('div');
        const title=document.createElement('strong'), detail=document.createElement('small');
        title.textContent=movementLabels[row.kind]+' '+(row.delta>0?'+':'')+row.delta;
        detail.textContent=dateFormat.format(row.at)+' · Saldo '+(row.balance-row.delta)+' → '+row.balance+
          (row.roundId?' · Ronda '+row.roundId.slice(0,8):'');
        item.append(title,detail);list.append(item);
      }
      more.hidden=!offset;
    }
    showPage();more.onclick=showPage;
    download.disabled=false;
    download.onclick=()=>{
      const lines=['Fecha UTC;Participante;Movimiento;Cambio;Anterior;Saldo;Ronda'];
      for(const r of rows) lines.push([new Date(r.at).toISOString(),'ID '+id,movementLabels[r.kind],
        r.delta,r.balance-r.delta,r.balance,r.roundId?'Ronda '+r.roundId:''].join(';'));
      const blob=new Blob(['\uFEFF',lines.join('\r\n')],{type:'text/csv;charset=utf-8'});
      const link=document.createElement('a');
      link.href=URL.createObjectURL(blob);link.download='fichas-'+accountIds.get(id)+'.csv';
      document.body.append(link);link.click();link.remove();
      setTimeout(()=>URL.revokeObjectURL(link.href),1000);
    };
  }catch{if(version===movementVersion)stats.textContent='No se pudo consultar el historial.';}
}
$('movement-panel').ontoggle=refreshMovements;
function renderBalance(){const account=accounts.find(a=>a.id===$('person-select').value);$('account-balance').textContent=account?`${account.name}: ${account.balance} fichas disponibles${account.balance===0?' · Sin saldo':''} · ${money(account.balance*50)}`:'Elige una persona para ver su saldo.';refreshMovements();}
function error(message){$('personal-error').textContent=message;}
function renderChips(){const grid=$('chip-grid');grid.replaceChildren();const locked=busy||current?.status==='previewed';PERSONAL_LAYOUT.forEach((item,i)=>{const card=document.createElement('div');card.className='chip-card';const title=document.createElement('strong');title.textContent=labels[item.id];const controls=document.createElement('div');controls.className='chip-steps';const minus=document.createElement('button'),value=document.createElement('input'),plus=document.createElement('button');minus.type=plus.type='button';minus.textContent='−';plus.textContent='+';minus.setAttribute('aria-label',`Quitar ficha de ${labels[item.id]}`);plus.setAttribute('aria-label',`Agregar ficha a ${labels[item.id]}`);minus.disabled=locked||chips[i]===0;const limit=item.id==='tesoro'?1:5;plus.disabled=locked||chips[i]>=limit;value.type='number';value.min='0';value.step='1';value.max=String(limit);value.value=String(chips[i]);value.setAttribute('aria-label',`Cantidad de fichas de ${labels[item.id]}`);value.disabled=locked;value.onchange=()=>{const n=Number(value.value);if(value.value.trim()==='' || !Number.isSafeInteger(n) || n<0 || n>limit){error('Máximo 5 fichas por opción y 1 en El Gran Tesoro.');renderChips();return;}chips[i]=n;error('');renderChips();};minus.onclick=()=>{chips[i]--;renderChips();};plus.onclick=()=>{chips[i]++;renderChips();};controls.append(minus,value,plus);card.append(title,controls);grid.append(card);});const sum=chips.reduce((a,b)=>a+b,0);$('draft-summary').textContent=`${sum} ${sum===1?'ficha':'fichas'} · ${money(sum*50)}`;$('save-person').disabled=locked||!db||sum===0;$('double').disabled=locked||sum===0||chips.some((n,i)=>n*2>(PERSONAL_LAYOUT[i].id==='tesoro'?1:5));$('person-select').disabled=locked;$('person-search').disabled=locked;$('create-account').disabled=locked;$('refill-account').disabled=locked;$('personal-strength').disabled=locked;}
function drawWheel(){stage.draw(wheelFace,rotation,wheelSpinning);project();}
function renderExposure(round) {
  const panel=$('exposure-panel'),list=$('exposure-list');list.replaceChildren();panel.hidden=round.status!=='open'||!round.wagers.length;
  if(panel.hidden)return;
  try{const closed=closePersonalRound(round);for(const option of PERSONAL_LAYOUT){const slot=slots.find(x=>x.id===option.id),preview=previewPersonalRound(closed,slot.slot).preview,row=document.createElement('p');row.textContent=preview.status==='special_preview'?`Si sale ${labels[option.id]}: ${preview.prizeCount} premio(s)` : preview.status==='manual_pending'?`Si sale ${labels[option.id]}: ${money(preview.people.reduce((a,p)=>a+p.matchedCents,0))} apostados; pago según multiplicador manual` : `Si sale ${labels[option.id]}: ${money(preview.paymentCents)} en pagos`;list.append(row);}}
  catch {const row=document.createElement('p');row.textContent='No se pudo calcular la vista previa.';list.append(row);}
}
function renderRound(round){current=round;project();renderExposure(round);const persons=new Map();for(const w of round.wagers){if(!persons.has(w.personId))persons.set(w.personId,{id:w.personId,name:w.name,wagers:[]});persons.get(w.personId).wagers.push(w);}const list=$('person-list');list.replaceChildren();const personIds=accountIds;let total=0;const table=document.createElement('table');table.className='participants-table';const head=document.createElement('tr');for(const title of ['Participante',...PERSONAL_LAYOUT.map(x=>labels[x.id]),'Fichas','Saldo','Acción']){const th=document.createElement('th');th.scope='col';th.textContent=title;head.append(th);}const thead=document.createElement('thead');thead.append(head);table.append(thead);const tbody=document.createElement('tbody');for(const person of persons.values()){const tr=document.createElement('tr');const name=document.createElement('th');name.scope='row';name.textContent=`${person.name} · #${personIds.get(person.id)}`;tr.append(name);for(const item of PERSONAL_LAYOUT){const td=document.createElement('td');td.textContent=String(person.wagers.filter(w=>w.category===item.id).reduce((sum,w)=>sum+w.cents/50,0));tr.append(td);}const amount=person.wagers.reduce((sum,w)=>sum+w.cents,0);total+=amount;const sumCell=document.createElement('td');sumCell.textContent=String(amount/50);tr.append(sumCell);const balanceCell=document.createElement('td');balanceCell.textContent=String(accounts.find(a=>a.id===person.id)?.balance??'—');tr.append(balanceCell);const actions=document.createElement('td');if(round.status==='open'){const remove=document.createElement('button');remove.className='ghost';remove.type='button';remove.textContent='Retirar';remove.disabled=busy;remove.onclick=async()=>{if(confirm(`¿Retirar a ${person.name} de esta ronda?`))await change({type:'remove',personId:person.id});};actions.append(remove);}tr.append(actions);tbody.append(tr);}table.append(tbody);if(persons.size)list.append(table);$('registered-summary').textContent=`${persons.size} participante(s) · ${money(total)}`;if(!persons.size){const empty=document.createElement('p');empty.className='hint';empty.textContent='Aún no hay participantes registrados.';list.append(empty);}const waitMs=(round.readyAt??0)-Date.now();if(revealTimer){clearTimeout(revealTimer);revealTimer=null;}if(round.status==='previewed'&&(waitMs>0||round.finished===false)){$('close-spin').hidden=true;$('new-round').hidden=true;const pending=$('round-summary');pending.replaceChildren();$('round-result').textContent='Giro en curso. El resultado estará disponible al terminar.';if(waitMs>0){revealTimer=setTimeout(async()=>{try{current=await readPersonalRound(db);renderRound(current);}catch(e){error(e.message||'No se pudo recuperar la ronda.');}},Math.min(waitMs+50,2147483647));}else{const recover=document.createElement('button');recover.type='button';recover.className='ghost';recover.textContent='Recuperar giro interrumpido';recover.disabled=busy;recover.onclick=async()=>{if(confirm('Usa esta opción solo si la animación se interrumpió. ¿Continuar?')){if(await change({type:'finish'})){rotation=targetRotation(0,slots.length,slots.findIndex(s=>s.slot===current.slot),1)%360;drawWheel();}}};pending.append(recover);}renderChips();return;}$('close-spin').hidden=round.status!=='open';$('close-spin').disabled=busy||!persons.size;$('new-round').hidden=round.status!=='previewed';$('new-round').disabled=busy||(round.status==='previewed'&&(round.preview.status==='manual_pending'||!round.settled));const summary=$('round-summary');summary.replaceChildren();if(round.status==='previewed'){const winner=slots.find(s=>s.slot===round.slot);$('round-result').textContent=`Resultado: ${labels[winner.id]}`;const info=document.createElement('p');info.textContent=round.preview.status==='manual_pending'?`Apuestas: ${money(round.preview.totalCents)} · Pago pendiente del multiplicador`:`Apuestas: ${money(round.preview.totalCents)} · Pago total: ${money(round.preview.paymentCents)}${round.multiplier?' · Multiplicador: '+round.multiplier+'×':''}`;summary.append(info);if(!round.settled && round.preview.status!=='manual_pending'){const settle=document.createElement('button');settle.className='ghost';settle.type='button';settle.textContent='Acreditar fichas de la ronda';settle.disabled=busy;settle.onclick=()=>change({type:'settle'});summary.append(settle);}if(round.bonus?.active){const bonusInfo=document.createElement('p');bonusInfo.textContent=`Multiplicador especial: ${round.bonus.factor}× al ${labels[round.bonus.category]}`;summary.append(bonusInfo);}if(round.preview.status==='manual_pending'){const note=document.createElement('p');note.textContent='Resuelve el minijuego fuera de la app e ingresa el mismo multiplicador para todos los ganadores.';const input=document.createElement('input');input.type='number';input.min='1';input.step='1';input.className='entry';input.placeholder='Ej. 10';input.setAttribute('aria-label','Multiplicador del minijuego');const submit=document.createElement('button');submit.type='button';submit.className='ghost';submit.textContent='Confirmar multiplicador';submit.disabled=busy;submit.onclick=async()=>{const multiplier=Number(input.value);if(!input.value || !Number.isSafeInteger(multiplier)||multiplier<1){error('Ingresa un multiplicador entero positivo.');return;}if(confirm(`¿Confirmar ${multiplier}× para esta ronda?`))await change({type:'multiplier',multiplier});};summary.append(note,input,submit);}for(const person of round.preview.people){if(person.matchedCents===0)continue;const row=document.createElement('p');row.textContent=person.status==='manual_pending'?`${person.name} · #${personIds.get(person.personId)}: ${money(person.matchedCents)} apostados · multiplicador pendiente`:person.status==='special_preview'?`${person.name} · #${personIds.get(person.personId)}: 1 premio ${labels[winner.id]} · sin devolución`:`${person.name} · #${personIds.get(person.personId)}: ${person.paymentCents/50} fichas · ${money(person.paymentCents)}`;summary.append(row);if(person.status==='manual_pending')continue;if(person.status!=='special_preview'){const status=document.createElement('p');status.textContent=round.settled?'Fichas acreditadas al saldo':'Acreditación pendiente';summary.append(status);continue;}const delivered=round.delivered?.includes(person.personId),status=document.createElement('p');status.textContent=delivered?`Entrega de prueba confirmada${round.prizes?.[person.personId]?' · '+round.prizes[person.personId]:''}`:'Entrega de prueba pendiente';summary.append(status);if(!delivered){const button=document.createElement('button');button.className='ghost';button.type='button';button.disabled=busy;button.textContent='Confirmar entrega de prueba';let select;if(round.preview.status==='special_preview'){select=document.createElement('select');select.className='entry';select.setAttribute('aria-label',`Premio para ${person.name}`);for(const value of ['','Celular','Cheque','US$10','US$20']){const option=document.createElement('option');option.value=value;option.textContent=value||'Selecciona el premio entregado';select.append(option);}summary.append(select);}button.onclick=async()=>{const prize=select?.value;if(select&&!prize){error('Selecciona el premio entregado.');return;}if(confirm(`¿Confirmar la entrega de prueba a ${person.name}${prize?' · '+prize:''}?`))await change({type:'deliver',personId:person.personId,prize});};summary.append(button);}}if(round.preview.status==='special_preview'){const count=document.createElement('p');count.textContent=`Premios por entregar: ${round.preview.prizeCount}`;summary.append(count);}}else $('round-result').textContent=persons.size?'Listo para cerrar apuestas.':'Registra participantes para comenzar.';renderChips();}
function renderHistory(rounds){const parent=$('round-history');parent.replaceChildren();if(!rounds.length){const p=document.createElement('p');p.textContent='Aún no hay rondas terminadas.';parent.append(p);return;}for(const round of rounds){const slot=slots.find(s=>s.slot===round.slot),p=document.createElement('p');p.textContent=`${labels[slot.id]} · ${round.preview.people.length} participante(s) · ${money(round.preview.totalCents)}`;parent.append(p);}}
async function refreshHistory(){if(!db||!$('history-panel').open)return;renderHistory(await readPersonalHistory(db));}
$('history-panel').addEventListener('toggle',()=>{if($('history-panel').open)refreshHistory().catch(()=>error('No se pudo cargar el historial.'));});
async function change(action){if(busy)return false;busy=true;renderChips();error('');let saved=false;try{let round=await changePersonalRound(db,action);saved=true;current=round;updates?.postMessage('changed');if(action.type==='multiplier'){round=await changePersonalRound(db,{type:'settle'});current=round;updates?.postMessage('changed');}try{await refreshAccounts();renderRound(round);await refreshHistory();}catch{error('Cambio guardado, pero no se pudo actualizar la pantalla. Recarga para verificarlo.');}return true;}catch(e){error(saved?'El resultado quedó guardado; revisa si falta acreditar las fichas.':(e.message || 'No se confirmó el guardado.'));try{current=await readPersonalRound(db);await refreshAccounts();}catch{}return false;}finally{busy=false;if(current)renderRound(current);else renderChips();if(updatePending){updatePending=false;syncOtherTab();}}}
$('clear-draft').onclick=()=>{if(busy)return;chips=Array(8).fill(0);error('');renderChips();};
$('personal-strength').addEventListener('input',e=>{$('personal-strength-value').textContent=`${e.target.value} / 5`;});
$('double').onclick=()=>{if(busy || chips.some((n,i)=>n*2>(PERSONAL_LAYOUT[i].id==='tesoro'?1:5)))return;chips=chips.map(n=>n*2);renderChips();};
$('person-select').onchange=renderBalance;
$('create-account').onclick=async()=>{if(busy||!db)return;const name=$('person-name').value.trim(),raw=$('initial-chips').value,balance=Number(raw);if(!name||raw===''||!Number.isSafeInteger(balance)||balance<0){error('Escribe el nombre y una cantidad válida de fichas.');return;}const duplicate=accounts.some(a=>personalNameKey(a.name)===personalNameKey(name));if(duplicate&&!confirm('Ya existe una persona con ese nombre. ¿Registrar a otra persona distinta?'))return;busy=true;try{const account=await createAccount(db,{id:crypto.randomUUID(),name,balance,allowDuplicate:duplicate});$('person-search').value='';await refreshAccounts();$('person-select').value=account.id;renderBalance();$('person-name').value='';$('initial-chips').value='0';updates?.postMessage('changed');error('Participante creado.');}catch(e){error(e.message);}finally{busy=false;renderChips();}};
$('refill-account').onclick=async()=>{if(busy||!db)return;const account=accounts.find(a=>a.id===$('person-select').value),raw=$('refill-chips').value,chipsToAdd=Number(raw);if(!account||raw===''||!Number.isSafeInteger(chipsToAdd)||chipsToAdd<1){error('Selecciona una persona y una cantidad positiva.');return;}busy=true;try{await addAccountChips(db,account.id,chipsToAdd);await refreshAccounts();$('refill-chips').value='';updates?.postMessage('changed');if(current)renderRound(current);error('Fichas agregadas.');}catch(e){error(e.message);}finally{busy=false;renderChips();}};
$('save-person').onclick=async()=>{const account=accounts.find(a=>a.id===$('person-select').value);if(!account){error('Selecciona un participante.');return;}const entry={personId:account.id,name:account.name,chips:[...chips],ids:PERSONAL_LAYOUT.map(()=>crypto.randomUUID())};if(await change({type:'add',entry})){chips=Array(8).fill(0);renderChips();}};
$('spin-bonus').onclick=()=>{if(!wheelSpinning||bonusPromise)return;$('spin-bonus').disabled=true;bonusPromise=changePersonalRound(db,{type:'bonus'}).then(async round=>{await animateBonus(round.bonus);updates?.postMessage('changed');return round;}).catch(e=>{error(e.message||'No se pudo guardar el multiplicador.');return readPersonalRound(db);});};
$('close-spin').onclick=async()=>{if(busy||!current||current.status!=='open')return;if(chips.some(n=>n>0)){error('Tienes una selección sin registrar. Regístrala o límpiala antes de girar.');return;}busy=true;renderRound(current);error('');let committed=false;try{const reduced=matchMedia('(prefers-reduced-motion: reduce)').matches;let round=await changePersonalRound(db,{type:'spin',activateBonus:$('bonus-before').checked,reducedMotion:reduced});committed=true;updates?.postMessage('changed');const winner=slots.findIndex(s=>s.slot===round.slot);if(winner<0)throw Error('Resultado inválido');const startAngle=rotation,landing=.1+randomIndex(41)*.02,end=targetRotation(rotation,slots.length,winner,2+Number($('personal-strength').value),landing),duration=reduced?0:30000;let first;wheelSpinning=true;visibleBonus=null;bonusPromise=null;$('spin-bonus').hidden=round.bonus.active;$('spin-bonus').disabled=round.bonus.active;$('spin-bonus-result').textContent='';if(round.bonus.active)void animateBonus(round.bonus);$('round-result').textContent='Girando…';await new Promise(resolve=>{function frame(now){if(first===undefined)first=now;const t=duration?Math.min(1,(now-first)/duration):1;if(t>=2/3&&t<1&&duration)$('personal-wheel-space').classList.add('zoom');rotation=startAngle+(end-startAngle)*wheelTravel(t);drawWheel();if(t<1)requestAnimationFrame(frame);else resolve();}requestAnimationFrame(frame);});$('spin-bonus').disabled=true;$('spin-bonus').hidden=true;if(bonusPromise)round=await bonusPromise;round=await changePersonalRound(db,{type:'finish'});if(round.preview.status!=='manual_pending')round=await changePersonalRound(db,{type:'settle'});await refreshAccounts();wheelSpinning=false;rotation=end%360;current=round;drawWheel();stage.finish();renderRound(round);updates?.postMessage('changed');await refreshHistory();}catch(e){if(committed)updates?.postMessage('changed');error(committed?'El resultado quedó guardado. Vuelve a abrir el registro para verlo.':(e.message || 'No se confirmó el giro. Vuelve a abrir el registro para comprobar el resultado.'));try{current=await readPersonalRound(db);}catch{} }finally{$('spin-bonus').hidden=true;wheelSpinning=false;drawWheel();busy=false;if(current)renderRound(current);if(updatePending){updatePending=false;syncOtherTab();}}};
$('export-history').onclick=async()=>{try{const backup=await readPersonalBackup(db);if(!backup.accounts.length){error('Aún no hay participantes para descargar.');return;}const data=JSON.stringify(backup),url=URL.createObjectURL(new Blob([data],{type:'application/json'})),a=document.createElement('a');a.href=url;a.download='ruletea-saldos-prueba.json';document.body.append(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),1000);}catch(e){error(e.message || 'No se pudo descargar el respaldo.');}};
$('export-legacy').onclick=async()=>{try{const backup=await readLegacyPersonalBackup(),data=JSON.stringify(backup,null,2),url=URL.createObjectURL(new Blob([data],{type:'application/json'})),a=document.createElement('a');a.href=url;a.download='ruletea-registros-anteriores.json';document.body.append(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),1000);}catch(e){error(e.message||'No se pudo descargar el registro anterior.');}};
$('restore-file').onchange=async event=>{const file=event.target.files?.[0];if(!file||busy)return;try{if(file.size>12*1024*1024)throw Error('El archivo supera el límite permitido.');if(!confirm('Restaurar solo funciona si este navegador no tiene datos de la modalidad. ¿Continuar?'))return;busy=true;renderChips();const round=await restorePersonalBackup(db,await file.text());current=round;await refreshAccounts();rotation=round.status==='previewed'&&round.finished!==false&&(round.readyAt??0)<=Date.now()?targetRotation(0,slots.length,slots.findIndex(s=>s.slot===round.slot),1)%360:0;drawWheel();renderRound(round);await refreshHistory();updates?.postMessage('changed');error('Respaldo restaurado. Revisa los datos.');}catch(e){error(e.message || 'No se pudo restaurar.');}finally{busy=false;event.target.value='';if(current)renderRound(current);}};
$('new-round').onclick=async()=>{if(!confirm('¿Guardar el resultado y comenzar una nueva ronda?'))return;$('spin-bonus-result').textContent='';if(await change({type:'new'})){rotation=0;$('personal-wheel-space').classList.remove('zoom');drawWheel();}};
renderChips();drawWheel();try{db=await openPersonalStore();current=await readPersonalRound(db);await refreshAccounts();if(current.status==='previewed'&&current.finished!==false&&(current.readyAt??0)<=Date.now()){const winner=slots.findIndex(s=>s.slot===current.slot);rotation=targetRotation(0,slots.length,winner,1)%360;}drawWheel();renderRound(current);await refreshHistory();}catch(e){error(e.message || 'Almacenamiento no disponible.');$('registered-summary').textContent='No se pudo abrir el registro.';}
