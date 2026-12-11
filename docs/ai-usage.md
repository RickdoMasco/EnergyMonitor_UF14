# Uso dell'AI nel progetto

|              |                                                                                                           |
| ------------ | --------------------------------------------------------------------------------------------------------- |
| **Progetto** | _EnergyMonitor_UF14_                                                                                      |
| **Cliente**  | _AlpEnergia Servizi S.p.A._                                                                               |
| **Team**     | _TEnergy: Riccardo Mascotto, Alessandro Passerini, Giacomo Grattarola, Emanuele Rossi, Sebastiano Dalpez_ |
| **Data**     | _04/11/2026_                                                                                              |
| **Versione** | _v1 — dashboard frontend e testing ad hoc_                                                                |

Questo file registra gli usi significativi dell'AI che hanno prodotto codice,
test o decisioni entrati nel progetto. Per ogni caso sono riportati il
risultato ottenuto, la verifica eseguita e l'esito della revisione.

## Casi registrati

### Caso 0 — Confronto dell'architettura v1 con una proposta dell'AI (lezione 1)

- **Quando**: 01/12/2026. Fatto in ritardo rispetto alla lezione 1 ma, come
  chiede la lezione, **dopo** aver prodotto la nostra
  [architettura v1](architecture-v1.md).

- **Chiesto**: a un assistente AI (Claude), in una sessione separata che non
  aveva accesso al repository, abbiamo dato solo il testo della richiesta del
  cliente e il contesto "team di 5 studenti, circa 3 mesi". Abbiamo chiesto
  un'architettura logica: componenti con responsabilità e non-responsabilità,
  diagramma, tecnologie, dipendenze, rischi e domande al cliente.

- **Ottenuto**: 9 componenti (simulatore, Ingestion API, broker di messaggi,
  processor delle soglie, database, API di consultazione con RBAC, SPA, servizio
  AI, monitoraggio). Stack proposto: Spring Boot, PostgreSQL + TimescaleDB,
  RabbitMQ, React/Vue, Keycloak, Docker Compose.

- **Cosa ha aggiunto che ci era sfuggito**:
    - tre stati per il dispositivo, _online / silente / offline_, e un
      simulatore capace di generare apposta guasti e dispositivi muti. Noi
      avevamo solo la domanda 4 in [domande-cliente.md](domande-cliente.md)
      (quando un dispositivo è offline?), senza prevedere come dimostrarlo;
    - un fallback/mock per il servizio AI, così la demo non dipende dal
      provider esterno;
    - il rischio "sicurezza rimandata a fine progetto". È successo davvero:
      autenticazione e ruoli sono ancora aperti
      ([security-review.md](security-review.md), C1 e C2);
    - fissare contratto dati e schema nelle prime settimane per lavorare in
      parallelo.

- **Cosa ha ignorato del nostro cliente**:
    - l'autenticazione delle **sorgenti**. Nel suo diagramma il simulatore
      scrive senza credenziali, mentre il requisito 7 chiede accesso riservato e
      la nostra v1 prevede "Ingestion API: autentica la sorgente";
    - la dashboard per **gruppo** di dispositivi: parla solo di aggregati
      generici;
    - la distinzione tra ora della misura e ora di ricezione. Propone che
      l'Ingestion API "assegni il timestamp di ricezione", ma il cliente chiede
      misure "con data e ora" della misura. Noi salviamo `measuredAt` inviato
      dal dispositivo e usiamo l'ora di ricezione solo se manca.

- **Cosa ha inventato**: requisiti che il cliente non ha chiesto, cioè
  notifiche email/push, multi-tenant, protocolli MQTT/Modbus per la
  telelettura e un rischio legato ai cloud gestiti. Sono domande legittime,
  non requisiti: le abbiamo trattate come tali.

- **Tenuto, e perché**:
    - stati _online / silente / offline_ e simulatore con guasti: rendono
      verificabile il criterio di accettazione "una sorgente indisponibile non
      impedisce la consultazione";
    - fallback del servizio AI: coerente con "il servizio AI si ferma, la
      dashboard continua" (Dipendenze in architecture-v1);
    - la sua mitigazione "un solo servizio con separazione logica interna, il
      broker in fase 2": è ciò che la nostra v0.1 già fa (un solo backend, layer
      api/service/persistence).

- **Scartato, e perché**:
    - **RabbitMQ ora**: senza frequenza e numero di dispositivi (domanda 1 al
      cliente) non possiamo giustificarlo. Resta un'opzione per la v2 se i
      volumi lo richiedono;
    - **TimescaleDB**: un'estensione in più da gestire in Compose e Kubernetes
      senza volumi che la richiedano. Gli indici su `measured_at` in PostgreSQL
      bastano per la demo;
    - **Keycloak**: costo di setup alto per il team. Restiamo su autenticazione
      applicativa con BCrypt (domanda 8);
    - **React/Vue**: il team ha scelto Angular per la tipizzazione e la
      somiglianza con Spring (motivazione in architecture-v1).

- **Verificato**: ogni punto tenuto o scartato è stato confrontato con il
  testo della richiesta del cliente (sezioni 5–13) e con
  [architecture-v1.md](architecture-v1.md), non accettato perché "suona
  bene".

- **Esito**: architettura v1 confermata. Due idee da portare nel backlog della
  v2 (da aprire come issue): stati del dispositivo e simulatore con guasti,
  fallback del servizio AI.

### Caso 1 — Dashboard di sintesi per edificio e gruppo dispositivi

- **Dove**: `frontend/src/app/dashboard/`, `frontend/src/app/interfaces/dashboard.interface.ts`,
  `frontend/src/app/app.routes.ts` e `frontend/src/app/home-page/home-page.html`.

- **Chiesto**: "Realizza una dashboard di sintesi per edificio o gruppo
  dispositivi. La vista deve mostrare indicatori recenti e anomalie, usare
  unicamente dati provenienti dalle API backend e comunicare assenza di dati,
  dati obsoleti, caricamento ed errore di connessione."

- **Ottenuto**: componenti Angular standalone per selezione dell'ambito,
  KPI, trend e anomalie; interfacce TypeScript tipizzate; servizio API con le
  chiamate a `GET /api/dashboard/scopes` e
  `GET /api/dashboard?scopeType=...&scopeId=...`; route `/dashboard` e
  collegamento dalla home. Sono stati previsti stati espliciti per loading,
  no-data, errore e dati stale, senza dati simulati hardcoded nel frontend.

- **Verificato**: eseguito
  `cd frontend && npx ng build --configuration development`.
  La compilazione Angular e il controllo dei template sono terminati con
  esito positivo. È stata inoltre letta la documentazione API e il controller
  backend: la versione v0.1 implementa solo dispositivi e misure, non ancora
  gli endpoint dashboard/building/group. La UI mantiene quindi l'errore API
  esplicito quando il backend non espone ancora queste route, senza introdurre
  un fallback fittizio.

- **Esito**: corretto e tenuto.

- **Perché**: la verifica del codice backend e di `docs/API.md` ha mostrato
  che gli endpoint v1 necessari alla dashboard sono ancora una proposta.

- **Aggiornamento (03/12/2026)**: il backend della dashboard ora esiste
  (`GET /api/dashboard/scopes` e `GET /api/dashboard`, vedi Caso 9). È stato
  scritto sul contratto delle interfacce TypeScript di questo caso, senza
  modificare il frontend: i test `dashboard.spec.ts` restano verdi e la pagina
  mostra dati reali invece dell'errore API.

### Caso 2 — Testing ad hoc del frontend dashboard

- **Dove**: `frontend/src/app/dashboard/dashboard.spec.ts`.

- **Chiesto**: "Realizza il testing ad hoc per il frontend; non toccare il
  codice già scritto per far passare i test."

- **Ottenuto**: una suite Vitest/Angular con mock del servizio API, composta da
  sei test: caricamento ambiti e selezione iniziale dell'edificio; rendering
  di KPI, trend, anomalie e avviso stale; stato vuoto; errore nel caricamento
  degli ambiti; errore nel caricamento della dashboard; cambio da edificio a
  gruppo.

- **Verificato**: eseguito
  `cd frontend && npx ng test --watch=false --include='src/app/dashboard/dashboard.spec.ts'`.
  Risultato: `1` file di test passato e `6` test passati. È stata eseguita
  anche la suite completa con `npx ng test --watch=false`: il nuovo test
  continua a passare.

- **Esito**: tenuto integralmente; i test preesistenti non sono stati modificati.

- **Perché**: i test specifici verificano i comportamenti richiesti dalla
  feature e passano senza modifiche al codice della dashboard.

### Caso 3 — Edifici, gruppi di dispositivi e audit delle configurazioni

- **Dove**: `backend/.../api/BuildingController.java`, `AuditController.java`,
  `service/BuildingService.java`, `service/AuditService.java`, nuove entità
  `BuildingEntity`, `DeviceGroupEntity`, `AuditLogEntity`; pagina Angular
  `frontend/src/app/buildings/`.

- **Chiesto**: all'assistente AI (Claude) di implementare la registrazione di
  edifici e gruppi, l'associazione dei dispositivi e la disattivazione senza
  perdere lo storico, con il tracciamento delle modifiche chiesto dal cliente
  (sezione 7), senza cambiare l'architettura a strati e senza toccare i file
  del branch RBAC.

- **Ottenuto**: controller e service nuovi invece di estendere
  `BackendController`/`BackendService`; audit in una tabella `audit_log` con
  autore preso dall'header `X-Autore` in attesa dell'RBAC; disattivazione
  basata sulla colonna esistente `functioning`.

- **Verificato**: `gradlew check` verde (unit `BuildingServiceTests`,
  `AuditServiceTests`; integrazione `BuildingApiTests` su PostgreSQL), test
  frontend `buildings.spec.ts`. Durante la verifica i test di integrazione
  andavano in timeout all'avvio del secondo container PostgreSQL: corretto
  rendendo il container condiviso tra le classi di test
  (`PostgresTestcontainerConfiguration`).

- **Esito**: tenuto, con una correzione: la prima versione dei test di
  integrazione avviava un container per ogni configurazione di contesto.

- **Perché**: copre la registrazione di edifici (sezione 5), il gruppo di
  dispositivi della dashboard e l'audit delle configurazioni (sezione 7); l'autore
  vero arriverà con l'RBAC.

### Caso 4 — Simulatore Node.js di più dispositivi

- **Dove**: `simulator/` (`simulator.js`, `values.js`, `helpers.js`, `devices.example.json`,
  test `values.test.js` e `helpers.test.js`, `README.md`).

- **Chiesto**: "Realizza un simulatore di più dispositivi separato dal backend, che usi solo
  le API REST, con configurazione esterna in JSON, invio periodico indipendente per
  dispositivo, uno storico di alcuni giorni per mostrare i trend e un dispositivo spento per
  dimostrare una sorgente non raggiungibile. Node.js senza dipendenze, codice commentato in
  italiano e funzioni pure testabili."

- **Ottenuto**: script Node.js (ES module, `fetch` globale) che ricava il `simulatorId` per MAC
  da `GET /api/simulators` o registra il dispositivo, invia lo storico con `--history N` e poi
  una misura per grandezza ogni `intervalSeconds` con un `setInterval` per dispositivo;
  generazione dei valori con sinusoide giornaliera e rumore, sempre tra `min` e `max`;
  controllo della configurazione con messaggi in italiano; token facoltativo
  `SIMULATOR_TOKEN`.

- **Verificato**: `cd simulator; node --test` (15 test verdi: limiti min–max su un giorno
  intero e valori casuali estremi, andamento giornaliero, arrotondamento, istanti dello
  storico, MAC, opzioni, configurazione). Controllo a secco con `apiUrl` verso una porta
  senza servizio: messaggio "backend non raggiungibile (ECONNREFUSED)" e uscita con codice 1.
  Prova contro un backend finto locale: dispositivo già registrato ritrovato per MAC,
  registrazione dei nuovi, `409` gestito escludendo il solo dispositivo, misure rifiutate
  registrate nel log senza fermare gli altri cicli, header `Authorization` presente solo sulle
  chiamate `/api/simulators`.

- **Esito**: corretto e tenuto.

- **Perché**: le funzioni di generazione ricevono data e generatore casuale come parametri,
  quindi i test sono deterministici; la separazione tra funzioni pure e chiamate HTTP rende il
  codice leggibile e verificabile senza backend.

### Caso 5 — Stato online/offline delle sorgenti separato dalla piattaforma

- **Dove**: `backend/.../service/SourceStatusService.java`, `api/SourceStatusController.java`,
  `domain/SourceStatus.java`, `domain/SourceState.java`, `domain/SourcesStatusReport.java`,
  `config/ClockConfiguration.java`, `frontend/src/app/source-status/`.

- **Chiesto**: "Aggiungi lo stato per singola sorgente (online, offline, mai visto, disattivato)
  calcolato dall'ultimo contatto con una soglia configurabile, separato da `/actuator/health`, con
  una pagina che si aggiorna da sola."

- **Ottenuto**: un servizio che calcola lo stato con regole in ordine fisso (disattivato, mai visto,
  oltre soglia, online), un endpoint `GET /api/sources/status` con riepilogo e conteggi, un bean
  `Clock` per rendere i test ripetibili e la pagina Angular `/stato-sorgenti` con aggiornamento ogni
  30 secondi.

- **Verificato**: unit test con orologio fisso sulle quattro regole, sul confine esatto della soglia
  (300 s → online, 300,001 s → offline) e sul caso "misura rifiutata ma recente = online"; test di
  integrazione con PostgreSQL (Testcontainers) per online, mai visto e disattivato; spec Vitest della
  pagina con timer finti per verificare che il timer si fermi alla chiusura. `./gradlew check` e
  `npx ng test` verdi.

- **Esito**: corretto e tenuto.

- **Perché**: abbiamo controllato in particolare due scelte: il confronto con la soglia fatto con
  `Duration` (non con i secondi troncati, che avrebbero considerato online un contatto a 300,9 s) e il
  fatto che un rifiuto non renda la sorgente offline, come chiede la distinzione tra errore del dato
  e dispositivo non raggiungibile.

### Caso 6 — Consultazione di ultimi valori e storico delle misure

- **Dove**: `backend/.../api/MeasurementQueryController.java`,
  `backend/.../service/MeasurementQueryService.java`,
  `backend/.../persistence/repository/MeasurementRepository.java`,
  `backend/.../persistence/entity/MeasurementEntity.java` (indice),
  `frontend/src/app/measurements/`, `frontend/src/app/interfaces/measurement.interface.ts`.

- **Chiesto**: all'assistente AI (Claude) di aggiungere due endpoint di sola lettura,
  `GET /api/measurements` (storico con filtri per dispositivo, edificio, gruppo, grandezza,
  periodo e limite) e `GET /api/measurements/latest` (ultimo valore per dispositivo e
  grandezza), senza toccare `BackendController`, più una pagina `/misure` con filtri,
  tabella, andamento a barre e ultimi valori, con test unitari e di integrazione.

- **Ottenuto**: un controller e un service dedicati; la query degli ultimi valori in JPQL con
  sottoquery sul `max(measuredAt)` per coppia e filtri facoltativi solo su parametri `Long`;
  lo storico con `Specification` (un predicato solo per i filtri presenti), ordinato dal più
  recente con limite e poi invertito in ordine crescente; un indice su
  `(simulator_id, measured_at)`; la pagina Angular senza librerie di grafici.

- **Verificato**: eseguito `./gradlew check` (unit `MeasurementQueryServiceTests`, 6 test;
  integrazione `MeasurementQueryApiTests`, 8 test su PostgreSQL con Testcontainers, insieme
  a tutti i test preesistenti) e `npx ng test --watch=false` (5 test nuovi in
  `measurements.spec.ts`, tutti verdi). Controllato a mano che le misure di prova fossero
  inviate fuori ordine, così che i test dell'ordine e degli ultimi valori non passino per caso.

- **Esito**: tenuto, con una correzione: alla prima compilazione il test unitario non
  compilava perché `findBy(any(), any())` era ambiguo (Spring Data JPA 4 ha anche la
  variante con `PredicateSpecification`); risolto con `any(Specification.class)`. Scelta
  indicata all'assistente fin dall'inizio: i filtri temporali dello storico stanno nelle
  `Specification` e non in `(:from is null or ...)` JPQL, perché con PostgreSQL un parametro
  temporale nullo dà errore di tipo.

- **Perché**: il comportamento richiesto (filtri, ordine crescente, limite che tiene le
  misure più recenti, un valore per coppia, 400/422) è coperto da test che passano sul
  database reale; l'architettura a strati resta invariata e non ci sono dipendenze nuove.

### Caso 7 — Soglie configurabili per grandezza e ambito con audit

- **Dove**: `backend/.../persistence/entity/ThresholdEntity.java`, `domain/ThresholdScope.java`,
  `domain/Threshold.java`, `api/ThresholdRequests.java`, `api/ThresholdController.java`,
  `service/ThresholdService.java`, `persistence/repository/ThresholdRepository.java`, test
  `ThresholdServiceTests` e `ThresholdApiTests`, pagina `frontend/src/app/thresholds/`.

- **Chiesto**: "Implementa la configurazione di soglie per grandezza con ambito tutti i
  dispositivi, edificio o dispositivo, con validazione lato server dei limiti, audit di creazione e
  modifica con valori prima/dopo, un metodo che trovi le soglie applicabili a una misura per il
  pacchetto anomalie e una pagina Angular per gestirle."

- **Ottenuto**: tabella `thresholds` e API `POST`/`PUT`/`GET /api/thresholds` senza `DELETE`
  (si disattiva), validazioni con messaggi in italiano, audit tramite `AuditService`,
  `findApplicable` e `isViolated` con semantica del superamento documentata nel javadoc, pagina
  `/soglie` con creazione, modifica rapida dei limiti e attiva/disattiva.

- **Verificato**: `./gradlew check` con 14 unit test nuovi (validazioni, audit, semantica del
  superamento con valore uguale al limite, soglie applicabili con dispositivo senza edificio) e 5
  test di integrazione su PostgreSQL (400/404/422, audit con autore dall'header);
  `npx ng test --watch=false` con 6 test nuovi della pagina, tra cui quello che verifica che il messaggio
  d'errore del backend venga mostrato.

- **Esito**: tenuto. Decisa dal team la semantica "uguale al limite = non violata" e l'ambito
  `ALL`, in attesa del cliente (domanda 6).

- **Perché**: i test coprono ogni regola richiesta; la scelta sui limiti è isolata in
  `ThresholdService.isViolated`, quindi cambiarla dopo la risposta del cliente tocca un solo metodo
  e i suoi test.

### Caso 8 — Anomalie generate al superamento delle soglie e presa visione

- **Dove**: `backend/.../service/AnomalyService.java`, `api/AnomalyController.java`,
  `persistence/entity/AnomalyEntity.java`, `domain/Anomaly.java`,
  `domain/AnomalyType.java`; una riga in `service/BackendService.createMeasurement`;
  pagina Angular `frontend/src/app/anomalies/`.

- **Chiesto**: all'assistente AI (Claude) di generare un'anomalia quando una
  misura supera una soglia, collegata a misura e soglia (RF6), e di permettere
  la presa visione senza modificare la misura (RF7), riusando la semantica del
  superamento già definita in `ThresholdService` e toccando `BackendService`
  solo con la chiamata alla valutazione.

- **Ottenuto**: valutazione nella stessa transazione dell'acquisizione con
  `ThresholdService.findApplicable` e `isViolated`; un'anomalia per soglia
  violata con limite e valori copiati; presa visione con autore normalizzato,
  istante dal bean `Clock`, 409 alla seconda richiesta e traccia nell'audit.

- **Verificato**: `gradlew check` verde (unit `AnomalyServiceTests`,
  `BackendServiceTests`; integrazione `AnomalyApiTests` su PostgreSQL, con
  misura 3 senza anomalia e misura 7.5 con anomalia `ABOVE_MAX` e valore della
  misura invariato), test frontend `anomalies.spec.ts`. La nuova tabella ha
  chiavi esterne verso misure e soglie: le classi di integrazione esistenti
  che svuotano quelle tabelle sono state aggiornate per svuotare prima le anomalie.

- **Esito**: tenuto. Il 409 riusa il gestore di `DuplicateResourceException`
  con una sottoclasse dedicata invece di aggiungere un gestore nuovo.

- **Perché**: copre "generazione di eventi quando una soglia viene superata",
  "consultazione e presa visione delle anomalie" e il criterio di accettazione
  "il superamento di una soglia genera un'anomalia visibile".

### Caso 9 — Backend della dashboard di sintesi per edificio e gruppo

- **Dove**: `backend/.../api/DashboardController.java`, `service/DashboardService.java`,
  record `domain/Dashboard*.java`, due query derivate in `SensorSimulatorRepository`;
  test `DashboardServiceTests` e `DashboardApiTests`.

- **Chiesto**: all'assistente AI (Claude) di implementare gli endpoint chiamati dalla
  pagina Angular già esistente (Caso 1), rispettando esattamente il contratto delle
  interfacce TypeScript e senza toccare il frontend: KPI (dispositivi online, anomalie da
  gestire, potenza attuale, temperatura e umidità medie) con stato normal/warning/critical,
  trend orario della potenza nel fuso Europe/Rome, ultime anomalie con gravità e indicazione
  di dati obsoleti, riusando stato sorgenti, consultazione misure e anomalie già presenti.

- **Ottenuto**: un service che riusa `SourceStatusService.statusOf`,
  `MeasurementQueryService.getLatest`/`getHistory` e `AnomalyRepository` con filtri
  per ambito; etichette e soglie come costanti con nome; stati e gravità come enum serializzati
  in minuscolo. Nessuna tabella nuova.

- **Verificato**: `gradlew check` verde (15 unit test con orologio fisso: KPI e stati, tutti i
  gradini di gravità e limite 0, trend in ora solare e legale, `stale` al confine, ambito
  vuoto, 400/422; 4 test di integrazione su PostgreSQL che creano via API edificio, gruppo,
  dispositivi, misure e una soglia superata). `npx ng test --watch=false` verde senza modifiche
  al frontend.

- **Esito**: tenuto, con una correzione: la prima versione leggeva lo storico di 24 ore in una
  sola chiamata con limite 10000; con il simulatore che invia ogni 10 s bastano due dispositivi
  per superarlo e perdere le ore più vecchie. Ora lo storico è letto un'ora alla volta.

- **Perché**: completa RF8 e UC3 ("vista sintetica per edificio o gruppo", "indicatori
  aggregati" del Responsabile) con il frontend già pronto; il controllo dei ruoli arriverà
  con l'RBAC.

### Caso 10 — Spiegazione delle anomalie a regole con AI facoltativa

- **Dove**: `backend/.../service/RuleBasedExplanationService.java`,
  `service/AnomalyExplanationService.java`, `service/AiTextGenerator.java`,
  `service/AnthropicTextGenerator.java`, `domain/AnomalyExplanation.java`,
  `api/AnomalyController.java` (`GET /api/anomalies/{id}/explanation`), query in
  `AnomalyRepository` e `MeasurementRepository`, `backend/build.gradle` e `gradle.lockfile`
  (SDK `com.anthropic:anthropic-java:3.3.0`), test `RuleBasedExplanationServiceTests`,
  `AnomalyExplanationServiceTests`, `AnthropicTextGeneratorTests`, `AnomalyExplanationApiTests`,
  pagina `frontend/src/app/anomalies/`.

- **Chiesto**: "Implementa RF13: una breve spiegazione di un'anomalia che non modifichi i dati né
  sostituisca le soglie. Sempre una spiegazione a regole come fallback (Caso 0); l'AI solo se è
  configurata una chiave, con l'SDK ufficiale, solo dati derivati nel prompt, timeout senza
  tentativi e fallback per qualsiasi errore. Pulsante 'Spiega' nella pagina anomalie."

- **Ottenuto**: spiegazione a regole come funzione pura (scostamento assoluto e %, andamento
  con medie a metà serie e tolleranza 5%, episodio isolato o persistente, frase di chiusura);
  generatore AI dietro un'interfaccia, client creato una sola volta e solo con la chiave; servizio
  che legge i dati prima della chiamata AI (nessuna transazione aperta durante l'attesa) e torna
  alle regole per errore, rifiuto o testo vuoto; pulsante "Spiega" con fonte, caricamento ed errore.

- **Verificato**: `./gradlew check` con 22 unit test nuovi (12 sul testo a regole, 8 sul servizio
  con un generatore finto, tra cui il prompt senza IP/MAC, 2 sul generatore senza chiave) e 2
  test di integrazione senza chiave (200 `regole` con dati invariati, 404);
  `npx ng test --watch=false` con 5 test nuovi della pagina. OSV-Scanner locale sul lockfile rigenerato: ha
  trovato CVE in Jackson 2 e OpenTelemetry portati dall'SDK, corretti fissando le versioni.
  Nessun test chiama l'API reale (proprietà della chiave forzata vuota nei task di test).

- **Esito**: tenuto. Correzione del team: le dipendenze transitive vulnerabili, emerse solo con la
  scansione CVE dopo la rigenerazione del lockfile.

- **Perché**: il requisito vieta che l'AI tocchi dati o soglie e l'architettura la vuole
  opzionale; con il fallback a regole la funzione è utile anche senza fornitore esterno e i test
  coprono tutti i rami senza rete. La prova con una chiave reale resta manuale (UC9 #9).

## Log dei test generati

| Test                                              | Tipo          | Verificato come                                                                                        | Esito  | Perché                                                       |
| ------------------------------------------------- | ------------- | ------------------------------------------------------------------------------------------------------ | ------ | ------------------------------------------------------------ |
| Caricamento ambiti e selezione del primo edificio | happy path    | Mock di `getScopes()` con edificio e gruppo; verificata chiamata dashboard con `building` e id `7`     | tenuto | Copre la selezione iniziale dell'ambito                      |
| Rendering KPI, trend, anomalie e stale            | happy path    | Verificato il testo renderizzato e il numero di card KPI/anomalie nel DOM                              | tenuto | Copre gli indicatori richiesti dalla feature                 |
| Nessun ambito disponibile                         | negativo      | Mock di `getScopes()` con array vuoto; verificata assenza della chiamata dashboard e messaggio no-data | tenuto | Evita una selezione implicita non valida                     |
| Errore nel caricamento degli ambiti               | negativo      | Mock API con `throwError`; verificati messaggio di errore e stato `error`                              | tenuto | Rende visibile il mancato collegamento al backend            |
| Errore nel caricamento della dashboard            | negativo      | Mock di `getDashboard()` con `throwError`; verificato azzeramento dei dati e messaggio di errore       | tenuto | Evita di mostrare dati precedenti come se fossero aggiornati |
| Cambio da edificio a gruppo                       | comportamento | Cambiato `selectedScopeType` a `group`; verificati id selezionato e parametri API                      | tenuto | Copre il requisito edificio/gruppo                           |

## Feature sviluppata con l'AI — revisione del team

- **Feature**: dashboard frontend di sintesi per edificio o gruppo dispositivi,
  con KPI, trend, anomalie e stati di caricamento/no-data/errore/stale.

- **Letta riga per riga da**: Alessandro Passerini.

- **Revisionata da**: Sebastiano Dalpez
