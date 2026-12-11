# Architettura v1 — Energy Monitor / AlpEnergia Servizi S.p.A.

|                |                                                                                                         |
| -------------- | ------------------------------------------------------------------------------------------------------- |
| **Team**       | TEnergy: Alessandro Passerini, Riccardo Mascotto, Giacomo Grattarola, Emanuele Rossi, Sebastiano Dalpez |
| **Cliente**    | AlpEnergia Servizi S.p.A.                                                                               |
| **Data**       | 30/09/2026                                                                                              |
| **Versione**   | v1 — provvisoria per definizione, la confronterete con la v2 a dicembre                                 |
| **Aggiornato** | 01/12/2026 — aggiunti i [confini di fiducia](#confini-di-fiducia) (lezione 10)                          |

_Architettura logica v1 e decisioni tecnologiche del prototipo. Il brief non
impone linguaggio, framework o database: le tecnologie qui indicate sono scelte
del team, motivate in base alle esigenze del progetto. Le rotte e i dettagli
non specificati dal cliente sono proposte da validare, non requisiti già
concordati._

## Motivazione delle scelte tecnologiche

### Backend: Java 21 e Spring Boot

Spring Boot è stato scelto per esporre le API REST e organizzare il backend in
componenti con responsabilità separate. Il suo ecosistema integra dependency
injection, web MVC e Spring Data JPA; questo permette di mantenere controller,
logica applicativa e persistenza distinti e di ridurre il codice necessario
per collegarli. JPA/Hibernate mappa le entità del dominio sul database e, con
`spring.jpa.hibernate.ddl-auto=update` nell'ambiente locale, crea o aggiorna
le tabelle all'avvio. Java 21 fornisce una piattaforma tipizzata e supportata
dallo stack scelto.

### Database: PostgreSQL 17

PostgreSQL è stato scelto perché il dominio è relazionale: misure, dispositivi
e grandezze richiedono chiavi esterne, vincoli e transazioni per conservare
relazioni coerenti. Supporta inoltre query sullo storico per dispositivo e
intervallo temporale, necessarie per le future funzioni di consultazione e
dashboard. È un database open source consolidato, disponibile nel progetto
tramite Docker Compose. Sia l'applicazione sia i test di integrazione usano
PostgreSQL. I test avviano un PostgreSQL usa e getta con Testcontainers, così
verificano lo stesso database usato in esercizio. Gli unit test non usano
nessun database.

Queste scelte sono adeguate al prototipo e non derivano da un vincolo del
cliente. La configurazione Hibernate `update` è pensata per lo sviluppo: prima
di un uso di produzione le modifiche di schema andrebbero gestite con
migrazioni versionate.

### Frontend: TypeScript con Angular 22, PrimeNG e TailwindCSS

**Typescript (Angular)** è stato scelto per la parte front-end dell'applicativo principalmente per la sua forte tipizzazione dei dati, elemento che garantisce una maggiore robustezza e sicurezza del codice e che caratterizza anche il linguaggio scelto per il back-end.
Inoltre, sia Angular che Java SpringBoot condividono concetti molto simili come l'Iniezione delle Dipendenze (DI), la divisione in Servizi, Moduli/Componenti, e i Decoratori/Annotazioni . I modelli DTO (Data Transfer Object) di Spring Boot sono traducibili in interfacce/classi TypeScript su Angular, questo riduce drasticamente i bug in fase di runtime relativi alle strutture dati scambiate via API REST.

**PrimeNG**: È la libreria di componenti UI più completa per Angular, offrendo vari elementi già pronti all'uso come tabelle dati ricche di funzionalità, form complessi e componenti di navigazione.

**TailWindCSS**: Sostituendo la struttura del CSS tradizionale e dando la possibilità di manipolare lo stile degli elementi grafici direttamente nei tag HTML, permette di velocizzare e semplificare la creazione dello stile ed il posizionamento dei componenti.

**Vocabolario**: _dispositivo_ è l'elemento registrato, associato a un edificio
e identificato dai payload con `deviceId`. Il generatore simulato è solo la
sorgente di dati usata nella prima versione; non è un'entità distinta del
modello. Le rotte in questo documento sono la proposta REST dell'architettura
v1, non quelle già implementate dall'API v0.1 (vedi [API.md](./API.md)).
Questo allineamento terminologico non cambia componenti o rotte della proposta
v1: chiarisce che il dispositivo è l'entità di dominio e il generatore
simulato è solo una sorgente di misure.

## Componenti

| Componente                         | Risponde di                                                                                                                                  | Non risponde di                                                             |
| ---------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------- |
| Adattatori dei dispositivi         | Generano o ricevono dati e li inviano nel formato concordato; ogni sorgente ha configurazione e stato propri.                                | Persistenza centrale, visualizzazione e autorizzazioni utente.              |
| Ingestion API                      | Autentica la sorgente e valida la **forma** del payload (campi, tipi, riferimenti), poi consegna le misure.                                  | Normalizzazione semantica, dashboard, aggregazioni e configurazione soglie. |
| Normalizzazione misure             | Uniforma formati e unità e rende le misure coerenti e confrontabili.                                                                         | Decidere superamenti di soglia e presentazione all'utente.                  |
| Motore regole e anomalie           | Valuta le soglie attive e crea gli eventi di anomalia.                                                                                       | Rendering UI e modifica dei dati originali.                                 |
| Aggregazione e indicatori          | Calcola gli indicatori aggregati per edificio o gruppo richiesti dalla dashboard.                                                            | Acquisizione, regole di soglia e layout della dashboard.                    |
| Persistenza                        | Conserva misure, anagrafiche, soglie, anomalie, audit e stato dei dispositivi.                                                               | Generazione dati o presentazione all'utente.                                |
| API applicativa                    | Applica autenticazione/autorizzazione ed espone consultazione (misure, aggregati, anomalie) e configurazione protetta (soglie, anagrafiche). | Acquisizione diretta dai dispositivi e layout della dashboard.              |
| Interfaccia web                    | Presenta dashboard, filtri, storico, anomalie e funzioni consentite al ruolo.                                                                | Regole di business affidabili o accesso diretto al database.                |
| Gestione identità e autorizzazioni | Verifica identità e ruolo, limita le operazioni consentite e gestisce utenti e ruoli.                                                        | Elaborazione delle misure.                                                  |
| Stato e logging                    | Registra esiti di ricezione/elaborazione e distingue salute applicativa e raggiungibilità delle sorgenti.                                    | Sostituire il monitoraggio infrastrutturale dell'ambiente di deployment.    |
| Servizio AI (opzionale)            | Produce una breve spiegazione usando dati derivati pertinenti, se abilitato.                                                                 | Modificare misure, soglie o eventi e prendere decisioni automatiche.        |

Il servizio AI ora esiste come componente opzionale: `GET /api/anomalies/{id}/explanation`
produce sempre una spiegazione a regole e, solo se è configurata `ANTHROPIC_API_KEY`, chiede al
fornitore esterno un testo basato su dati derivati; per qualsiasi errore o timeout torna alla
spiegazione a regole, quindi se l'AI si ferma dashboard, soglie e anomalie continuano a funzionare.

## Diagramma

Le frecce indicano il flusso dei dati o la dipendenza; le tratteggiate
indicano la funzionalità AI, opzionale e con fallback a regole.

```mermaid
flowchart LR
  Users[Operatore / responsabile / amministratore] -->|HTTPS| Web[Interfaccia web]
  Web -->|API JSON| AppAPI[API applicativa]
  AppAPI <-->|verifica identita e ruolo| IAM[Gestione identita e autorizzazioni]
  AppAPI -->|letture e configurazioni| DB[(Persistenza)]
  Sim[Generatore di misure simulate] -->|API JSON, deviceId| Ingest[Ingestion API]
  Ingest -->|misure validate| Normalize[Normalizzazione misure]
  Normalize -->|misure coerenti| Rules[Regole e anomalie]
  Rules -->|misure ed eventi| DB
  DB -->|dati per edificio o gruppo| Aggregate[Aggregazione e indicatori]
  Aggregate -->|indicatori| AppAPI
  Rules -.->|dati derivati pertinenti| AI[Servizio AI opzionale, fallback a regole]
  AI -.->|spiegazione testuale| AppAPI
  Ingest -->|log e stato sorgente| Ops[Stato e logging]
  Normalize -->|esiti elaborazione| Ops
  Rules -->|esiti elaborazione| Ops
```

Il generatore di misure simulate è separato dal nucleo applicativo e può essere
sostituito da un adattatore di telelettura. L'indisponibilità temporanea di una sorgente non
deve impedire la consultazione delle misure già registrate. Le sorgenti hanno
configurazione e stato distinti. L'uso di code o broker non è deciso: dipende
da frequenze e volumi, ancora da chiarire.

Il generatore è implementato nella cartella [`simulator/`](../simulator/README.md): uno script
Node.js senza dipendenze che legge i dispositivi da un file JSON esterno, li registra con
`POST /api/simulators` se mancano e invia le misure con `POST /api/measurements`, un ciclo
indipendente per dispositivo. Usa solo le API REST, come farebbe un adattatore reale; un
dispositivo marcato `offline` simula una sorgente non raggiungibile.

### Interfaccia dati proposta

Il payload JSON proposto include timestamp e unità. Le rotte seguenti sono
una proposta REST v1, non definite dal cliente. Autenticazione delle sorgenti,
gestione di duplicati e dati fuori ordine, paginazione e frequenza di invio
sono decisioni ancora aperte.

| Metodo e rotta                                                       | Scopo                                                                                       | Accesso proposto                                     |
| -------------------------------------------------------------------- | ------------------------------------------------------------------------------------------- | ---------------------------------------------------- |
| `POST /api/v1/measurements`                                          | Acquisisce un batch di misure per un dispositivo.                                           | Sorgente; autenticazione da definire.                |
| `GET /api/v1/measurements?buildingId=&deviceId=&quantity=&from=&to=` | Consulta lo storico filtrabile per edificio, dispositivo, grandezza e periodo.              | Utenti autorizzati.                                  |
| `GET /api/v1/devices/{deviceId}/measurements/latest`                 | Restituisce le misure più recenti del dispositivo.                                          | Utenti autorizzati.                                  |
| `GET /api/v1/dashboard?buildingId=&groupId=&from=&to=`               | Restituisce indicatori aggregati per edificio o gruppo di dispositivi.                      | Responsabile; accesso degli altri ruoli da definire. |
| `POST /api/v1/buildings`                                             | Registra un edificio.                                                                       | Amministratore.                                      |
| `POST /api/v1/devices`                                               | Registra un dispositivo e lo associa a un edificio.                                         | Amministratore.                                      |
| `GET /api/v1/devices`                                                | Elenca i dispositivi registrati.                                                            | Utenti autorizzati.                                  |
| `GET /api/v1/anomalies?buildingId=&deviceId=&status=`                | Consulta le anomalie filtrate.                                                              | Utenti autorizzati.                                  |
| `POST /api/v1/anomalies/{anomalyId}/acknowledgement`                 | Registra la presa visione dell'utente autenticato.                                          | Utenti autorizzati.                                  |
| `PUT /api/v1/thresholds/{thresholdId}`                               | Crea o aggiorna una soglia e registra l'audit.                                              | Responsabile o amministratore.                       |
| `GET /api/v1/health`                                                 | Restituisce lo stato dei componenti applicativi, distinguendolo dallo stato delle sorgenti. | Accesso operativo da definire; non espone segreti.   |

Nota: nel backend attuale lo stato della piattaforma è già esposto da
`GET /actuator/health` (Spring Boot Actuator, vedi [API.md](./API.md)), non da
`/api/v1/health`; lo stato delle singole sorgenti è restituito da
`GET /api/simulators`.

Le risposte di acquisizione distinguono richiesta accettata e input non
valido; gli errori non devono essere presentati come misure persistite.
L'API di consultazione restituisce timestamp e unità insieme ai valori.

```json
{
    "deviceId": 1,
    "measuredAt": "2026-09-30T10:15:00Z",
    "measurements": [
        { "quantity": "energy_consumption", "value": 12.4, "unit": "kWh" },
        { "quantity": "power", "value": 3.2, "unit": "kW" },
        { "quantity": "temperature", "value": 21.8, "unit": "Cel" },
        { "quantity": "humidity", "value": 58, "unit": "%" }
    ]
}
```

L'associazione tra dispositivo ed edificio è gestita nell'anagrafica; il
payload non la ripete. Tipi e unità sono esemplificativi e vanno consolidati
nel contratto API. Nel contratto v1 il campo `quantity` rappresenta la
**grandezza** del modello dati. È stato preferito a `type` per usare lo stesso
termine già esposto dall'API v0.1 e non introdurre un sinonimo per lo stesso
concetto.

La proposta v1 mantiene le route raggruppate sotto `/api/v1` e aggiunge le
funzioni previste per edifici, consultazione e anomalie; non cambia il flusso
dei componenti. Rispetto alla v0.1, la registrazione passa da
`/api/simulators` a `/api/v1/devices`, `simulatorId` diventa `deviceId` e
l'ingestion v1 prevede un batch di misure. La motivazione è allineare il
contratto al modello di dominio (dispositivo e grandezza) e rendere esplicita
la versione dell'API, mantenendo la v0.1 esistente fino alla migrazione del
client.

## Dipendenze

| Componente                 | Dipende da                                                     | Se si ferma                                                                                                             |
| -------------------------- | -------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------- |
| Adattatori dei dispositivi | Configurazione e Ingestion API                                 | La sorgente risulta non aggiornata; altre sorgenti e consultazione proseguono.                                          |
| Ingestion API              | Autenticazione macchina, validazione, persistenza/elaborazione | La sorgente riceve un errore registrabile; le API di consultazione servono i dati salvati.                              |
| Elaborazione e regole      | Misure validate e regole persistite                            | Le anomalie possono essere ritardate; l'esito resta visibile. Il recupero va definito.                                  |
| API di consultazione       | Persistenza e gestione identità                                | Dashboard non disponibile; acquisizione resta indipendente dall'interfaccia.                                            |
| Interfaccia web            | API di consultazione                                           | L'utente non vede aggiornamenti; acquisizione e persistenza restano indipendenti.                                       |
| Persistenza                | Servizio database scelto                                       | Letture/scritture possono fallire; il sistema segnala stato degradato e non dichiara salvata una misura non persistita. |
| Servizio AI                | Configurazione e fornitore AI, se esterno                      | La spiegazione non è disponibile; dashboard, soglie e anomalie continuano.                                              |
| Stato e logging            | Raccolta log e controlli salute                                | Si perde visibilità diagnostica; la distinzione tra sorgente e piattaforma resta requisito.                             |

## Confini di fiducia

Mappa della v0.1 **così come è pubblicata oggi** (Ingress su Kubernetes di
Docker Desktop, PostgreSQL in Docker Compose sull'host), non della proposta v1.
Ogni freccia che attraversa un confine porta traffico non fidato: lì va
autenticato, autorizzato e validato. Le criticità citate sono in
[security-review.md](security-review.md).

```mermaid
flowchart LR
  subgraph EXT["Fuori dal perimetro · NON FIDATO"]
    User[Browser utente]
    Sim[Generatore / dispositivi]
  end
  subgraph K8S["Cluster Kubernetes · perimetro applicativo"]
    Ingress["Ingress NGINX<br/>TLS · routing per path"]
    FE[Frontend Angular / Nginx]
    BE["Backend Spring Boot<br/>validazione · log"]
  end
  subgraph HOST["Host · Docker Compose"]
    DB[(PostgreSQL)]
  end
  Deps["Librerie terze parti<br/>npm · Maven"]

  User -->|"① HTTPS energymonitor.local"| Ingress
  Sim -->|"② POST /api/measurements"| Ingress
  Ingress -->|/| FE
  Ingress -->|/api| BE
  BE -->|"③ JDBC, credenziali dal Secret"| DB
  Deps -.->|"④ codice non nostro, gira con i nostri permessi"| BE
  Deps -.-> FE
```

| #   | Ingresso                                                       | Chi entra                                     | Controlli presenti                                                                                                            | Mancante (vedi security review)                                                                                           |
| --- | -------------------------------------------------------------- | --------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------- |
| ①   | Ingress `https://energymonitor.local` (`/` e `/api`)           | chiunque raggiunga l'host                     | TLS terminato dall'Ingress; validazione lato server su tutti i body (`@Valid`, `422`/`400` con campo e motivo)                | autenticazione e ruoli (C1, C2): ogni endpoint `/api` è pubblico                                                          |
| ②   | `POST /api/measurements` dai dispositivi                       | qualsiasi client che conosca un `simulatorId` | dispositivo deve essere registrato (`422` altrimenti); esito registrato sulla sorgente e nei log, senza corpo della richiesta | autenticazione della sorgente (token per dispositivo)                                                                     |
| ③   | Backend → PostgreSQL                                           | solo il backend                               | credenziali da Secret/`config/*.env`, mai nel repository                                                                      | utente DB con soli privilegi necessari: oggi il backend usa `POSTGRES_USER`, che l'immagine ufficiale crea come superuser |
| ④   | Dipendenze npm e Gradle                                        | codice di terze parti                         | lockfile npm, `npm audit`; controllo OWASP del backend in CI                                                                  | aggiornamenti regolari pianificati                                                                                        |
| ⑤   | Backend → servizio AI esterno (Anthropic), solo se configurato | solo il backend, su richiesta dell'operatore  | dati derivati soltanto (nessun IP/MAC), timeout 10 s senza nuovi tentativi, fallback alla spiegazione a regole                | accordo sul trattamento dati col fornitore da confermare col cliente (domanda 9)                                          |

Confini da ricordare quando l'architettura cambia:

- **Browser → Ingress**: tutto ciò che arriva dal frontend è non fidato. I
  controlli nel form Angular servono all'usabilità, non alla sicurezza.
- **Dispositivi → Ingress**: oggi i dispositivi passano dallo stesso ingresso
  degli utenti. Quando arriverà l'autenticazione, servirà una credenziale
  diversa per macchine e per persone.
- **Cluster → host**: il database è fuori dal cluster, raggiunto via
  `host.docker.internal:5433`. La porta 5433 è pubblicata anche sulla rete
  dell'host, quindi resta un ingresso protetto solo dalla password.
- **Servizio AI (futuro)**: un fornitore esterno sarebbe un nuovo confine. Gli
  si devono mandare solo dati derivati, mai credenziali o dati personali.

## Fuori dal perimetro

- Sensori e dispositivi fisici: non richiesti per la prima versione.
- Integrazione con sistemi reali di telelettura: futura, non necessaria per la demo.
- Scelta e gestione dell'infrastruttura di produzione: non specificata dal brief.
- Decisioni automatiche basate sulla spiegazione AI: escluse.
