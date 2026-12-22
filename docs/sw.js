// Prima la rete (così arrivano gli aggiornamenti), senza rete la copia salvata
const C = 'mywatch';
self.addEventListener('install', e => {
  e.waitUntil(caches.open(C).then(c => c.addAll(['./', 'app.js', 'giocatorio.html', 'giochi.html', 'menu.html'])));
  self.skipWaiting();
});
self.addEventListener('fetch', e => {
  if (e.request.method !== 'GET' || !e.request.url.startsWith(self.location.origin)) return;
  e.respondWith(fetch(e.request, {cache:'no-cache'}).then(r => {
    if (r.ok) { const copia = r.clone(); caches.open(C).then(c => c.put(e.request, copia)); }
    return r;
  }).catch(() => caches.match(e.request)));
});
