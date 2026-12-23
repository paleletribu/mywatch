const nativa = window.MyWatchNative;
let dati = null;
let installata = null;   // numero Mk dell'APK sul telefono
let nuova = 0;           // numero Mk dell'ultimo APK pubblicato
let avviso = '';
let progresso = null;    // download dell'APK in corso: {letti, totale} in byte
let ambito = 30; // giorni mostrati in Andamento (0 = tutto)
let sv = null;                       // sveglie e suoneria, dall'APK
let bozza = null;                    // sveglia che si sta scrivendo
let daEliminare = 0;
const GIORNI = ['Lun','Mar','Mer','Gio','Ven','Sab','Dom'];
const manda = o => nativa.postMessage(JSON.stringify(o));
const vuota = () => ({id:0, nome:'', ora:'07:00', tipo:'una', giorni:[], n:1, g:6, attiva:true});
const due = n => String(n).padStart(2, '0');
const $ = id => document.getElementById(id);
const esc = t => String(t).replace(/[&<>"]/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
const num = (v, d = 0) => v.toLocaleString('it-IT', {minimumFractionDigits:d, maximumFractionDigits:d});
const giorno = s => s.slice(8) + '/' + s.slice(5, 7) + '/' + s.slice(2, 4);
const schermata = () => ['peso','andamento','sveglie'].includes(location.hash.slice(1)) ? location.hash.slice(1) : 'oggi';
const scheda = (nome, valore, icona = '', classe = '', delta = '', det = '') =>
  `<div class="scheda"${det ? ` data-det="${det}" style="cursor:pointer"` : ''}>${icona ? `<div class="icona ${classe}">${icona}</div>` : ''}` +
  `<div class="etichetta">${nome}</div><div class="numero">${valore}</div>` +
  (delta ? `<div class="delta">${delta}</div>` : '') + '</div>';
const ultimaTemp = () => { const g = (dati.giorni || []).filter(x => x.tempPelle != null); return g.length ? g[g.length - 1].tempPelle : null; };
const dett = () => /^#d-(passi|battito|sonnoMin|peso|tempPelle)$/.test(location.hash) ? location.hash.slice(3) : '';
const ore = m => Math.floor(m / 60) + ' h ' + String(m % 60).padStart(2, '0');

// Misure del corpo mostrate nella scheda Peso: [chiave, nome, unità]
const CORPO = [
  ['grasso','Massa grassa','%'], ['bmi','BMI',''], ['muscoliPerc','Muscoli','%'],
  ['muscoliKg','Massa muscolare','kg'], ['magraKg','Massa magra','kg'],
  ['acquaPerc','Acqua','%'], ['acquaKg','Acqua','kg'], ['ossaKg','Ossa','kg'],
  ['proteinePerc','Proteine','%'], ['viscerale','Grasso viscerale',''],
  ['metabolismo','Metabolismo basale','kcal'], ['etaCorpo','Età corporea','anni'],
  ['punteggio','Punteggio corpo',''], ['altezza','Altezza','cm']];
const COLORI = ['#fb7185','#a78bfa','#2dd4bf','#fbbf24','#34d399','#f472b6','#60a5fa'];


// --- Rapporto del corpo (fasce di giudizio come nelle app delle bilance) ---
const BLU = '#60a5fa', VERDE = '#34d399', GIALLO = '#fbbf24', ARANCIO = '#fb923c', ROSSO = '#f87171';
function barra(v, bordi, nomi, colori, min, max) {
  const n = nomi.length, lim = [min, ...bordi, max];
  let i = bordi.findIndex(b => v < b); if (i < 0) i = n - 1;
  const fr = Math.max(0, Math.min(1, (v - lim[i]) / ((lim[i + 1] - lim[i]) || 1)));
  const pos = (i + fr) / n * 100;
  return `<div class="fascia"><div class="seg">${colori.map(c => `<i style="background:${c}"></i>`).join('')}` +
    `<b style="left:${pos}%"></b></div><div class="nomi">${nomi.map(t => `<span>${t}</span>`).join('')}</div>` +
    `<div class="soglie">${bordi.map((b, j) => `<span style="left:${(j + 1) / n * 100}%">${num(b, b % 1 ? 1 : 0)}</span>`).join('')}</div></div>`;
}
function voceRapporto(titolo, valore, nome, colore, fascia, riga) {
  return `<div class="scheda voce"><div class="riga"><b>${titolo}</b><span><b>${valore}</b>` +
    (nome ? ` · <span style="color:${colore}">${nome}</span>` : '') + `</span></div>` +
    (fascia || '') + (riga ? `<div class="etichetta">${riga}</div>` : '') + '</div>';
}
function rapportoHtml(serie, pesoUlt) {
  const ult = k => { const a = serie(k); return a.length ? a[a.length - 1] : null; };
  const g = ult('grasso');
  if (!g) return '';
  const quando = g.data, ag = k => { const a = serie(k).find(m => m.data === quando); return a ? a.valore : null; };
  const pr = dati.profilo, m = !pr || pr.sesso === 'm';
  const h = pr ? pr.altezza : null;
  const out = [];
  const classifica = (v, bordi, nomi, colori) => { let i = bordi.findIndex(b => v < b); if (i < 0) i = nomi.length - 1; return [nomi[i], colori[i]]; };
  const fascia = (titolo, v, u, bordi, nomi, colori, min, max, dec = 1) => {
    const [n, c] = classifica(v, bordi, nomi, colori);
    const normale = nomi.indexOf('Normale');
    let riga = '';
    if (normale >= 0) {
      const a = normale === 0 ? null : bordi[normale - 1], b = normale >= bordi.length ? null : bordi[normale];
      riga = 'Intervallo normale: ' + (a == null ? 'fino a ' + num(b, dec) : b == null ? 'da ' + num(a, dec) : num(a, dec) + ' – ' + num(b, dec)) + (u ? ' ' + u : '');
    }
    out.push(voceRapporto(titolo, num(v, dec) + (u ? ' ' + u : ''), n, c, barra(v, bordi, nomi, colori, min, max), riga));
  };
  const bmi = ag('bmi'); if (bmi != null) fascia('IMC', bmi, '', [18.5, 25, 30], ['Basso', 'Normale', 'Alto', 'Molto alto'], [BLU, VERDE, ARANCIO, ROSSO], 10, 45);
  fascia('Massa grassa', g.valore, '%', m ? [12, 18, 23, 28] : [20, 28, 33, 38],
    ['Molto basso', 'Basso', 'Normale', 'Aumentato', 'Alto'], [BLU, '#38bdf8', VERDE, ARANCIO, ROSSO], 3, m ? 45 : 55);
  const ac = ag('acquaPerc'); if (ac != null) fascia('Acqua', ac, '%', [55, 65.1], ['Insufficiente', 'Normale', 'Buono'], [ROSSO, VERDE, BLU], 35, 75);
  const pt = ag('proteinePerc'); if (pt != null) fascia('Proteine', pt, '%', [16, 18], ['Insufficiente', 'Normale', 'Buono'], [ROSSO, VERDE, BLU], 5, 25);
  const vi = ag('viscerale'); if (vi != null) fascia('Grasso viscerale', vi, '', [10, 15], ['Normale', 'Alto', 'Molto alto'], [VERDE, ARANCIO, ROSSO], 1, 30, 0);
  const bm = ag('metabolismo'); if (bm != null) out.push(voceRapporto('Metabolismo basale', num(bm, 0) + ' kcal'));
  const mk = ag('muscoliKg'); if (mk != null) out.push(voceRapporto('Muscoli', num(mk, 1) + ' kg'));
  const ok = ag('ossaKg'); if (ok != null) out.push(voceRapporto('Massa ossea', num(ok, 1) + ' kg'));
  const ec = ag('etaCorpo');
  if (ec != null) {
    const d = pr ? ec - pr.eta : null;
    out.push(voceRapporto('Età del corpo', num(ec, 0) + ' anni', d == null ? '' : d > 0 ? 'Superiore all\'età reale' : d < 0 ? 'Inferiore all\'età reale' : 'Pari all\'età reale',
      d == null ? '' : d > 0 ? ARANCIO : VERDE, '', d == null ? '' : 'Età reale ' + pr.eta + ' anni (differenza ' + (d > 0 ? '+' : '') + d + ')'));
  }
  if (h) {
    const ideale = m ? (h - 80) * 0.7 : (h - 70) * 0.6, q = (h / 100) ** 2;
    const pe = pesoUlt != null ? pesoUlt : null;
    out.push(voceRapporto('Peso ideale', num(ideale, 1) + ' kg', pe == null ? '' : classifica(pe, [18.5 * q, 25 * q, 30 * q], ['Sottopeso', 'Bilanciato', 'Sovrappeso', 'Obeso'], [BLU, VERDE, ARANCIO, ROSSO])[0],
      pe == null ? '' : classifica(pe, [18.5 * q, 25 * q, 30 * q], ['Sottopeso', 'Bilanciato', 'Sovrappeso', 'Obeso'], [BLU, VERDE, ARANCIO, ROSSO])[1],
      pe == null ? '' : barra(pe, [18.5 * q, 25 * q, 30 * q], ['Sottopeso', 'Bilanciato', 'Sovrappeso', 'Obeso'], [BLU, VERDE, ARANCIO, ROSSO], 30, 130)));
  }
  const sc = ag('punteggio'); if (sc != null) out.unshift(voceRapporto('Punteggio del corpo', num(sc, 0)));
  const dabil = (serie('grasso').find(x => x.data === quando) || {}).fonte === 'bilancia';
  return `<h3 class="titolo-rapporto">Rapporto del corpo · ${giorno(quando)}</h3>` + out.join('') +
    (dabil ? '<p class="etichetta">Valori calcolati dall\'impedenza della bilancia con formule aperte: sono stime e possono differire di poco da Zepp. Il punteggio del corpo di Zepp non si può calcolare.</p>' : '') + '<br>';
}
function avvisoCorpo(serie) {
  const g = serie('grasso');
  if (g.length) return '';
  const b = dati.bilancia;
  let t;
  if (!dati.profilo) t = 'Mancano altezza, data di nascita e sesso: compila «Profilo per la bilancia» qui sotto e salva, poi grasso, acqua, muscoli e il resto verranno calcolati.';
  else if (b && b.pesate > 0 && b.conImp === 0) t = 'Le pesate della bilancia (' + b.pesate + ') non contengono l\'impedenza, quindi non si può calcolare acqua, grasso e muscoli. Pesati scalzo, con i piedi bagnati o umidi sugli elettrodi, e tieni WatchP aperto vicino alla bilancia.';
  else if (b && b.pesate === 0) t = 'WatchP non ha ancora ricevuto pesate dirette dalla bilancia: i valori come l\'acqua arrivano solo da pesate con impedenza lette da WatchP (o dall\'import Zepp).';
  else t = 'Nessun valore di grasso/acqua disponibile per ora.';
  return '<div class="scheda"><b>Perché mancano acqua, grasso e muscoli</b><p class="etichetta">' + t + '</p></div><br>';
}
function formProfilo() {
  const p = dati.profilo || {};
  return `<details class="scheda" ${dati.profilo ? '' : 'open'}><summary><b>Profilo per la bilancia</b></summary>` +
    '<p class="etichetta">Servono altezza, data di nascita e sesso per calcolare grasso, acqua, muscoli e il resto dalla bilancia. Restano solo su questo telefono.</p>' +
    `<input id="pAltezza" type="number" inputmode="decimal" placeholder="Altezza in cm" value="${p.altezza || ''}">` +
    `<input id="pNascita" type="date" value="${p.nascita || ''}">` +
    `<select id="pSesso"><option value="m" ${p.sesso !== 'f' ? 'selected' : ''}>Uomo</option><option value="f" ${p.sesso === 'f' ? 'selected' : ''}>Donna</option></select>` +
    '<p><button id="pSalva">Salva profilo</button></p></details>';
}

let grafici = 0;
function grafico(titolo, punti, colore = '#2dd4bf') {
  if (punti.length < 2) return `<div class="scheda"><div class="etichetta">${titolo}</div>Servono almeno due valori.</div>`;
  const min = Math.min(...punti), max = Math.max(...punti), giu = max - min || 1;
  const xy = punti.map((v, i) => [(i / (punti.length - 1) * 300), (112 - (v - min) / giu * 94)]);
  // curva morbida a onda (Catmull-Rom → Bezier)
  const f = n => n.toFixed(1);
  let curva = `M${f(xy[0][0])},${f(xy[0][1])}`;
  const lim = y => Math.max(4, Math.min(126, y));
  for (let i = 0; i < xy.length - 1; i++) {
    const p0 = xy[Math.max(0, i - 1)], p1 = xy[i], p2 = xy[i + 1], p3 = xy[Math.min(xy.length - 1, i + 2)];
    curva += ` C${f(p1[0] + (p2[0] - p0[0]) / 6)},${f(lim(p1[1] + (p2[1] - p0[1]) / 6))} ${f(p2[0] - (p3[0] - p1[0]) / 6)},${f(lim(p2[1] - (p3[1] - p1[1]) / 6))} ${f(p2[0])},${f(p2[1])}`;
  }
  const id = 'g' + (++grafici), [lx, ly] = xy[xy.length - 1];
  return `<div class="scheda"><div class="etichetta">${titolo} · da ${num(min, max % 1 ? 1 : 0)} a ${num(max, max % 1 ? 1 : 0)}</div>
    <svg viewBox="0 0 300 130" preserveAspectRatio="none">
    <defs><linearGradient id="${id}" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="${colore}" stop-opacity=".4"/><stop offset="1" stop-color="${colore}" stop-opacity="0"/>
    </linearGradient></defs>
    <path d="${curva} L300,130 L0,130 Z" fill="url(#${id})"/>
    <path d="${curva}" fill="none" stroke="${colore}" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" vector-effect="non-scaling-stroke"/>
    <circle cx="${lx.toFixed(1)}" cy="${ly.toFixed(1)}" r="4" fill="${colore}"/></svg></div>`;
}

async function controlla(aMano) {
  if (progresso) return;  // download già in corso
  if (installata === null) {
    if (aMano) { avviso = 'Per usare questo pulsante installa una volta l’ultimo APK dal link.'; disegna(); }
    return;
  }
  if (aMano) { avviso = 'Controllo…'; nativa.postMessage('leggi'); disegna(); }
  try {
    const r = await fetch('https://api.github.com/repos/paleletribu/mywatch/releases/latest', {cache:'no-store'});
    if (!r.ok) throw new Error();
    nuova = Number((/^mk-(\d+)$/.exec((await r.json()).tag_name) || [])[1]) || 0;
    if (nuova > installata && aMano) { scarica(); return; }
    avviso = aMano ? 'È già tutto aggiornato.' : '';
  } catch { avviso = aMano ? 'Non riesco a controllare. C’è internet?' : ''; }
  disegna();
}

function scarica() {
  avviso = 'Scarico il nuovo APK…';
  progresso = {letti: 0, totale: 0};
  nativa.postMessage('aggiorna');
  disegna();
}

const MB = n => (n / 1048576).toLocaleString('it-IT', {maximumFractionDigits: 1});
function testoProgresso() {
  const {letti, totale} = progresso;
  if (totale > 0 && letti >= totale) return 'Scaricato (' + MB(totale) + ' MB). Avvio l’installazione…';
  return totale > 0 ? `Scarico… ${Math.floor(letti / totale * 100)}% · ${MB(letti)} di ${MB(totale)} MB`
    : (letti ? `Scarico… ${MB(letti)} MB` : 'Mi collego a GitHub…');
}
function riquadroProgresso() {
  const noto = progresso.totale > 0;
  const perc = noto ? Math.min(100, Math.floor(progresso.letti / progresso.totale * 100)) : 0;
  return '<div id="scarico">' + (noto ? `<div class="barra"><div id="barra-i" style="width:${perc}%"></div></div>` : '') +
    `<p class="etichetta"><span class="rotella"></span><span id="barra-t">${testoProgresso()}</span></p></div>`;
}
function aggiornaProgresso() {
  if (schermata() !== 'oggi') return;
  const i = $('barra-i'), t = $('barra-t');
  if (!t || (progresso.totale > 0 && !i) || (!progresso.totale && i)) { disegna(); return; }
  if (i) i.style.width = Math.min(100, Math.floor(progresso.letti / progresso.totale * 100)) + '%';
  t.textContent = testoProgresso();
}

function riquadroAggiornamento() {
  const pronta = installata !== null && nuova > installata ? `È pronta la <b>Mk ${nuova}</b>. ` : '';
  return `<div>${pronta ? `<p>${pronta}</p>` : ''}<p><button id="aggiorna"${progresso ? ' disabled' : ''}>Aggiorna</button></p>` +
    (progresso ? riquadroProgresso() : avviso ? `<p class="etichetta">${esc(avviso)}</p>` : '') + '</div>';
}

const GIORNI_F = ['lunedì','martedì','mercoledì','giovedì','venerdì','sabato','domenica'];
const ORD_M = {1:'primo',2:'secondo',3:'terzo',4:'quarto',5:'quinto','-1':'ultimo'};
const ORD_F = {1:'prima',2:'seconda',3:'terza',4:'quarta',5:'quinta','-1':'ultima'};
const tipoDi = s => s.mensile ? 'mese' : (s.giorni && s.giorni.length ? 'sett' : 'una');
function quandoSuona(s) {
  if (s.mensile) {
    const f = s.mensile.giorno === 7;
    return 'Ogni ' + (f ? ORD_F : ORD_M)[s.mensile.n] + ' ' + GIORNI_F[s.mensile.giorno - 1] + ' del mese';
  }
  const g = s.giorni || [];
  if (!g.length) return 'Una volta sola';
  if (g.length === 7) return 'Tutti i giorni';
  return [...g].sort().map(n => GIORNI[n - 1]).join(' · ');
}

function schedaOrologio(o) {
  const ora = t => { const d = new Date(t); return due(d.getHours()) + ':' + due(d.getMinutes()); };
  return `<div class="scheda"><b>Dall'orologio</b>
    <div class="riga"><span>❤️ Battito</span><span>${o.bpm ? o.bpm + ' bpm · ' + ora(o.tBpm) : '—'}</span></div>
    <div class="riga"><span>👣 Passi (contatore dell'orologio)</span><span>${num(o.passi)} · ${ora(o.t)}</span></div></div>`;
}

function schermataSveglie(c) {
  const mensileOk = installata !== null && installata >= 44;
  if (!sv) { c.innerHTML = '<div class="scheda">Per le sveglie serve la Mk 7: tocca <b>Aggiorna</b> in Oggi.</div>'; return; }
  bozza = bozza || vuota();
  const attenzione = !sv.esatte ? 'Consenti “Sveglie e promemoria” a WatchP nelle impostazioni del telefono.'
    : !sv.avvisi ? 'Le notifiche di WatchP sono spente: accendile, altrimenti la sveglia non compare.' : '';
  c.innerHTML = (attenzione ? `<div class="scheda">${attenzione}</div>` : '') +
    sv.lista.map(s => `<div class="scheda sveglia${s.attiva ? '' : ' spenta'}">
      <div class="riga senza"><span class="ora">${due(s.ora)}:${due(s.minuto)}</span>
        <button data-attiva="${s.id}" class="interr${s.attiva ? ' on' : ''}" aria-label="${s.attiva ? 'Spegni' : 'Accendi'}"><i></i></button></div>
      <div class="nomesv">${esc(s.nome || 'Sveglia')}</div>
      <div class="etichetta">${quandoSuona(s)}</div>
      <div class="azioni"><button data-modifica="${s.id}" class="chiaro piccolo">Modifica</button>
      <button data-elimina="${s.id}" class="chiaro piccolo">${daEliminare === s.id ? 'Tocca per confermare' : 'Elimina'}</button></div>
    </div>`).join('') +
    `<div class="scheda"><b>${bozza.id ? 'Modifica sveglia' : 'Nuova sveglia'}</b>
      <p><input id="nome" maxlength="60" placeholder="Nome (es. Lodi)" value="${esc(bozza.nome)}"></p>
      <p><input id="ora" type="time" value="${bozza.ora}"></p>
      <div class="segmenti">${[['una','Una volta'],['sett','Ogni settimana'],['mese','Ogni mese']].map(([t, nome]) =>
        `<button data-tipo="${t}" class="${bozza.tipo === t ? 'qui' : ''}">${nome}</button>`).join('')}</div>
      ${bozza.tipo === 'sett' ? `<p>${GIORNI.map((g, i) => `<button data-giorno="${i + 1}" class="piccolo ${bozza.giorni.includes(i + 1) ? '' : 'chiaro'}">${g}</button>`).join(' ')}</p>
        <p class="etichetta">Scegli almeno un giorno.</p>` : ''}
      ${bozza.tipo === 'mese' ? (mensileOk ? `<div class="due-colonne">
        <select id="mn">${[1,2,3,4,5,-1].map(n => `<option value="${n}"${bozza.n === n ? ' selected' : ''}>${n === -1 ? 'Ultimo/a' : n + '°'}</option>`).join('')}</select>
        <select id="mg">${GIORNI_F.map((g, i) => `<option value="${i + 1}"${bozza.g === i + 1 ? ' selected' : ''}>${g}</option>`).join('')}</select></div>
        <p class="etichetta">${quandoSuona({mensile:{n:bozza.n, giorno:bozza.g}})}</p>`
        : '<p class="etichetta">Per ripetere ogni mese serve la Mk 44: tocca <b>Aggiorna</b> in Oggi.</p>') : ''}
      ${bozza.tipo === 'una' ? '<p class="etichetta">Suona una volta sola.</p>' : ''}
      <button id="salva">Salva</button> ${bozza.id ? '<button id="annulla" class="chiaro">Annulla</button>' : ''}</div>
    ${sv.prossimaSistema ? `<div class="scheda"><b>Sveglia già nel telefono</b>
      <p class="etichetta">La prossima sveglia dell'app Orologio suona alle
      <b>${due(sv.prossimaSistema.ora)}:${due(sv.prossimaSistema.minuto)}</b> (${GIORNI_F[sv.prossimaSistema.giorno - 1]}).
      Android non fa leggere le altre: copiale una alla volta.</p>
      <button id="copia" class="chiaro">Copia nel modulo</button></div>` : ''}
    <div class="scheda"><b>Suoneria “Trova telefono”</b><p>${esc(sv.suono)}</p>
      <p><button id="suoneria" class="chiaro">Scegli suoneria</button> <button id="file" class="chiaro">Scegli un file</button></p>
      <button id="prova">Prova</button> <button id="ferma" class="chiaro">Ferma</button></div>
    <div class="scheda"><b>Trova telefono, sveglie da importare, dati da altri orologi</b>
      <p class="etichetta">Video del vetro opaco quando l'orologio cerca il telefono,
      ricopia assistita delle sveglie già nel telefono, importazione file
      Huawei/Zepp/Samsung/Garmin/Fitbit.</p>
      <button id="strumenti">Apri Strumenti</button></div>`;

  const su = (sel, f) => c.querySelectorAll(sel).forEach(e => e.onclick = () => f(e));
  const trova = id => sv.lista.find(s => s.id === Number(id));
  $('nome').oninput = e => bozza.nome = e.target.value;
  $('ora').oninput = e => bozza.ora = e.target.value;
  su('[data-tipo]', e => { bozza.tipo = e.dataset.tipo; disegna(); });
  if ($('mn')) { $('mn').onchange = e => { bozza.n = Number(e.target.value); disegna(); };
                 $('mg').onchange = e => { bozza.g = Number(e.target.value); disegna(); }; }
  su('#copia', () => {
    const p = sv.prossimaSistema;
    bozza = {...vuota(), ora:due(p.ora) + ':' + due(p.minuto), g:p.giorno};
    disegna(); $('nome').scrollIntoView();
  });
  su('[data-giorno]', e => {
    const n = Number(e.dataset.giorno);
    bozza.giorni = bozza.giorni.includes(n) ? bozza.giorni.filter(x => x !== n) : [...bozza.giorni, n];
    disegna();
  });
  su('[data-attiva]', e => { const s = trova(e.dataset.attiva); manda({...s, cmd:'salva', attiva:!s.attiva}); });
  su('[data-modifica]', e => {
    const s = trova(e.dataset.modifica);
    bozza = {id:s.id, nome:s.nome, ora:due(s.ora) + ':' + due(s.minuto), tipo:tipoDi(s), giorni:[...s.giorni], n:s.mensile ? s.mensile.n : 1, g:s.mensile ? s.mensile.giorno : 6, attiva:true};
    disegna(); $('nome').scrollIntoView();
  });
  su('[data-elimina]', e => {
    const id = Number(e.dataset.elimina);
    if (daEliminare !== id) { daEliminare = id; disegna(); return; }
    daEliminare = 0; if (bozza.id === id) bozza = null; manda({cmd:'elimina', id});
  });
  su('#salva', () => {
    if (!bozza.ora) return;
    const [ora, minuto] = bozza.ora.split(':').map(Number);
    if (bozza.tipo === 'sett' && !bozza.giorni.length) return;
    if (bozza.tipo === 'mese' && !mensileOk) return;
    const s = {cmd:'salva', id:bozza.id, nome:bozza.nome.trim(), ora, minuto, attiva:true,
      giorni: bozza.tipo === 'sett' ? bozza.giorni : []};
    if (bozza.tipo === 'mese') s.mensile = {n:bozza.n, giorno:bozza.g};
    bozza = null; manda(s);
  });
  su('#annulla', () => { bozza = null; disegna(); });
  for (const cmd of ['suoneria', 'file', 'prova', 'ferma', 'strumenti']) su('#' + cmd, () => manda({cmd}));
}


const STORICI = {
  passi: ['👣 Passi', 'passi', '', '#2dd4bf', v => num(v)],
  battito: ['❤️ Battito medio', 'battito', 'bpm', '#fb7185', v => num(v)],
  sonnoMin: ['🌙 Sonno', 'sonnoMin', '', '#a78bfa', v => ore(Math.round(v))],
  peso: ['⚖️ Peso', 'peso', 'kg', '#38bdf8', v => num(v, 1)],
  tempPelle: ['🌡️ Temperatura pelle', 'tempPelle', '°C', '#fbbf24', v => (dati.tempAssoluta ? '' : (v > 0 ? '+' : '')) + num(v, 2)]
};
function storico(c, k) {
  const [titolo, , unita, colore, fmt] = STORICI[k];
  const tutte = k === 'peso' ? dati.pesi.map(p => ({data: p.data, v: p.valore}))
    : dati.giorni.filter(g => g[k] != null).map(g => ({data: g.data, v: g[k]}));
  const dal = ambito ? new Date(new Date(dati.oggi).getTime() - (ambito - 1) * 864e5).toISOString().slice(0, 10) : '';
  const l = tutte.filter(x => x.data >= dal);
  const scelte = [[30, '30 giorni'], [365, '1 anno'], [0, 'Tutto']];
  const media = l.length ? l.reduce((a, x) => a + x.v, 0) / l.length : 0;
  c.innerHTML = '<p><button id="indietro" class="chiaro piccolo">← Indietro</button> ' +
    scelte.map(([n, t]) => `<button class="piccolo ${ambito === n ? '' : 'chiaro'}" data-ambito="${n}">${t}</button>`).join(' ') + '</p>' +
    (!tutte.length ? `<div class="scheda"><b>${titolo}: nessun dato.</b><p class="etichetta">Health Connect non ha dati di questo tipo. ` +
      'L\'app dell\'orologio (Huawei Salute o Zepp) deve scrivere in Health Connect, oppure importa il file dei dati storici da Strumenti.</p>' +
      '<button id="importa2">Apri Strumenti</button></div>'
    : `<div class="scheda"><div class="etichetta">${titolo}</div><div class="numero">${l.length ? fmt(l[l.length - 1].v) : '—'}${unita ? ' <small>' + unita + '</small>' : ''}</div>` +
      `<div class="etichetta">${l.length} valori nel periodo · media ${fmt(media)}${unita ? ' ' + unita : ''}</div></div>` +
      grafico(titolo + (unita ? ' (' + unita + ')' : ''), l.map(x => x.v), colore) +
      '<div class="scheda">' + l.slice(-200).reverse().map(x =>
        `<div class="riga"><span>${giorno(x.data)}</span><b>${fmt(x.v)}${unita ? ' ' + unita : ''}</b></div>`).join('') +
      (l.length > 200 ? `<p class="etichetta">Ultimi 200 di ${l.length} (il grafico li mostra tutti)</p>` : '') + '</div>');
  $('indietro').onclick = () => history.back();
  c.querySelectorAll('[data-ambito]').forEach(b => b.onclick = () => { ambito = +b.dataset.ambito; disegna(); });
  const i2 = $('importa2'); if (i2) i2.onclick = () => manda({cmd: 'strumenti'});
}

function disegna() {
  const s = schermata();
  $('titolo').textContent = dett() ? STORICI[dett()][0] : {oggi:'Oggi', peso:'Peso', andamento:'Andamento', sveglie:'Sveglie'}[s];
  document.querySelectorAll('nav button').forEach(b => b.classList.toggle('qui', b.dataset.s === s));
  const c = $('contenuto');
  if (!nativa) { c.innerHTML = '<div class="scheda">Apri questa pagina dall’app WatchP sul telefono.</div>'; return; }
  if (s === 'sveglie') { schermataSveglie(c); return; }
  if (!dati) return;
  if (dati.stato === 'assente') { c.innerHTML = '<div class="scheda">Su questo telefono Health Connect manca o va aggiornato.</div>'; return; }
  if (dati.stato === 'errore') { c.innerHTML = `<div class="scheda">Non riesco a leggere i dati: ${esc(dati.dettaglio)}</div>`; return; }
  const permessi = '<p><button id="permessi">Autorizza la lettura</button></p>';
  if (dati.stato === 'permessi') { c.innerHTML = '<div class="scheda">Per mostrare i dati serve il tuo permesso in Health Connect.</div>' + permessi; }
  else {
    const oggi = dati.giorni.find(g => g.data === dati.oggi) || {};
    const pesi = dati.pesi, ultimo = pesi[pesi.length - 1], prima = pesi[pesi.length - 2];
    if (s === 'oggi' && dett()) { storico(c, dett()); }
    else if (s === 'oggi') {
      c.innerHTML = '<div class="griglia">' +
        scheda('Passi', oggi.passi != null ? num(oggi.passi) : '—', '👣', 'i-passi', '', 'passi') +
        scheda('Battito medio', oggi.battito != null ? oggi.battito + ' <small>bpm</small>' : '—', '❤️', 'i-cuore', '', 'battito') +
        scheda(dati.tempAssoluta ? 'Temperatura pelle' : 'Temp. pelle (variazione)', ultimaTemp() != null ? (dati.tempAssoluta ? '' : (ultimaTemp() > 0 ? '+' : '')) + num(ultimaTemp(), 2) + ' <small>°C</small>' : '—', '🌡️', 'i-cuore', '', 'tempPelle') +
        scheda('Sonno', oggi.sonnoMin != null ? ore(oggi.sonnoMin) : '—', '🌙', 'i-sonno', '', 'sonnoMin') +
        scheda('Peso', ultimo ? num(ultimo.valore, 1) + ' <small>kg</small>' : '—', '⚖️', 'i-peso',
          ultimo && prima ? (ultimo.valore <= prima.valore ? '▼ ' : '▲ ') +
            num(Math.abs(ultimo.valore - prima.valore), 1) + ' kg dall\'ultima' : '', 'peso') + '</div>' +
        (sv && sv.orologio ? schedaOrologio(sv.orologio) : '') +
        (dati.mancanti !== false ? permessi : '');
    } else if (s === 'peso') {
      // Misure del corpo (Zepp: bilancia Xiaomi / Health Connect / esportazione importata)
      const serie = k => k === 'grasso' ? (dati.grasso || []) : ((dati.corpo || {})[k] || []);
      const dec = v => Number.isInteger(v) ? 0 : 1;
      const attive = CORPO.filter(([k]) => k === 'grasso' || serie(k).length);
      const perData = {};
      attive.forEach(([k]) => serie(k).forEach(m => { (perData[m.data] = perData[m.data] || {})[k] = m.valore; }));
      const dettaglio = d => attive.map(([k, n, u]) => {
        const v = (perData[d] || {})[k];
        return v == null ? '' : `${n} ${num(v, dec(v))}${u ? ' ' + u : ''}`;
      }).filter(Boolean).join(' · ');
      const cartaCorpo = ([k, n, u]) => {
        const ser = serie(k), u1 = ser[ser.length - 1], u0 = ser[ser.length - 2];
        if (!u1) return scheda(n, '—');
        const d = giorno(u1.data) + (u0 ? ' · ' + (u1.valore > u0.valore ? '+' : '') + num(u1.valore - u0.valore, dec(u1.valore - u0.valore)) : '');
        return scheda(n, num(u1.valore, dec(u1.valore)) + (u ? ` <small>${u}</small>` : ''), '', '', d);
      };
      c.innerHTML = !ultimo ? '<div class="scheda">Nessuna pesata trovata.</div>' :
        '<div class="griglia">' + scheda('Ultima pesata', num(ultimo.valore, 1) + ' <small>kg</small>', '⚖️', 'i-peso') +
        scheda('Differenza', prima ? (ultimo.valore > prima.valore ? '+' : '') + num(ultimo.valore - prima.valore, 1) + ' <small>kg</small>' : '—', '📉', 'i-cuore') +
        attive.map(cartaCorpo).join('') + '</div><br>' + avvisoCorpo(serie) + rapportoHtml(serie, ultimo.valore) + formProfilo() + '<br>' +
        grafico('Storico (kg)', pesi.map(p => p.valore), '#38bdf8') +
        attive.filter(([k]) => serie(k).length > 1).map(([k, n, u], i) =>
          grafico(n + (u ? ' (' + u + ')' : ''), serie(k).map(m => m.valore), COLORI[i % COLORI.length])).join('') +
        '<div class="scheda">' + pesi.slice(-100).reverse().map(p => {
          const det = dettaglio(p.data);
          return `<div class="riga"><span>${giorno(p.data)}</span><b>${num(p.valore, 1)} kg</b></div>` +
            (det ? `<div class="etichetta">${det}</div>` : '');
        }).join('') + (pesi.length > 100 ? `<p class="etichetta">Ultime 100 di ${pesi.length} pesate (il grafico le mostra tutte)</p>` : '') + '</div>';
      const ps = $('pSalva');
      if (ps) ps.onclick = () => {
        const a = parseFloat($('pAltezza').value), n = $('pNascita').value;
        if (!(a >= 100 && a <= 230) || !n) { alert('Scrivi altezza (in cm) e data di nascita'); return; }
        manda({cmd: 'profilo', altezza: a, nascita: n, sesso: $('pSesso').value});
      };
    } else {
      const dal = ambito ? new Date(new Date(dati.oggi).getTime() - (ambito - 1) * 864e5).toISOString().slice(0, 10) : '';
      const giorniAmbito = dati.giorni.filter(g => g.data >= dal);
      const serie = k => giorniAmbito.filter(g => g[k] != null).map(g => g[k]);
      const scelte = [[30, '30 giorni'], [365, '1 anno'], [0, 'Tutto']];
      c.innerHTML = '<p>' + scelte.map(([n, t]) =>
          `<button class="piccolo ${ambito === n ? '' : 'chiaro'}" data-ambito="${n}">${t}</button>`).join('') + '</p>' +
        `<p class="etichetta">${giorniAmbito.length} giorni con dati nel periodo</p>` +
        grafico('👣 Passi', serie('passi'), '#2dd4bf') +
        grafico('❤️ Battito medio (bpm)', serie('battito'), '#fb7185') +
        grafico('🌙 Sonno (minuti)', serie('sonnoMin'), '#a78bfa') +
        grafico('🌡️ Temperatura pelle (°C)', serie('tempPelle'), '#fbbf24') +
        grafico('⚖️ Peso (kg)', dati.pesi.filter(p => p.data >= dal).map(p => p.valore), '#38bdf8');
      c.querySelectorAll('[data-ambito]').forEach(b => b.onclick = () => { ambito = +b.dataset.ambito; disegna(); });
    }
  }
  if (s === 'oggi' && !dett()) {
    c.querySelectorAll('[data-det]').forEach(e => e.onclick = () => { history.pushState(null, '', '#d-' + e.dataset.det); disegna(); window.scrollTo(0, 0); });
    c.insertAdjacentHTML('beforeend', '<p><button id="importa" class="chiaro">Importa dati storici (Zepp, Huawei…)</button></p>');
    c.insertAdjacentHTML('beforeend', riquadroAggiornamento());
    $('importa').onclick = () => manda({cmd:'strumenti'});
  }
  const p = $('permessi');
  if (p) p.onclick = () => nativa.postMessage('permessi');
  const a = $('aggiorna');
  if (a) a.onclick = () => controlla(true);
}

// Indietro: da una sezione si torna a Oggi, da Oggi si esce
const ORDINE = ['oggi', 'peso', 'andamento', 'sveglie'];
function vai(s) {
  const ora = schermata();
  if (s === ora) return;
  if (s === 'oggi') { history.back(); return; }
  history[ora === 'oggi' ? 'pushState' : 'replaceState'](null, '', '#' + s);
  disegna();
}
document.querySelectorAll('nav button').forEach(b => b.onclick = () => vai(b.dataset.s));

// Swipe a sinistra/destra per passare alla scheda dopo/prima
let tocco = null;
addEventListener('touchstart', e => {
  const t = e.touches[0];
  tocco = e.touches.length === 1 && !e.target.closest('input,textarea,select,[type=range]')
    ? {x: t.clientX, y: t.clientY, t: Date.now()} : null;
}, {passive: true});
addEventListener('touchend', e => {
  if (!tocco) return;
  const t = e.changedTouches[0], dx = t.clientX - tocco.x, dy = t.clientY - tocco.y;
  const veloce = Date.now() - tocco.t < 700;
  tocco = null;
  if (!veloce || Math.abs(dx) < 70 || Math.abs(dx) < 1.8 * Math.abs(dy)) return;
  const i = ORDINE.indexOf(schermata()) + (dx < 0 ? 1 : -1);
  if (i >= 0 && i < ORDINE.length) vai(ORDINE[i]);
}, {passive: true});
addEventListener('popstate', disegna);
if (location.hash) history.replaceState(null, '', location.pathname);
const gioc = $('gioc'); if (nativa && gioc) gioc.hidden = false;
const menuo = $('menuo'); if (nativa && menuo) menuo.hidden = false;
const strum = $('strum');
if (nativa && strum) { strum.hidden = false; strum.onclick = () => manda({cmd:'strumenti'}); }
if (nativa) {
  nativa.onmessage = e => {
    const m = JSON.parse(e.data);
    if (m.tipo === 'versione') { installata = m.codice; controlla(false); }
    else if (m.tipo === 'sveglie') { sv = m; if (schermata() === 'sveglie') disegna(); }
    else if (m.tipo === 'scarico') { progresso = m; aggiornaProgresso(); }
    else if (m.tipo === 'aggiorna') { progresso = null; avviso = !m.errore ? '' : m.errore === 'permesso'
      ? 'Prima consenti a WatchP di installare aggiornamenti (ho aperto le impostazioni), poi torna qui e tocca di nuovo Aggiorna.'
      : 'Scaricamento non riuscito: ' + m.errore; disegna(); }
    else { dati = m; if (schermata() !== 'sveglie') disegna(); }
  };
  nativa.postMessage('leggi');
  nativa.postMessage('versione');
  manda({cmd:'sveglie'});
}
if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js');
disegna();
