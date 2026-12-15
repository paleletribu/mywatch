# MyWatch

- `app/` app Android (Health Connect)
- `docs/` schermate, pubblicate con GitHub Pages: si aggiornano senza reinstallare

Nel deposito non va nessun dato sulla salute e nessuna chiave.

## Mk 7 — cosa è stato aggiunto

Schermata nativa **Strumenti** (pulsante in alto a destra nell'app, funziona
anche con la pagina web non aggiornata):

1. **Trova telefono col video** (`TrovaTelefono.kt`, `TrovaTelefonoActivity.kt`,
   video in `res/raw/trova_telefono.mp4`): un `NotificationListenerService`
   intercetta le notifiche con parole chiave ("trova telefono", "find my
   phone", ecc.), sveglia lo schermo anche da bloccato e riproduce il video
   del vetro opaco a tutto schermo in loop, volume alto ripristinato dopo,
   vibrazione, pulsante "Trovato! Ferma". In Strumenti: spiegazione del
   permesso, pulsante per le impostazioni di accesso alle notifiche,
   pulsante di prova video, ultimo evento rilevato.
2. **Sveglie già nel telefono** (`Sveglie.prossimaSistema`, `Sveglie.importa`):
   mostra la prossima sveglia di sistema (`AlarmManager.nextAlarmClock`) e
   permette di ricopiare una volta sola le altre (ora, giorni, etichetta),
   che poi MyWatch salva e programma come le sue.
3. **Importatori file** (`Importatori.kt`): selettore CSV/JSON/ZIP, parser
   per export comuni di Huawei Health, Zepp, Samsung Health, Garmin e
   Fitbit; riconosce data, passi, battito, sonno, peso, massa grassa,
   distanza, calorie; anteprima con conteggi per tipo, archivio locale
   (`files/importazioni/archivio.json`) con deduplica, originale conservato.

## Limiti reali

- Il pulsante "trova telefono" dell'orologio è una funzione di sistema
  senza aggancio pubblico: MyWatch parte solo se sul telefono compare una
  notifica con le parole chiave. Da verificare sul campo (in Strumenti si
  vede l'ultimo evento rilevato). Il permesso di accesso alle notifiche va
  concesso a mano nelle impostazioni di Android.
- Android non consente di leggere tutte le sveglie dell'app Orologio: solo
  la prossima attiva. Le altre vanno ricopiate una volta (importazione
  assistita). Le sveglie dell'orologio stesso non sono modificabili da qui.
- Gli importatori leggono i formati CSV/JSON comuni degli export: se un
  export ha colonne diverse, il file viene archiviato e segnalato come non
  riconosciuto, senza inventare dati. I dati importati restano nell'archivio
  locale dell'app; non vengono scritti in Health Connect.
- La bilancia si vede solo se la sua app (es. Zepp) condivide peso/massa
  grassa con Health Connect, oppure esportando il file e importandolo qui.
- Nota versione: il sorgente ricevuto era già Mk 6 (versionCode 6), quindi
  questa è Mk 7 per non andare indietro rispetto a quanto già pubblicato.

## Build di prova (Mk 7)

`MyWatch-Mk7-debug.apk` è stato compilato a mano (kotlinc + aapt2 + d8,
firma debug) perché in quell'ambiente Gradle non partiva. È firmato con
chiave debug: **non si installa sopra** la versione firmata con la chiave
vera. La release va compilata dal workflow GitHub (`assembleRelease`),
che usa il segreto `CHIAVE_FIRMA` come prima.
