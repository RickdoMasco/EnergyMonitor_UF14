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

| #   | Ingresso                           | Esposto a          | Stato                                                                        |
| --- | ---------------------------------- | ------------------ | ---------------------------------------------------------------------------- |
| 1   | `POST /api/simulators`             | utenti autenticati | token JWT, solo ruolo `Administrator`                                        |
| 2   | `GET /api/simulators`              | utenti autenticati | token JWT, qualsiasi ruolo                                                   |
| 3   | `POST /api/measurements`           | chiunque           | **Nessuna autenticazione della sorgente** (C9); fuori dal login degli utenti |
| 4   | Ingress NGINX (`/`, `/api`)        | rete               | HTTPS su `energymonitor.local` (certificato self-signed), solo quell'host    |
| 5   | Dipendenze npm / Gradle            | —                  | lockfile npm e Gradle; `npm audit` e OSV-Scanner eseguiti                    |
| 6   | PostgreSQL (porta 5433 host)       | rete locale        | credenziali da `config/dev.env`                                              |
| 7   | `POST /api/login`                  | chiunque           | pubblico per definizione; nessun limite ai tentativi                         |
| 8   | `POST /api/user`, `GET /api/roles` | utenti autenticati | token JWT, solo ruolo `Administrator`                                        |

## Checklist

| #   | Categoria                      | Domanda verificabile                                                                                                                                            | Risposta | Evidenza                                                                                                                                                                                                                                                                                                                                                                                                                                       |
| --- | ------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | Autenticazione                 | Chiamando un endpoint protetto senza token/sessione valida, ottengo un rifiuto (401) e non il dato?                                                             | **Sì**   | `security/AuthInterceptor.java` è registrato su `/api/**` (esclusi `/api/login` e `/api/measurements`) e risponde `401` senza un JWT valido. Non usa Spring Security: è un interceptor di Spring MVC. Test: `AuthApiTests.protectedEndpointsRequireValidToken`, `AuthInterceptorTests`. Resta senza autenticazione la sorgente delle misure (C9).                                                                                              |
| 2   | Autorizzazione per ruolo       | Chiamando un endpoint con un token valido ma di un ruolo che non dovrebbe poter eseguire l'operazione, ottengo 403 e non l'esecuzione?                          | **Sì**   | Annotazione `@RequireRole` sui metodi di `BackendController`, verificata da `AuthInterceptor`: `403` se il ruolo del token non è ammesso. Test: `AuthApiTests.onlyAdministratorCanRegisterDevice`, `AuthApiTests.onlyAdministratorCanManageUsers`.                                                                                                                                                                                             |
| 3   | Validazione input lato server  | Inviando all'API, senza passare dal form, un valore fuori dai valori ammessi o di tipo sbagliato, il server rifiuta con un errore 4xx e un messaggio specifico? | **Sì**   | `@Valid` sul controller per entrambe le richieste. `CreateMeasurement` (`@NotNull`/`@NotBlank`/`@Size`) → `400` con i messaggi dei campi. `CreateSimulator` (`@NotBlank` + `@Pattern` IPv4/MAC in `api/BackendRequests.java`) → `422 Unprocessable Content` con la mappa `campi` (`ApiExceptionHandler`). JSON non leggibile → `400`. Coperto da `MeasurementApiTests`.                                                                        |
| 4   | Secret fuori dal codice        | Cercando `password`, `key`, `secret`, `token` nel codice e in `git log -p`, non trovo valori reali, solo riferimenti a variabili d'ambiente?                    | **Sì**   | `.gitignore` esclude `.env`, `config/*.env`, `config.json`, `k8s/*.local.yaml`. `application.properties` legge da variabili d'ambiente. In history compare solo il segnaposto `POSTGRES_PASSWORD=cambiami` in `.env.example` (commit `a756562`), nessuna credenziale reale.                                                                                                                                                                    |
| 5   | Dipendenze                     | Esiste un lockfile committato e uno strumento di controllo vulnerabilità è stato eseguito, con esito noto, prima di oggi?                                       | **Sì**   | Frontend: `npm audit` il 26/11/2026, `zod` corretto (#71), `npm audit --omit=dev` → 0 vulnerabilità; resta `vite` 8.3.0 in `@angular/build` (high, solo build/sviluppo). Backend: `backend/gradle.lockfile` (dependency locking) e OSV-Scanner il 01/12/2026 → 11 vulnerabilità in Tomcat 11.0.24 e Jackson 3.1.5 (4 critiche), corrette alzando le versioni a 11.0.25 e 3.1.7 in `backend/build.gradle`; nuova scansione → `No issues found`. |
| 6   | Logging sicuro                 | Aprendo i log di un'operazione recente trovo chi/cosa/quando/su cosa, senza password, token o dati personali non necessari?                                     | **Sì**   | `logback-spring.xml` applica `SensitiveDataMaskingConverter` (messaggi) e `SensitiveThrowableMaskingConverter` (stack trace): i valori di `password`, `token`, `secret`, `apiKey`, `Authorization` diventano `***`. `RequestOutcomeLogger` registra esito, status, metodo, percorso, `simulatorId` e IP senza corpo della richiesta. Test: `SensitiveDataMaskingConverterTests`, `MeasurementApiTests`.                                        |
| 7   | Tracciabilità delle operazioni | Per un'operazione sensibile (assegnazione, cambio stato, cambio ruolo) esiste una riga di log che permette di ricostruire chi l'ha fatta e quando?              | **No**   | Nessun audit log. Nessuna operazione sensibile tracciata con autore e data/ora.                                                                                                                                                                                                                                                                                                                                                                |

## Criticità trovate

| ID  | Categoria                | Descrizione                                                                              | Dove (file/endpoint)                                     | Corretta     | Riferimento                                                                                                                                                                                       |
| --- | ------------------------ | ---------------------------------------------------------------------------------------- | -------------------------------------------------------- | ------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| C1  | Autenticazione           | Nessun framework di sicurezza: nessun endpoint richiede autenticazione                   | `backend/build.gradle`, `api/BackendController.java`     | **Sì**       | Login con JWT e `security/AuthInterceptor.java` su `/api/**`, registrato in `config/SecurityConfiguration.java` (PR #87)                                                                          |
| C2  | Autorizzazione per ruolo | Nessun controllo di ruolo lato server                                                    | `api/BackendController.java`                             | **Sì**       | `security/RequireRole.java` sui metodi di `api/BackendController.java`, `403` per i ruoli non ammessi (PR #87)                                                                                    |
| C3  | Validazione input        | `CreateSimulator` accetta `ipAddress`/`macAddress` senza validazione di formato          | `api/BackendRequests.java`                               | **Sì**       | `@NotBlank` + `@Pattern` su `CreateSimulator`, `422` con `campi` in `api/ApiExceptionHandler.java` (PR #64)                                                                                       |
| C4  | Logging sicuro           | Nessun mascheramento di dati sensibili nei log                                           | `backend/src/main/resources/`                            | **Sì**       | `logback-spring.xml`, `logging/SensitiveDataMaskingConverter.java`, `logging/SensitiveThrowableMaskingConverter.java` (PR #61)                                                                    |
| C5  | Tracciabilità            | Nessun audit log delle operazioni significative                                          | —                                                        | **No**       | —                                                                                                                                                                                                 |
| C6  | Trasporto                | Ingress senza TLS: traffico HTTP in chiaro                                               | `k8s/ingress.yaml`                                       | **Parziale** | TLS e regola `host: energymonitor.local` configurati, certificato self-signed (`docs/deployment.md` §2). Verifica in HTTPS attraverso il controller ancora da eseguire                            |
| C7  | Dipendenze               | Nessun controllo CVE sulle dipendenze                                                    | `frontend/package-lock.json`, `backend/build.gradle`     | **Sì**       | Frontend: `npm audit`, `zod` corretto (#71); `vite` solo dev accettato. Backend: OSV-Scanner su `gradle.lockfile`, Tomcat 11.0.25 e Jackson 3.1.7 (rilascio 0.3.0); la scansione gira anche in CI |
| C8  | Password                 | Password salvata in chiaro (nessun hashing)                                              | Branch `feature/implementazione-RBAC`, `UserEntity.java` | **Sì**       | Hash BCrypt (`spring-security-crypto`) in `service/BackendService.java`, `createUser` e `login`; test `AuthApiTests.administratorCreatesUserWhoCanThenLogIn` (PR #87)                             |
| C9  | Autenticazione sorgente  | `POST /api/measurements` accetta misure da qualsiasi client che conosca un `simulatorId` | `api/BackendController.java`                             | **No**       | Token per dispositivo previsto in `docs/architecture-v1.md` (confine ②)                                                                                                                           |

## Note per chi legge questa review

C3, C4 e C7 sono **risolte** nel codice (validazione di `CreateSimulator`,
mascheramento dei dati sensibili nei log, dipendenze del backend senza CVE
note). Per il frontend resta `vite` (solo build/sviluppo, rischio accettato).
C6 è **parziale**: TLS configurato, verifica via Ingress da completare.
C1, C2 e C8 sono **risolte** dal lavoro RBAC (#87): login con JWT, controllo
del ruolo lato server senza Spring Security, password con hash BCrypt.
Restano **aperte** C5 (nessun audit log) e C9 (le misure arrivano senza
autenticazione della sorgente). Il login non limita i tentativi falliti.

La review incrociata di un altro team è ancora da fare.
