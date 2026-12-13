const nativa = window.MyWatchNative;
let dati = null;
let installata = null;   // numero Mk dell'APK sul telefono
let nuova = 0;           // numero Mk dell'ultimo APK pubblicato
let avviso = '';
const $ = id => document.getElementById(id);
const esc = t => String(t).replace(/[&<>"]/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
const num = (v, d = 0) => v.toLocaleString('it-IT', {minimumFractionDigits:d, maximumFractionDigits:d});
const giorno = s => s.slice(8) + '/' + s.slice(5, 7) + '/' + s.slice(2, 4);
const schermata = () => ['peso','andamento'].includes(location.hash.slice(1)) ? location.hash.slice(1) : 'oggi';
const scheda = (nome, valore) => `<div class="scheda"><div class="etichetta">${nome}</div><div class="numero">${valore}</div></div>`;
const ore = m => Math.floor(m / 60) + ' h ' + String(m % 60).padStart(2, '0');

function grafico(titolo, punti) {
  if (punti.length < 2) return `<div class="scheda"><div class="etichetta">${titolo}</div>Servono almeno due valori.</div>`;
  const min = Math.min(...punti), max = Math.max(...punti), giu = max - min || 1;
  const linea = punti.map((v, i) => `${(i / (punti.length - 1) * 300).toFixed(1)},${(105 - (v - min) / giu * 90).toFixed(1)}`).join(' ');
  return `<div class="scheda"><div class="etichetta">${titolo} · da ${num(min, max % 1 ? 1 : 0)} a ${num(max, max % 1 ? 1 : 0)}</div>
    <svg viewBox="0 0 300 120" preserveAspectRatio="none"><polyline points="${linea}" fill="none" stroke="#4fd1c5" stroke-width="2" vector-effect="non-scaling-stroke"/></svg></div>`;
}

async function controlla(aMano) {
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
  nativa.postMessage('aggiorna');
  disegna();
}

function riquadroAggiornamento() {
  const pronta = installata !== null && nuova > installata ? `È pronta la <b>Mk ${nuova}</b>. ` : '';
  return `<div>${pronta ? `<p>${pronta}</p>` : ''}<p><button id="aggiorna">Aggiorna</button></p>` +
    (avviso ? `<p class="etichetta">${esc(avviso)}</p>` : '') + '</div>';
}

function disegna() {
  const s = schermata();
  $('titolo').textContent = {oggi:'Oggi', peso:'Peso', andamento:'Andamento'}[s];
  document.querySelectorAll('nav button').forEach(b => b.classList.toggle('qui', b.dataset.s === s));
  const c = $('contenuto');
  if (!nativa) { c.innerHTML = '<div class="scheda">Apri questa pagina dall’app MyWatch sul telefono.</div>'; return; }
  if (!dati) return;
  if (dati.stato === 'assente') { c.innerHTML = '<div class="scheda">Su questo telefono Health Connect manca o va aggiornato.</div>'; return; }
  if (dati.stato === 'errore') { c.innerHTML = `<div class="scheda">Non riesco a leggere i dati: ${esc(dati.dettaglio)}</div>`; return; }
  const permessi = '<p><button id="permessi">Autorizza la lettura</button></p>';
  if (dati.stato === 'permessi') { c.innerHTML = '<div class="scheda">Per mostrare i dati serve il tuo permesso in Health Connect.</div>' + permessi; }
  else {
    const oggi = dati.giorni.find(g => g.data === dati.oggi) || {};
    const pesi = dati.pesi, ultimo = pesi[pesi.length - 1], prima = pesi[pesi.length - 2];
    if (s === 'oggi') {
      c.innerHTML = '<div class="griglia">' +
        scheda('Passi', oggi.passi != null ? num(oggi.passi) : '—') +
        scheda('Battito medio', oggi.battito != null ? oggi.battito + ' bpm' : '—') +
        scheda('Sonno', oggi.sonnoMin != null ? ore(oggi.sonnoMin) : '—') +
        scheda('Peso', ultimo ? num(ultimo.valore, 1) + ' kg' : '—') + '</div>' +
        (dati.mancanti !== false ? permessi : '');
    } else if (s === 'peso') {
      const fat = dati.grasso[dati.grasso.length - 1];
      c.innerHTML = !ultimo ? '<div class="scheda">Nessuna pesata trovata.</div>' :
        '<div class="griglia">' + scheda('Ultima pesata', num(ultimo.valore, 1) + ' kg') +
        scheda('Differenza', prima ? (ultimo.valore > prima.valore ? '+' : '') + num(ultimo.valore - prima.valore, 1) + ' kg' : '—') +
        scheda('Massa grassa', fat ? num(fat.valore, 1) + ' %' : '—') + '</div><br>' +
        grafico('Storico (kg)', pesi.map(p => p.valore)) +
        '<div class="scheda">' + pesi.slice().reverse().map(p => `<div class="riga"><span>${giorno(p.data)}</span><b>${num(p.valore, 1)} kg</b></div>`).join('') + '</div>';
    } else {
      const serie = k => dati.giorni.filter(g => g[k] != null).map(g => g[k]);
      c.innerHTML = '<p class="etichetta">Ultimi 30 giorni, solo i giorni con dati</p>' +
        grafico('Passi', serie('passi')) + grafico('Battito medio (bpm)', serie('battito')) +
        grafico('Sonno (minuti)', serie('sonnoMin'));
    }
  }
  if (s === 'oggi') c.insertAdjacentHTML('beforeend', riquadroAggiornamento());
  const p = $('permessi');
  if (p) p.onclick = () => nativa.postMessage('permessi');
  const a = $('aggiorna');
  if (a) a.onclick = () => controlla(true);
}

// Indietro: da una sezione si torna a Oggi, da Oggi si esce
document.querySelectorAll('nav button').forEach(b => b.onclick = () => {
  const s = b.dataset.s, ora = schermata();
  if (s === ora) return;
  if (s === 'oggi') { history.back(); return; }
  history[ora === 'oggi' ? 'pushState' : 'replaceState'](null, '', '#' + s);
  disegna();
});
addEventListener('popstate', disegna);
if (location.hash) history.replaceState(null, '', location.pathname);
if (nativa) {
  nativa.onmessage = e => {
    const m = JSON.parse(e.data);
    if (m.tipo === 'versione') { installata = m.codice; controlla(false); }
    else if (m.tipo === 'aggiorna') { avviso = m.errore ? 'Scaricamento non riuscito: ' + m.errore : ''; disegna(); }
    else { dati = m; disegna(); }
  };
  nativa.postMessage('leggi');
  nativa.postMessage('versione');
}
if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js');
disegna();
