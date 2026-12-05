# API — Energy Monitor

|              |                                                   |
| ------------ | ------------------------------------------------- |
| **Progetto** | _Energy Monitor — AlpEnergia Servizi S.p.A._      |
| **Team**     | _TEnergy_                                         |
| **Data**     | _14/10/2026_                                      |
| **Versione** | _v0.2 — acquisizione misure (UC1), login e ruoli_ |

_Questa API v0.1 espone solo la registrazione dei dispositivi e l'acquisizione
di misure; edificio e associazione edificio-dispositivo non sono ancora gestiti
da queste route. Il contratto implementato conserva i nomi tecnici
`/api/simulators` e `simulatorId`; nel modello di dominio e nella proposta
architetturale v1 l'elemento è chiamato **dispositivo** e il suo identificativo
è `deviceId`. Le route REST proposte per v1 sono in
[architecture-v1.md](./architecture-v1.md) e non sono ancora implementate.
Login e controllo dei ruoli sono descritti in
[Autenticazione e ruoli](#autenticazione-e-ruoli). I dati sono persistiti in
PostgreSQL._

## Vocabolario e passaggio alla proposta v1

Il nome di dominio unico è **dispositivo**; **grandezza** indica la categoria
della misura (per esempio temperatura o potenza). I campi `simulatorId` e
`quantity` e le route `/api/simulators` sono nomi tecnici del contratto v0.1
già implementato: `simulatorId` identifica il dispositivo e `quantity`
trasporta la grandezza. Non introducono entità di dominio separate chiamate
“simulatore” o “quantity”.

| Operazione                      | API v0.1 implementata                                   | Proposta architettura v1                              | Differenza                                                                                                                                                                                      |
| ------------------------------- | ------------------------------------------------------- | ----------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Registrare/elencare dispositivi | `POST /api/simulators` e `GET /api/simulators`          | `POST /api/v1/devices` e `GET /api/v1/devices`        | La v0.1 conserva il nome legacy `simulators` e restituisce `id`; la v1 usa il nome di dominio `devices` e l'identificativo `deviceId`. L'associazione con gli edifici è prevista solo nella v1. |
| Inviare misure                  | `POST /api/measurements` con `simulatorId` e una misura | `POST /api/v1/measurements` con `deviceId` e un batch | La v1 usa l'identificativo del dispositivo e raggruppa più misure in una richiesta.                                                                                                             |
| Grandezza misurata              | `quantity`                                              | `quantity`                                            | Stesso termine e significato; in italiano è “grandezza”.                                                                                                                                        |

Le route di consultazione filtrata, edifici, dashboard, anomalie e soglie
descritte in [architecture-v1.md](./architecture-v1.md) sono proposte future,
non endpoint presenti nell'API v0.1.

## Convenzioni generali

Tutte le risposte sono JSON e il percorso base è `/api`. Gli errori hanno la
forma `{ "errore": "descrizione leggibile" }` con uno status non-successo.
Le date sono timestamp ISO-8601; una misura senza `measuredAt` usa l'ora
corrente. La grandezza viene creata al primo invio e riutilizzata senza
differenza tra maiuscole e minuscole.

Quando più campi di una misura non sono validi, `errore` li elenca tutti,
separati da `; ` (per esempio
`"quantity è obbligatorio; unit supera la lunghezza massima di 32 caratteri"`).
Un errore imprevisto restituisce `500` con `{ "errore": "errore interno del server" }`:
il dettaglio finisce solo nei log del backend.

Una violazione di un vincolo del database (per esempio IP, MAC o grandezza già
presenti a causa di due richieste concorrenti) restituisce `409 Conflict` con
il messaggio generico
`{ "errore": "risorsa già presente o in conflitto con i dati esistenti" }`.

## Autenticazione e ruoli

Tutte le route sotto `/api` richiedono un token, tranne `POST /api/login` e
`POST /api/measurements`. Il token si ottiene dal login e va inviato in ogni
richiesta nell'header:

```text
Authorization: Bearer <accessToken>
```

Il controllo avviene lato server prima di eseguire l'operazione
([AuthInterceptor.java](../backend/src/main/java/it/energymonitor/backend/security/AuthInterceptor.java)),
non solo nascondendo le funzioni nell'interfaccia. Non usa Spring Security: è
un interceptor di Spring MVC che legge l'annotazione `@RequireRole` sui metodi
del controller.

| Status             | Quando                                             | Corpo                                                         |
| ------------------ | -------------------------------------------------- | ------------------------------------------------------------- |
| `401 Unauthorized` | header assente o senza schema `Bearer`             | `{ "errore": "autenticazione richiesta" }`                    |
| `401 Unauthorized` | token scaduto, manomesso o malformato              | `{ "errore": "token non valido o scaduto" }`                  |
| `403 Forbidden`    | token valido, ma il ruolo non è tra quelli ammessi | `{ "errore": "ruolo non autorizzato per questa operazione" }` |

I ruoli hanno nomi tecnici in inglese; nel dominio corrispondono agli attori di
[use-cases.md](./use-cases.md). Il token contiene un solo ruolo: il modello
dati ammette più ruoli per utente, ma questa versione ne assegna e ne verifica
uno.

| Nome tecnico    | Ruolo di dominio     |
| --------------- | -------------------- |
| `Administrator` | Amministratore       |
| `Manager`       | Responsabile         |
| `Operator`      | Operatore energetico |

Matrice dei permessi. È la stessa regola scritta nel codice con le annotazioni
`@RequireRole` di `BackendController` e verificata da `AuthApiTests`: se cambia
una, va cambiata l'altra.

| Endpoint                 | Senza token | Operatore (`Operator`) | Responsabile (`Manager`) | Amministratore (`Administrator`) |
| ------------------------ | ----------- | ---------------------- | ------------------------ | -------------------------------- |
| `POST /api/login`        | sì          | sì                     | sì                       | sì                               |
| `GET /api/simulators`    | no, `401`   | sì                     | sì                       | sì                               |
| `POST /api/simulators`   | no, `401`   | no, `403`              | no, `403`                | sì                               |
| `POST /api/user`         | no, `401`   | no, `403`              | no, `403`                | sì                               |
| `GET /api/roles`         | no, `401`   | no, `403`              | no, `403`                | sì                               |
| `POST /api/measurements` | sì          | sì                     | sì                       | sì                               |

Un endpoint nuovo sotto `/api` senza annotazione richiede comunque un token
valido e accetta qualsiasi ruolo.

`POST /api/measurements` è chiamato dal generatore di dati, che non è un
utente: resta fuori dal login. L'autenticazione della sorgente (token per
dispositivo) è un controllo separato, ancora da realizzare, descritto in
[architecture-v1.md](./architecture-v1.md).

Il token è un JWT firmato con HMAC-SHA256; contiene email, ruolo e scadenza.
Le variabili `JWT_SECRET`, `JWT_TTL_SECONDS`, `ADMIN_EMAIL` e `ADMIN_PASSWORD`
sono descritte in [configuration.md](./configuration.md).

All'avvio `data.sql` inserisce i tre ruoli, se mancano. Se `ADMIN_EMAIL` e
`ADMIN_PASSWORD` sono impostate e non esiste un utente con quella email, il
backend crea anche il primo amministratore: serve perché creare utenti richiede
già il ruolo `Administrator`. Le password sono salvate solo come hash BCrypt.

## Esiti di acquisizione e stato delle sorgenti

Ogni misura accettata o rifiutata produce una riga di log con esito, status,
metodo, percorso, `simulatorId` (se presente), IP del chiamante e, per i
rifiuti, il motivo:

```text
esito=ACCEPTED status=201 metodo=POST percorso=/api/measurements simulatorId=1 ip=127.0.0.1
esito=REJECTED status=400 metodo=POST percorso=/api/measurements simulatorId=1 ip=127.0.0.1 motivo="quantity è obbligatorio"
```

I log non contengono mai il corpo della richiesta, gli header o la query
string. In più, un filtro di Logback
([logback-spring.xml](../backend/src/main/resources/logback-spring.xml))
sostituisce con `***` i valori associati a `password`, `token`, `secret`,
`apiKey` e `Authorization`, sia nei messaggi sia negli stack trace.

Lo stato di ogni sorgente è salvato sul dispositivo e restituito da
`GET /api/simulators`, separato dallo stato generale della piattaforma:

| Campo               | Significato                                                                                 |
| ------------------- | ------------------------------------------------------------------------------------------- |
| `lastContactAt`     | Data/ora dell'ultimo invio ricevuto dalla sorgente, accettato o rifiutato; `null` se mai.   |
| `lastOutcome`       | Esito dell'ultimo invio: `ACCEPTED` o `REJECTED`; `null` se la sorgente non ha mai inviato. |
| `lastOutcomeReason` | Motivo dell'ultimo rifiuto; `null` se l'ultimo invio è stato accettato.                     |

Lo stato si aggiorna solo per i dispositivi registrati: un invio con
`simulatorId` inesistente, o con un JSON non leggibile da cui non si ricava la
sorgente, compare solo nei log.

Il campo `functioning` non fa parte dello stato operativo: vale `true` alla
registrazione e oggi non viene aggiornato dagli invii. Per sapere se una
sorgente sta inviando dati validi si usano `lastContactAt` e `lastOutcome`.

## Stato della piattaforma

Lo stato generale della piattaforma è esposto da un endpoint separato, fuori
dal percorso base `/api`:

| Endpoint               | Risponde                                                                                                                                     |
| ---------------------- | -------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /actuator/health` | `200 OK` con `{ "status": "UP" }` se backend e database sono raggiungibili, altrimenti `503 Service Unavailable` con `{ "status": "DOWN" }`. |

La risposta non contiene dettagli (tipo di database, componenti, configurazione)
e nessun altro endpoint di Actuator è esposto. Le due informazioni restano
distinte: un dispositivo con `lastOutcome: REJECTED` non rende la piattaforma
`DOWN`, e una piattaforma `UP` non implica che tutte le sorgenti inviino dati
validi.

## Persistenza e schema

Spring Boot/Hibernate crea e aggiorna le tabelle PostgreSQL in base alle
entità JPA all'avvio (`spring.jpa.hibernate.ddl-auto=update`). Non occorre
applicare manualmente uno script SQL; il database PostgreSQL deve essere
disponibile e configurato prima di avviare il backend.

## Endpoint

### `POST /api/simulators`

Registra un dispositivo che può inviare misure. Richiede il ruolo
`Administrator`. La rotta mantiene il nome
legacy `/simulators` per compatibilità con il contratto v0.1; la route
proposta per la v1 è `POST /api/v1/devices`.

**Corpo della richiesta**

```json
{ "ipAddress": "192.168.1.10", "macAddress": "AA:BB:CC:DD:EE:FF" }
```

Entrambi i campi sono **obbligatori**. `ipAddress` deve essere un indirizzo
IPv4 dotted-decimal valido (es. `192.168.1.10`); `macAddress` deve essere un
indirizzo MAC valido a 6 ottetti esadecimali separati da `:` o `-`
(es. `AA:BB:CC:DD:EE:FF`, case-insensitive). Il MAC viene salvato e
restituito in forma canonica, maiuscolo con `:`: `aa-bb-cc-dd-ee-ff` diventa
`AA:BB:CC:DD:EE:FF`. IP e MAC devono essere univoci tra i dispositivi
registrati, e il controllo sul MAC confronta la forma canonica
([bug-report-01](bug-report-01.md)).

**Risposte**

| Status                       | Quando                      | Corpo (esempio)                                                                                                                                                           |
| ---------------------------- | --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `201 Created`                | dispositivo registrato      | `{ "id": 1, "ipAddress": "192.168.1.10", "macAddress": "AA:BB:CC:DD:EE:FF", "functioning": true, "lastContactAt": null, "lastOutcome": null, "lastOutcomeReason": null }` |
| `400 Bad Request`            | corpo JSON non valido       | `{ "errore": "richiesta non valida o incompleta" }`                                                                                                                       |
| `415 Unsupported Media Type` | il Content-Type non è JSON  | `{ "errore": "Content-Type deve essere application/json" }`                                                                                                               |
| `409 Conflict`               | IP o MAC già registrato     | `{ "errore": "sensore già registrato con ipAddress: 192.168.1.10" }`                                                                                                      |
| `422 Unprocessable Content`  | campi mancanti o malformati | `{ "errore": "richiesta non valida: ...", "campi": { "ipAddress": "...", "macAddress": "..." } }`                                                                         |

### `GET /api/simulators`

Elenca i dispositivi registrati. Richiede un utente autenticato, con
qualsiasi ruolo. La route proposta per la v1 è
`GET /api/v1/devices`.

**Risposte**

| Status   | Quando                           | Corpo (esempio)                                                                                                                                                                                                          |
| -------- | -------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `200 OK` | elenco disponibile (anche vuoto) | `[{ "id": 1, "ipAddress": "192.168.1.10", "macAddress": "AA:BB:CC:DD:EE:FF", "functioning": true, "lastContactAt": "2026-10-14T09:00:01Z", "lastOutcome": "REJECTED", "lastOutcomeReason": "quantity è obbligatorio" }]` |

I campi `lastContactAt`, `lastOutcome` e `lastOutcomeReason` sono descritti in
[Esiti di acquisizione e stato delle sorgenti](#esiti-di-acquisizione-e-stato-delle-sorgenti).

### `POST /api/measurements`

Acquisisce e persiste una misura inviata per un dispositivo registrato.
Il campo v0.1 `simulatorId` identifica il dispositivo; nella proposta v1 si
chiama `deviceId`.

**Corpo della richiesta**

```json
{
    "simulatorId": 1,
    "quantity": "temperatura",
    "value": 21.5,
    "unit": "°C",
    "measuredAt": "2026-10-14T09:00:00Z"
}
```

`measuredAt` è facoltativo. `quantity` può contenere al massimo 100 caratteri,
`unit` al massimo 32.

**Risposte**

| Status                       | Quando                                                                         | Corpo (esempio)                                                                                                               |
| ---------------------------- | ------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------- |
| `201 Created`                | misura valida registrata                                                       | `{ "id": 1, "simulatorId": 1, "quantity": "temperatura", "value": 21.5, "unit": "°C", "measuredAt": "2026-10-14T09:00:00Z" }` |
| `400 Bad Request`            | campo obbligatorio mancante, troppo lungo, valore non finito o JSON non valido | `{ "errore": "quantity è obbligatorio" }`                                                                                     |
| `422 Unprocessable Content`  | richiesta corretta ma riferita a un dispositivo non registrato                 | `{ "errore": "simulatore non trovato: 99" }`                                                                                  |
| `415 Unsupported Media Type` | il Content-Type non è JSON                                                     | `{ "errore": "Content-Type deve essere application/json" }`                                                                   |

### `POST /api/login`

Verifica email e password e restituisce il token. Non richiede autenticazione.

**Corpo della richiesta**

```json
{ "email": "admin@example.com", "password": "..." }
```

**Risposte**

| Status             | Quando                                              | Corpo (esempio)                                                                                             |
| ------------------ | --------------------------------------------------- | ----------------------------------------------------------------------------------------------------------- |
| `200 OK`           | credenziali corrette                                | `{ "accessToken": "eyJ...", "tokenType": "Bearer", "email": "admin@example.com", "role": "Administrator" }` |
| `401 Unauthorized` | email sconosciuta, password errata o campi mancanti | `{ "errore": "Email o password errati" }`                                                                   |

Il messaggio del `401` è lo stesso in tutti i casi, per non rivelare quali
email sono registrate.

### `POST /api/user`

Crea un utente e gli assegna un ruolo. Richiede il ruolo `Administrator`.

**Corpo della richiesta**

```json
{
    "nome": "Mario",
    "cognome": "Rossi",
    "email": "mario.rossi@example.com",
    "password": "...",
    "roleId": 3
}
```

Tutti i campi sono obbligatori. `roleId` è l'`id` di un ruolo restituito da
`GET /api/roles`. La password viene salvata solo come hash BCrypt.

**Risposte**

| Status                      | Quando                            | Corpo (esempio)                                                                                                                             |
| --------------------------- | --------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------- |
| `201 Created`               | utente creato                     | `{ "user": { "Id": 2, "nome": "Mario", "cognome": "Rossi", "email": "mario.rossi@example.com" }, "role": { "id": 3, "name": "Operator" } }` |
| `401` / `403`               | token assente o ruolo non ammesso | vedi [Autenticazione e ruoli](#autenticazione-e-ruoli)                                                                                      |
| `409 Conflict`              | email già registrata              | `{ "errore": "risorsa già presente o in conflitto con i dati esistenti" }`                                                                  |
| `422 Unprocessable Content` | un campo obbligatorio manca       | `{ "errore": "richiesta non valida: ...", "campi": { "email": "..." } }`                                                                    |

La risposta non contiene mai la password né il suo hash.

Limiti noti di questa versione: un `roleId` inesistente restituisce `500`
invece di un errore `4xx`; formato dell'email e lunghezza della password non
sono controllati dal backend.

### `GET /api/roles`

Elenca i ruoli assegnabili. Richiede il ruolo `Administrator`.

**Risposte**

| Status        | Quando                            | Corpo (esempio)                                                                                           |
| ------------- | --------------------------------- | --------------------------------------------------------------------------------------------------------- |
| `200 OK`      | elenco disponibile                | `[{ "id": 1, "name": "Administrator" }, { "id": 2, "name": "Manager" }, { "id": 3, "name": "Operator" }]` |
| `401` / `403` | token assente o ruolo non ammesso | vedi [Autenticazione e ruoli](#autenticazione-e-ruoli)                                                    |

## Test collegati

> `POST /api/simulators`, `GET /api/simulators` e `POST /api/measurements` →
> [MeasurementApiTests.java](../backend/src/test/java/it/energymonitor/backend/MeasurementApiTests.java):
> acquisizione da più dispositivi, riuso della grandezza, dispositivo inesistente
> (`422`), registrazione con IP/MAC mancanti o malformati (`422`) o già
> registrati (`409`), richiesta non valida, campi troppo lunghi, JSON malformato, stato
> dell'ultimo invio per ogni sorgente, log di esito senza corpo della richiesta e
> mascheramento dei segreti in messaggi e stack trace.
>
> Filtro di mascheramento →
> [SensitiveDataMaskingConverterTests.java](../backend/src/test/java/it/energymonitor/backend/logging/SensitiveDataMaskingConverterTests.java).
>
> `GET /actuator/health` →
> [PlatformHealthTests.java](../backend/src/test/java/it/energymonitor/backend/PlatformHealthTests.java):
> stato `UP` senza dettagli sui componenti e nessun altro endpoint Actuator
> esposto (`/actuator/env`, `/actuator/beans` → `404`).
>
> Login, ruoli e protezione degli endpoint →
> [AuthApiTests.java](../backend/src/integrationTest/java/it/energymonitor/backend/AuthApiTests.java):
> `401` senza token o con token non valido, `403` con ruolo non ammesso,
> registrazione dispositivo e gestione utenti solo per `Administrator`,
> password salvata come hash BCrypt, email duplicata (`409`), acquisizione
> misure fuori dal login.
> [AuthInterceptorTests.java](../backend/src/test/java/it/energymonitor/backend/security/AuthInterceptorTests.java)
> e
> [JwtServiceTests.java](../backend/src/test/java/it/energymonitor/backend/service/JwtServiceTests.java):
> token scaduto o manomesso, segreto troppo corto.

Il testo di errore `simulatore non trovato` è mantenuto perché fa parte del
comportamento implementato dall'API v0.1; non indica un'entità distinta nel
modello di dominio.
