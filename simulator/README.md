# Simulatore di dispositivi

Componente software che sostituisce i sensori reali finché non sono disponibili. Simula più
dispositivi (contatori e sensori ambientali) che inviano misure al backend EnergyMonitor
**solo tramite le API REST**, come farebbe un dispositivo vero: non accede al database e non
dipende dal codice del backend.

| Cosa fa                     | Come                                                                                   |
| --------------------------- | -------------------------------------------------------------------------------------- |
| Registra i dispositivi      | cerca il MAC in `GET /api/simulators`, se manca lo registra con `POST /api/simulators` |
| Invia misure in tempo reale | un ciclo indipendente per dispositivo, una misura per grandezza ogni `intervalSeconds` |
| Genera dati per i trend     | con `--history N` invia prima lo storico degli ultimi N giorni                         |
| Simula una sorgente spenta  | i dispositivi con `"offline": true` non inviano misure in tempo reale                  |

I valori seguono un andamento giornaliero (sinusoide sull'ora del giorno, con picco nelle ore
lavorative per consumi e potenza, nel primo pomeriggio per la temperatura e all'alba per
l'umidità) più un piccolo rumore casuale. Restano sempre tra `min` e `max` e hanno 2 decimali.

## Requisiti

- **Node.js 20 o successivo** (usa `fetch` globale e il test runner integrato `node:test`).
- Nessuna dipendenza da installare: non serve `npm install`.
- Il backend EnergyMonitor avviato e raggiungibile.

## File

| File                   | Contenuto                                                              |
| ---------------------- | ---------------------------------------------------------------------- |
| `simulator.js`         | programma principale (riga di comando, chiamate HTTP, cicli di invio)  |
| `values.js`            | funzioni pure per generare valori, misure e istanti dello storico      |
| `helpers.js`           | funzioni pure per opzioni, controllo della configurazione, MAC, header |
| `devices.example.json` | configurazione d'esempio, versionata                                   |
| `devices.json`         | la tua copia locale della configurazione, **ignorata da Git**          |
| `*.test.js`            | test con `node:test`                                                   |

## Configurazione

Le configurazioni dei dispositivi sono **esterne al codice**, in un file JSON. Crea la copia
locale partendo dall'esempio.

Windows (PowerShell):

```powershell
cd simulator
Copy-Item devices.example.json devices.json
```

macOS e Linux:

```bash
cd simulator
cp devices.example.json devices.json
```

| Campo                | Significato                                                  | Esempio                 |
| -------------------- | ------------------------------------------------------------ | ----------------------- |
| `apiUrl`             | indirizzo base del backend                                   | `http://localhost:8080` |
| `intervalSeconds`    | secondi tra un invio e il successivo, per ogni dispositivo   | `10`                    |
| `historyStepMinutes` | distanza in minuti tra due punti dello storico (`--history`) | `60`                    |
| `devices`            | elenco dei dispositivi simulati                              |                         |

Ogni dispositivo:

| Campo        | Significato                                                       | Esempio                   |
| ------------ | ----------------------------------------------------------------- | ------------------------- |
| `name`       | nome usato solo nei log                                           | `"Contatore laboratorio"` |
| `ipAddress`  | IPv4 univoco con cui il dispositivo viene registrato              | `"192.168.10.12"`         |
| `macAddress` | MAC univoco; è la chiave per ritrovare il dispositivo registrato  | `"02:00:00:00:10:12"`     |
| `offline`    | `true` per simulare una sorgente non raggiungibile                | `false`                   |
| `quantities` | grandezze misurate, ciascuna con `quantity`, `unit`, `min`, `max` | vedi sotto                |

Grandezze usate nell'esempio:

| `quantity`           | `unit` | Significato          |
| -------------------- | ------ | -------------------- |
| `energy_consumption` | `kWh`  | energia consumata    |
| `power`              | `kW`   | potenza istantanea   |
| `temperature`        | `Cel`  | temperatura ambiente |
| `humidity`           | `%`    | umidità relativa     |

All'avvio il file viene controllato: se manca un campo o `min` non è minore di `max` il
simulatore si ferma con l'elenco degli errori.

## Avvio

### DEV (backend in locale)

Avvia il backend come descritto in [backend/README.md](../backend/README.md) (`bootRun`, porta
`8080`), poi in un altro terminale.

Windows (PowerShell):

```powershell
cd simulator
Copy-Item devices.example.json devices.json   # solo la prima volta
node simulator.js --history 7                 # storico di una settimana, poi invio continuo
```

macOS e Linux:

```bash
cd simulator
cp devices.example.json devices.json   # solo la prima volta
node simulator.js --history 7          # storico di una settimana, poi invio continuo
```

In `devices.json` lascia `"apiUrl": "http://localhost:8080"`.

### TEST (Kubernetes via Ingress)

In `devices.json` imposta `"apiUrl": "https://energymonitor.local:8443"`. L'Ingress di
laboratorio usa un **certificato self-signed**, che Node.js rifiuta. Solo in laboratorio, e solo
nel terminale in cui lanci il simulatore, disattiva il controllo del certificato.

Windows (PowerShell):

```powershell
cd simulator
$env:NODE_TLS_REJECT_UNAUTHORIZED = "0"
node simulator.js --history 7
```

macOS e Linux (la variabile vale solo per questo comando):

```bash
cd simulator
NODE_TLS_REJECT_UNAUTHORIZED=0 node simulator.js --history 7
```

> Questa impostazione serve **solo per il certificato di prova**: Node.js stampa un avviso, è
> normale. Non usarla mai verso un server con un certificato reale. In PowerShell vale per tutta
> la sessione corrente; per ripristinare il controllo:
> `Remove-Item Env:NODE_TLS_REJECT_UNAUTHORIZED`.

## Opzioni

```text
node simulator.js [--config <file>] [--history <giorni>] [--once]
```

| Opzione              | Default         | Effetto                                                                      |
| -------------------- | --------------- | ---------------------------------------------------------------------------- |
| `--config <file>`    | `devices.json`  | file di configurazione da usare                                              |
| `--history <giorni>` | nessuno storico | prima invia lo storico degli ultimi N giorni, poi stampa il riepilogo        |
| `--once`             | disattivo       | non avvia l'invio periodico (utile con `--history` per caricare solo i dati) |

Esempi (stessi comandi su tutti i sistemi):

```
node simulator.js                                  # solo invio in tempo reale
node simulator.js --history 30 --once              # carica un mese di dati e termina
node simulator.js --config lab.json --history 7    # altra configurazione
npm start                                          # equivale a: node simulator.js
```

Con `historyStepMinutes: 60` e 4 grandezze, ogni giorno di storico sono 96 misure per
dispositivo: con 4 dispositivi e `--history 7` circa 2.700 misure, sufficienti per mostrare
ricerche e trend. Premi **Ctrl+C** per fermare il simulatore.

## Simulare una sorgente spenta

Imposta `"offline": true` su un dispositivo (nell'esempio è il "Contatore palestra"). Il
dispositivo:

- viene comunque registrato e, con `--history`, invia lo storico: sono i dati raccolti prima
  che la sorgente si spegnesse;
- non invia misure in tempo reale, quindi il suo `lastContactAt` in `GET /api/simulators`
  smette di aggiornarsi.

Così si verifica che l'indisponibilità di una sorgente non impedisce di consultare i dati già
raccolti e non blocca gli altri dispositivi. Anche un errore su un dispositivo durante l'invio
(es. misura rifiutata) viene solo scritto nel log: gli altri cicli continuano.

## Autenticazione: `SIMULATOR_TOKEN`

Quando il backend richiederà l'autenticazione per la gestione dei dispositivi, imposta un token.

Windows (PowerShell):

```powershell
$env:SIMULATOR_TOKEN = "<token>"
node simulator.js
```

macOS e Linux:

```bash
export SIMULATOR_TOKEN="<token>"
node simulator.js
```

Il token viene inviato come `Authorization: Bearer <token>` **solo** su `GET` e
`POST /api/simulators`. L'invio delle misure (`POST /api/measurements`) resta pubblico. Non
scrivere il token in `devices.json`.

## Log

Ogni riga riporta ora, dispositivo, grandezza, valore ed esito HTTP:

```text
[10:15:02] Contatore laboratorio: registrato con id 2
[10:15:02] Contatore palestra (spento): offline, non invia misure (sorgente non raggiungibile)
[10:15:02] Contatore laboratorio | power = 43.11 kW → HTTP 201 accettata
[10:15:12] Contatore laboratorio | power = 45.14 kW → errore: backend non raggiungibile (ECONNREFUSED)
```

Se il backend non risponde all'avvio, il simulatore termina con un messaggio chiaro e codice di
uscita 1. Se il backend si ferma mentre il simulatore è attivo, gli invii falliti vengono scritti
nel log e il simulatore riprende da solo quando il backend torna disponibile.

## Test

Stessi comandi su tutti i sistemi:

```
cd simulator
node --test        # oppure: npm test
```

I test (`values.test.js`, `helpers.test.js`) non richiedono il backend: verificano che i valori
restino tra `min` e `max`, l'andamento giornaliero, l'arrotondamento, gli istanti dello storico,
il confronto dei MAC, le opzioni da riga di comando e il controllo della configurazione.
