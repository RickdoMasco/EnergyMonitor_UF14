# Security review — Energy Monitor

|                          |                                            |
| ------------------------ | ------------------------------------------ |
| **Progetto / cliente**   | Energy Monitor (AlpEnergia Servizi S.p.A.) |
| **Team compilatore**     | TEnergy                                    |
| **Progetto revisionato** | Energy Monitor (autovalutazione)           |
| **Data**                 | 25/11/2026, aggiornata 01/12/2026          |
| **Versione**             | 1.0                                        |

> Compilata come **autovalutazione** sul branch `develop`. La review incrociata
> di un altro team non è ancora stata fatta.

## Superficie d'attacco

Punti di ingresso non fidati dell'applicazione:

| #   | Ingresso                                            | Esposto a                                    | Stato                                                                                                  |
| --- | --------------------------------------------------- | -------------------------------------------- | ------------------------------------------------------------------------------------------------------ |
| 1   | `POST /api/simulators`                              | chiunque                                     | **Nessuna autenticazione**                                                                             |
| 2   | `GET /api/simulators`                               | chiunque                                     | **Nessuna autenticazione**                                                                             |
| 3   | `POST /api/measurements`                            | chiunque                                     | **Nessuna autenticazione**                                                                             |
| 4   | Ingress NGINX (`/`, `/api`)                         | rete                                         | solo HTTPS su `energymonitor.local` (certificato self-signed); HTTP rediretto, altri host → `404`      |
| 5   | Dipendenze npm / Gradle                             | —                                            | lockfile npm e Gradle; `npm audit` e OSV-Scanner eseguiti                                              |
| 6   | PostgreSQL (porta 5433 host)                        | rete locale                                  | credenziali da `config/dev.env`                                                                        |
| 7   | `POST`/`PUT /api/thresholds`                        | chiunque                                     | **Nessuna autenticazione**; input validato lato server; audit                                          |
| 8   | `GET /api/thresholds`, `/{id}`                      | chiunque                                     | **Nessuna autenticazione**                                                                             |
| 9   | `GET /api/dashboard/scopes`                         | chiunque                                     | **Nessuna autenticazione**; sola lettura                                                               |
| 10  | `GET /api/dashboard`                                | chiunque                                     | **Nessuna autenticazione**; sola lettura; `scopeType` in elenco chiuso, `scopeId` verificato (400/422) |
| 11  | Backend → servizio AI esterno (solo se configurato) | solo il backend, su richiesta dell'operatore | dati inviati solo derivati, chiave da Secret facoltativo, timeout e fallback a regole (C9)             |

## Checklist

| #   | Categoria                      | Domanda verificabile                                                                                                                                            | Risposta     | Evidenza                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                 |
| --- | ------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | Autenticazione                 | Chiamando un endpoint protetto senza token/sessione valida, ottengo un rifiuto (401) e non il dato?                                                             | **No**       | Nessun endpoint è protetto. Nessuna dipendenza Spring Security in `backend/build.gradle`; `BackendController` non ha annotazioni di sicurezza.                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| 2   | Autorizzazione per ruolo       | Chiamando un endpoint con un token valido ma di un ruolo che non dovrebbe poter eseguire l'operazione, ottengo 403 e non l'esecuzione?                          | **No**       | Nessun `@PreAuthorize`, nessun `SecurityFilterChain`. I ruoli esistono solo come dati (branch `feature/implementazione-RBAC`), non come controlli.                                                                                                                                                                                                                                                                                                                                                                                                                                                       |
| 3   | Validazione input lato server  | Inviando all'API, senza passare dal form, un valore fuori dai valori ammessi o di tipo sbagliato, il server rifiuta con un errore 4xx e un messaggio specifico? | **Sì**       | `@Valid` sul controller per entrambe le richieste. `CreateMeasurement` (`@NotNull`/`@NotBlank`/`@Size`) → `400` con i messaggi dei campi. `CreateSimulator` (`@NotBlank` + `@Pattern` IPv4/MAC in `api/BackendRequests.java`) → `422 Unprocessable Content` con la mappa `campi` (`ApiExceptionHandler`). JSON non leggibile → `400`. Coperto da `MeasurementApiTests`.                                                                                                                                                                                                                                  |
| 4   | Secret fuori dal codice        | Cercando `password`, `key`, `secret`, `token` nel codice e in `git log -p`, non trovo valori reali, solo riferimenti a variabili d'ambiente?                    | **Sì**       | `.gitignore` esclude `.env`, `config/*.env`, `config.json`, `k8s/*.local.yaml`. `application.properties` legge da variabili d'ambiente. In history compare solo il segnaposto `POSTGRES_PASSWORD=cambiami` in `.env.example` (commit `a756562`), nessuna credenziale reale.                                                                                                                                                                                                                                                                                                                              |
| 5   | Dipendenze                     | Esiste un lockfile committato e uno strumento di controllo vulnerabilità è stato eseguito, con esito noto, prima di oggi?                                       | **Sì**       | Frontend: `npm audit` il 26/11/2026, `zod` corretto (#71), `npm audit --omit=dev` → 0 vulnerabilità; resta `vite` 8.3.0 in `@angular/build` (high, solo build/sviluppo). Backend: `backend/gradle.lockfile` (dependency locking) e OSV-Scanner il 01/12/2026 → 11 vulnerabilità in Tomcat 11.0.24 e Jackson 3.1.5 (4 critiche), corrette alzando le versioni a 11.0.25 e 3.1.7 in `backend/build.gradle`; nuova scansione → `No issues found`. Il 10/12/2026 OSV-Scanner in CI segnala `css-what` 8.0.0 (3 vulnerabilità medie, dipendenza di build del frontend), aggiornato a 8.1.0 solo nel lockfile. |
| 6   | Logging sicuro                 | Aprendo i log di un'operazione recente trovo chi/cosa/quando/su cosa, senza password, token o dati personali non necessari?                                     | **Sì**       | `logback-spring.xml` applica `SensitiveDataMaskingConverter` (messaggi) e `SensitiveThrowableMaskingConverter` (stack trace): i valori di `password`, `token`, `secret`, `apiKey`, `Authorization` diventano `***`. `RequestOutcomeLogger` registra esito, status, metodo, percorso, `simulatorId` e IP senza corpo della richiesta. Test: `SensitiveDataMaskingConverterTests`, `MeasurementApiTests`.                                                                                                                                                                                                  |
| 7   | Tracciabilità delle operazioni | Per un'operazione sensibile (assegnazione, cambio stato, cambio ruolo) esiste una riga di log che permette di ricostruire chi l'ha fatta e quando?              | **Parziale** | Le modifiche a edifici, gruppi e dispositivi (assegnazione, attivazione/disattivazione) sono registrate in `audit_log` e nel log (`audit autore=... azione=...`) con data/ora, valore prima e dopo (`GET /api/audit`). L'autore però arriva dall'header `X-Autore`, non da un utente autenticato: diventa affidabile solo con l'RBAC.                                                                                                                                                                                                                                                                    |

## Criticità trovate

| ID  | Categoria                | Descrizione                                                                     | Dove (file/endpoint)                                                            | Corretta     | Riferimento                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| --- | ------------------------ | ------------------------------------------------------------------------------- | ------------------------------------------------------------------------------- | ------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| C1  | Autenticazione           | Risolto da RBAC                                                                 | `backend/build.gradle`, `api/BackendController.java`                            | **Si**       | —                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| C2  | Autorizzazione per ruolo | Risolto da RBAC                                                                 | `api/BackendController.java`                                                    | **Si**       | —                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| C3  | Validazione input        | `CreateSimulator` accetta `ipAddress`/`macAddress` senza validazione di formato | `api/BackendRequests.java`                                                      | **Sì**       | `@NotBlank` + `@Pattern` su `CreateSimulator`, `422` con `campi` in `api/ApiExceptionHandler.java` (PR #64)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| C4  | Logging sicuro           | Nessun mascheramento di dati sensibili nei log                                  | `backend/src/main/resources/`                                                   | **Sì**       | `logback-spring.xml`, `logging/SensitiveDataMaskingConverter.java`, `logging/SensitiveThrowableMaskingConverter.java` (PR #61)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       |
| C5  | Tracciabilità            | Nessun audit log delle operazioni significative                                 | `service/AuditService.java`, `GET /api/audit`                                   | **Parziale** | Audit di edifici, gruppi, dispositivi, soglie e prese visione delle anomalie con autore, data/ora, prima e dopo. Resta aperto: l'autore non è autenticato (header `X-Autore`) finché non arriva l'RBAC, che lo prenderà dal token                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| C6  | Trasporto                | Ingress senza TLS: traffico HTTP in chiaro                                      | `k8s/ingress.yaml`                                                              | **Sì**       | TLS e regola `host: energymonitor.local` in `k8s/ingress.yaml`, certificato self-signed. Verificato il 01/12/2026 (`docs/deployment.md` §5): HTTPS `200` con il nostro certificato (TLS 1.3), HTTP rediretto con `308`, host diverso o assente → `404`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |
| C7  | Dipendenze               | Nessun controllo CVE sulle dipendenze                                           | `frontend/package-lock.json`, `backend/build.gradle`                            | **Sì**       | Frontend: `npm audit`, `zod` corretto (#71); `vite` solo dev accettato. Backend: OSV-Scanner su `gradle.lockfile`, Tomcat 11.0.25 e Jackson 3.1.7 (rilascio 0.3.0); la scansione gira anche in CI; `css-what` 8.1.0 dopo la segnalazione in CI del 10/12/2026                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| C8  | Password                 | Password protetta con BCrypt                                                    | Branch `feature/implementazione-RBAC`, `UserEntity.java`                        | **Si**       | —                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| C9  | Servizio AI esterno      | Rischio di inviare dati identificativi al fornitore o di esporre la chiave      | `service/AnomalyExplanationService.java`, `service/AnthropicTextGenerator.java` | **Sì**       | Prompt costruito solo con dati derivati (nessun IP/MAC, test dedicato); chiave solo da variabile d'ambiente/Secret facoltativo, mai in codice, risposte o log (il `warn` di fallback scrive solo id dell'anomalia e tipo di errore); timeout senza nuovi tentativi e fallback a regole, quindi un fornitore lento o fermo non blocca dashboard, soglie e anomalie; l'AI non scrive nulla; la spiegazione AI di un'anomalia è tenuta in memoria, così clic ripetuti non generano nuove chiamate a pagamento (resta il limite dell'endpoint aperto fino all'RBAC). Nuova dipendenza `com.anthropic:anthropic-java:3.3.0` nel `gradle.lockfile`: OSV-Scanner segnalava Jackson 2.21.5 e OpenTelemetry 1.62.0 transitivi, portati a 2.21.7 e 1.67.0 con `ext['jackson-2-bom.version']` e `ext['opentelemetry.version']` in `backend/build.gradle`; scansione locale pulita il 03/12/2026 |

## Note per chi legge questa review

C3, C4, C6 e C7 sono **risolte** (validazione di `CreateSimulator`,
mascheramento dei dati sensibili nei log, Ingress solo in HTTPS e solo per
`energymonitor.local`, dipendenze del backend senza CVE note). Per il frontend
resta `vite` (solo build/sviluppo, rischio accettato). Il certificato è
self-signed: adatto al laboratorio, non a un ambiente esposto a utenti reali.
C9 (servizio AI esterno) è **gestita**: solo dati derivati, chiave fuori dal
codice, timeout e fallback. C5 (tracciabilità) è **parziale**: edifici,
gruppi, dispositivi, soglie e prese visione sono registrati in `audit_log`, ma
autenticazione, ruoli e hash delle password sono nel lavoro RBAC, che dovrà
anche prendere l'autore dal token invece che dall'header `X-Autore`.
C1, C2 e C8 sono **risolte** dal lavoro RBAC (#87): login con JWT, controllo
del ruolo lato server senza Spring Security, password con hash BCrypt.

- **Simulatore di dispositivi** (`simulator/`): client esterno che usa solo le API REST, senza
  accesso al database. Il token facoltativo `SIMULATOR_TOKEN` arriva da variabile d'ambiente e
  non è mai scritto nel file di configurazione né nei log; viene inviato solo sulle chiamate di
  gestione dei dispositivi. `devices.json` è ignorato da Git. `NODE_TLS_REJECT_UNAUTHORIZED=0`
  è documentato solo per il certificato self-signed del laboratorio, impostato nella singola
  sessione PowerShell. Le misure inviate passano dalla stessa validazione del backend di ogni
  altra sorgente; l'invio delle misure resta pubblico (criticità già nota: autenticazione della
  sorgente da definire).

- **Stato delle sorgenti** (`GET /api/sources/status`):
    - Nuovo endpoint in sola lettura `GET /api/sources/status`: nessun input dal client (nessun
      parametro, nessun corpo), quindi nessuna validazione nuova.
    - Espone IP e MAC dei dispositivi, come già `GET /api/simulators`: con l'RBAC va limitato ad
      Amministratore e Responsabile (fino ad allora rientra nella criticità C1, autenticazione assente).
    - Nessuna modifica ai dati, quindi nessuna voce di audit.
    - `/actuator/health` resta invariato e senza dettagli: lo stato per sorgente non passa da Actuator.

- **Consultazione delle misure** (`GET /api/measurements`, `GET /api/measurements/latest`):
    - **Validazione input lato server** (checklist #3): i parametri di consultazione sono
      tipizzati (`Long`, `Instant` ISO 8601, `Integer`); tipi errati → `400`; `from > to` e
      `limit` fuori da 1..10000 → `400` con messaggio specifico; id inesistenti → `422`. Coperto da
      `MeasurementQueryApiTests` e `MeasurementQueryServiceTests`.
    - **Iniezione SQL**: i filtri sono passati come parametri della query JPQL o come predicati
      `Specification` (Criteria API), mai concatenati in SQL.
    - **Disponibilità**: `limit` ha un massimo di 10000 misure per richiesta, per evitare
      risposte arbitrariamente grandi; l'indice `(simulator_id, measured_at)` evita scansioni
      complete per le richieste per dispositivo.
    - **Autorizzazione** (checklist #1–2): gli endpoint sono in sola lettura e oggi aperti come
      gli altri; con l'RBAC vanno riservati all'Operatore energetico (e ruoli superiori), come
      indicato nel javadoc di `MeasurementQueryController`.
    - **Dati sensibili / audit**: nessun dato personale nelle risposte; le operazioni sono di
      sola lettura, quindi non producono righe di audit.

- **Soglie** (`/api/thresholds`):
    - **C3 (validazione input)**: le soglie sono validate lato server indipendentemente dal form:
      Bean Validation su `quantity` (obbligatoria, max 100) e `scopeType` (obbligatorio, enum chiuso);
      nel servizio almeno un limite, limiti finiti, `minValue < maxValue`, `scopeId` obbligatorio per
      edificio/dispositivo e vietato per "tutti", esistenza del bersaglio (`422`). Una chiamata diretta
      all'API con valori incoerenti riceve `400`/`422` con messaggio specifico (`ThresholdApiTests`).
    - **C5 (tracciabilità)**: ogni creazione e modifica di soglia è registrata in `audit_log`
      (`entity_type = soglia`) con data/ora, azione, valore prima e dopo. Non esiste cancellazione: la
      disattivazione è una modifica tracciata. C5 resta **parziale**: l'autore è il testo dell'header
      `X-Autore`, non verificato, finché l'RBAC non lo prende dal token dell'utente autenticato.
    - **C2 (autorizzazione)**: resta aperta; il ruolo previsto (Responsabile per le modifiche,
      Operatore per la lettura) è indicato nel javadoc di `ThresholdController`, da applicare con
      `@RequireRole` quando il branch RBAC sarà mergiato.

- **Anomalie e presa visione** (`/api/anomalies`):
    - **Validazione input**: `status` accetta solo `open`, `acknowledged`, `all`
      (altrimenti 400); `simulatorId`/`buildingId` inesistenti → 422; date non
      ISO-8601 → 400. Nessun corpo nella presa visione.
    - **Integrità dei dati (RF7)**: la presa visione modifica solo
      `acknowledged_by`/`acknowledged_at` dell'anomalia; misura e soglia restano
      invariate (verificato in `AnomalyApiTests`). La presa visione è unica: una
      seconda richiesta risponde 409 e non sovrascrive l'autore originale, anche
      se le due richieste arrivano nello stesso istante (la riga dell'anomalia è
      bloccata durante la presa visione).
    - **Audit**: ogni presa visione è scritta in `audit_log` (azione
      `presa visione`, entità `anomalia`) e nel log del backend; la generazione
      delle anomalie è nel log (`anomalia generata ...`) senza dati sensibili.
    - **Autore non autenticato**: fino all'RBAC l'autore arriva dall'header
      `X-Autore`, quindi chiunque raggiunga l'API può prendere visione a nome di
      altri (stessa criticità C1 delle altre configurazioni). Con l'RBAC:
      `@RequireRole` Operatore energetico su `AnomalyController` e autore preso
      dal token.
    - **Disponibilità**: `GET /api/anomalies` non ha un limite di righe; con molte
      anomalie conviene filtrare per periodo (`from`/`to`).

- **Dashboard di sintesi** (`/api/dashboard`):
    - Validazione input: `scopeType` accetta solo `building`/`group` (400), `scopeId` deve essere un
      intero (400) e un edificio/gruppo esistente (422); le query usano parametri JPA/Criteria, non
      stringhe concatenate.
    - Dati esposti: nomi di edifici/gruppi, valori aggregati, id dei dispositivi nelle descrizioni
      delle anomalie. Nessun IP, MAC, autore della presa visione o dato personale.
    - Audit: non serve, gli endpoint non modificano dati.
    - Resta aperto C1/C2: con l'RBAC gli endpoint andranno limitati a Responsabile e Operatore
      energetico (`@RequireRole`).
    - Carico: ogni richiesta esegue un numero limitato di query (dispositivi, ultime misure, 2 sulle
      anomalie più la lettura dei dispositivi delle 10 anomalie recenti, 24 letture orarie dello
      storico con limite 10000 ciascuna, ognuna con il controllo dell'ambito), indipendente dal numero
      di misure; senza autenticazione chiamate ripetute possono comunque generare carico sul database.

La review incrociata di un altro team è ancora da fare.
