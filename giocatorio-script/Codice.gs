// Punti di Giocatorio condivisi: da incollare in Apps Script (foglio Google "Giocatorio punti").
// 1) Cambia CHIAVE con un codice tuo (serve solo per scrivere i punti; leggerli è libero).
// 2) Distribuisci > Nuova distribuzione > App web > Esegui come: Me > Chi ha accesso: Chiunque.
const CHIAVE = 'CAMBIA-QUESTO-CODICE';
const NOME_FOGLIO = 'Punti';

function foglio_() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  let f = ss.getSheetByName(NOME_FOGLIO);
  if (!f) { f = ss.insertSheet(NOME_FOGLIO); f.appendRow(['ts', 'gioco', 'Gialla', 'Blu', 'Rossa', 'Verde', 'da', 'gruppo']); }
  return f;
}
function risposta_(o) {
  return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON);
}
function doGet(e) {
  const v = foglio_().getDataRange().getValues(); v.shift();
  const punti = v.filter(r => r[0] !== '').map(r => ({
    ts: Number(r[0]), game: String(r[1]),
    points: { Gialla: Number(r[2]) || 0, Blu: Number(r[3]) || 0, Rossa: Number(r[4]) || 0, Verde: Number(r[5]) || 0 },
    da: String(r[6] || ''),
    gruppo: String(r[7] || '')
  }));
  return risposta_({ ok: true, punti: punti });
}
function doPost(e) {
  let d;
  try { d = JSON.parse(e.postData.contents); } catch (x) { return risposta_({ ok: false, errore: 'dati' }); }
  if (CHIAVE === 'CAMBIA-QUESTO-CODICE' || d.chiave !== CHIAVE) return risposta_({ ok: false, errore: 'codice' });
  const lock = LockService.getScriptLock(); lock.waitLock(20000);
  try {
    const f = foglio_();
    const dati = f.getDataRange().getValues();
    const trova = ts => { for (let i = 1; i < dati.length; i++) if (Number(dati[i][0]) === Number(ts)) return i + 1; return 0; };
    if (d.azione === 'aggiungi') {
      const p = d.punto;
      if (!trova(p.ts)) f.appendRow([Number(p.ts), p.game, p.points.Gialla || 0, p.points.Blu || 0, p.points.Rossa || 0, p.points.Verde || 0, p.da || '', p.gruppo || '']);
      if (!f.getRange(1, 8).getValue()) f.getRange(1, 8).setValue('gruppo');
      return risposta_({ ok: true });
    }
    if (d.azione === 'elimina') { const r = trova(d.ts); if (r) f.deleteRow(r); return risposta_({ ok: true }); }
    if (d.azione === 'azzera') { if (f.getLastRow() > 1) f.deleteRows(2, f.getLastRow() - 1); return risposta_({ ok: true }); }
    return risposta_({ ok: false, errore: 'azione' });
  } finally { lock.releaseLock(); }
}
