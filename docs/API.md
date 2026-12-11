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

Consultazione filtrata, edifici e gruppi, soglie, anomalie, dashboard, stato
delle sorgenti e spiegazione delle anomalie sono implementati con le route
descritte in questo documento, sotto `/api` (senza il prefisso `/api/v1`
proposto in [architecture-v1.md](./architecture-v1.md)). Il passaggio ai nomi
v1 (`devices`, `deviceId`, invio a batch) resta una proposta.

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

Il campo `functioning` indica se il dispositivo è attivo: `false` dopo una
disattivazione ([`PUT /api/simulators/{id}/functioning`](#put-apisimulatorsidfunctioning)),
non per effetto degli invii. Per sapere se una sorgente sta inviando dati
validi si usano `lastContactAt` e `lastOutcome`.

Lo stato di raggiungibilità calcolato (online, offline, mai visto, disattivato) è restituito da
[`GET /api/sources/status`](#get-apisourcesstatus).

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

Per lo stato per singola sorgente si usa `GET /api/sources/status`: con la piattaforma `UP` una
sorgente può essere `OFFLINE`; con la piattaforma giù l'endpoint non risponde affatto.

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

`buildingId` e `groupId` indicano edificio e gruppo assegnati (`null` se non
assegnato, vedi [`PUT /api/simulators/{id}/assignment`](#put-apisimulatorsidassignment)).
I campi `lastContactAt`, `lastOutcome` e `lastOutcomeReason` sono descritti in
[Esiti di acquisizione e stato delle sorgenti](#esiti-di-acquisizione-e-stato-delle-sorgenti).

### `GET /api/sources/status`

Restituisce lo stato di raggiungibilità di ogni sorgente (dispositivo registrato), calcolato
dall'ultimo contatto. Serve a distinguere un dispositivo non raggiungibile da un problema generale
della piattaforma: lo stato della piattaforma resta su `GET /actuator/health`. Se questo endpoint
risponde, il backend e il database sono attivi.

Ruolo previsto con l'RBAC: **Amministratore** o **Responsabile**.

**Parametri**: nessuno. **Corpo**: nessuno.

Lo stato di ogni sorgente segue queste regole, nell'ordine:

| Stato        | Quando                                                                                    |
| ------------ | ----------------------------------------------------------------------------------------- |
| `DISABLED`   | il dispositivo è disattivato (`functioning=false`): l'assenza di dati è attesa            |
| `NEVER_SEEN` | il dispositivo non ha mai contattato il backend (`lastContactAt` è `null`)                |
| `OFFLINE`    | l'ultimo contatto è più vecchio di `SOURCE_OFFLINE_AFTER_SECONDS` (default 300 secondi)   |
| `ONLINE`     | l'ultimo contatto è entro la soglia (un contatto esattamente alla soglia è ancora online) |

Un dispositivo che invia misure **rifiutate** ma recenti è raggiungibile, quindi `ONLINE`: il motivo
del rifiuto resta in `lastOutcome` e `lastOutcomeReason`.

**Risposte**

| Status                          | Quando                                                                                                             | Corpo (esempio)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| ------------------------------- | ------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `200 OK`                        | riepilogo disponibile (anche con elenco vuoto)                                                                     | `{ "checkedAt": "2026-12-03T10:00:00Z", "offlineAfterSeconds": 300, "online": 1, "offline": 0, "neverSeen": 1, "disabled": 0, "sources": [{ "simulatorId": 1, "ipAddress": "192.168.1.10", "macAddress": "AA:BB:CC:DD:EE:FF", "buildingId": 1, "groupId": null, "status": "ONLINE", "lastContactAt": "2026-12-03T09:59:50Z", "lastOutcome": "REJECTED", "lastOutcomeReason": "quantity è obbligatorio", "secondsSinceLastContact": 10 }, { "simulatorId": 2, "ipAddress": "192.168.1.11", "macAddress": "AA:BB:CC:DD:EE:01", "buildingId": null, "groupId": null, "status": "NEVER_SEEN", "lastContactAt": null, "lastOutcome": null, "lastOutcomeReason": null, "secondsSinceLastContact": null }] }` |
| `500`, `503` o nessuna risposta | backend o database non disponibili (database giù: `500` con `errore interno del server`; `503` da Ingress o probe) | problema della **piattaforma**, non delle sorgenti: verificare `GET /actuator/health`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  |

| Campo                     | Significato                                                               |
| ------------------------- | ------------------------------------------------------------------------- |
| `checkedAt`               | istante (UTC) in cui è stato calcolato lo stato                           |
| `offlineAfterSeconds`     | soglia in secondi oltre la quale una sorgente è offline                   |
| `online` … `disabled`     | numero di sorgenti per stato                                              |
| `sources`                 | stato di ogni sorgente, ordinate per `simulatorId`                        |
| `secondsSinceLastContact` | secondi trascorsi dall'ultimo contatto a `checkedAt`; `null` se mai visto |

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

| Status                       | Quando                                                                                                  | Corpo (esempio)                                                                                                               |
| ---------------------------- | ------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| `201 Created`                | misura valida registrata                                                                                | `{ "id": 1, "simulatorId": 1, "quantity": "temperatura", "value": 21.5, "unit": "°C", "measuredAt": "2026-10-14T09:00:00Z" }` |
| `400 Bad Request`            | campo obbligatorio mancante, troppo lungo, valore non finito, JSON non valido o dispositivo disattivato | `{ "errore": "quantity è obbligatorio" }`                                                                                     |
| `422 Unprocessable Content`  | richiesta corretta ma riferita a un dispositivo non registrato                                          | `{ "errore": "simulatore non trovato: 99" }`                                                                                  |
| `415 Unsupported Media Type` | il Content-Type non è JSON                                                                              | `{ "errore": "Content-Type deve essere application/json" }`                                                                   |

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

### `GET /api/measurements`

Storico delle misure filtrato, per tabelle e grafici. Tutti i parametri sono facoltativi
e si combinano in AND; senza parametri restituisce le misure più recenti di tutti i
dispositivi (entro il limite). Ruolo previsto con l'RBAC: Operatore energetico.

**Parametri (query string)**

| Parametro     | Tipo              | Descrizione                                                                                     |
| ------------- | ----------------- | ----------------------------------------------------------------------------------------------- |
| `simulatorId` | intero            | solo le misure del dispositivo                                                                  |
| `buildingId`  | intero            | solo i dispositivi assegnati all'edificio                                                       |
| `groupId`     | intero            | solo i dispositivi assegnati al gruppo                                                          |
| `quantity`    | testo             | nome della grandezza, senza distinzione maiuscole/minuscole (es. `power`, `energy_consumption`) |
| `from`        | data/ora ISO 8601 | misure con `measuredAt` ≥ `from` (es. `2026-01-10T08:00:00Z`)                                   |
| `to`          | data/ora ISO 8601 | misure con `measuredAt` ≤ `to`                                                                  |
| `limit`       | intero 1..10000   | numero massimo di misure; default `1000`                                                        |

Se le misure che rispettano i filtri sono più di `limit`, vengono restituite **le più
recenti**. Il risultato è sempre ordinato per `measuredAt` **crescente** (a parità di
istante, per `id`). Una grandezza sconosciuta restituisce una lista vuota.

**Esempio**: `GET /api/measurements?buildingId=1&quantity=power&from=2026-01-10T00:00:00Z&limit=100`

**Risposte**

| Status                      | Quando                                                                | Corpo (esempio)                                                                                                                                                                                                                                  |
| --------------------------- | --------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `200 OK`                    | misure trovate (anche lista vuota)                                    | `[{ "id": 10, "simulatorId": 1, "quantity": "power", "value": 1.5, "unit": "kW", "measuredAt": "2026-01-10T09:00:00Z" }, { "id": 12, "simulatorId": 1, "quantity": "power", "value": 2.0, "unit": "kW", "measuredAt": "2026-01-10T10:00:00Z" }]` |
| `400 Bad Request`           | `from` successivo a `to`                                              | `{ "errore": "from non può essere successivo a to" }`                                                                                                                                                                                            |
| `400 Bad Request`           | `limit` fuori da 1..10000                                             | `{ "errore": "limit deve essere compreso tra 1 e 10000" }`                                                                                                                                                                                       |
| `400 Bad Request`           | parametro di tipo sbagliato (es. `from=ieri`, `buildingId=abc`)       | `{ "errore": "richiesta non valida o incompleta" }`                                                                                                                                                                                              |
| `422 Unprocessable Content` | `simulatorId`, `buildingId` o `groupId` non corrispondono a un record | `{ "errore": "edificio non trovato: 99" }`                                                                                                                                                                                                       |

### `GET /api/measurements/latest`

Ultimo valore per ogni coppia (dispositivo, grandezza), per la vista "valori più
recenti". Filtri facoltativi `simulatorId`, `buildingId`, `groupId` (stesso significato
dello storico). Risultato ordinato per dispositivo e poi per nome della grandezza. Se due
misure della stessa coppia hanno lo stesso `measuredAt` massimo, resta quella registrata
per ultima (`id` maggiore). Ruolo previsto con l'RBAC: Operatore energetico.

**Esempio**: `GET /api/measurements/latest?groupId=2`

**Risposte**

| Status                      | Quando                                                                | Corpo (esempio)                                                                                                                                                                                                                                          |
| --------------------------- | --------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `200 OK`                    | valori trovati (anche lista vuota)                                    | `[{ "id": 12, "simulatorId": 1, "quantity": "power", "value": 2.0, "unit": "kW", "measuredAt": "2026-01-10T10:00:00Z" }, { "id": 11, "simulatorId": 1, "quantity": "temperature", "value": 20.5, "unit": "Cel", "measuredAt": "2026-01-10T09:00:00Z" }]` |
| `400 Bad Request`           | parametro di tipo sbagliato                                           | `{ "errore": "richiesta non valida o incompleta" }`                                                                                                                                                                                                      |
| `422 Unprocessable Content` | `simulatorId`, `buildingId` o `groupId` non corrispondono a un record | `{ "errore": "dispositivo non trovato: 99" }`                                                                                                                                                                                                            |

### Autore delle modifiche: header `X-Autore`

Le richieste che modificano una configurazione (edifici, gruppi, assegnazione
e attivazione dei dispositivi, soglie, presa visione delle anomalie)
accettano l'header facoltativo
`X-Autore` con il nome di chi fa la modifica. Il valore finisce nel registro
delle modifiche ([`GET /api/audit`](#get-apiaudit)); se manca, l'autore è
`anonimo`. È una soluzione temporanea: con l'autenticazione (RBAC) l'autore
sarà preso dal token dell'utente e l'header non servirà più.

### `POST /api/buildings`

Registra un edificio. Ruolo previsto con l'RBAC: Amministratore.

```json
{ "name": "Sede nord", "address": "Via Roma 1, Trento" }
```

`name` è obbligatorio (massimo 100 caratteri) e univoco senza distinzione tra
maiuscole e minuscole; `address` è facoltativo (massimo 200 caratteri).

| Status                      | Quando                       | Corpo (esempio)                                                         |
| --------------------------- | ---------------------------- | ----------------------------------------------------------------------- |
| `201 Created`               | edificio registrato          | `{ "id": 1, "name": "Sede nord", "address": "Via Roma 1, Trento" }`     |
| `409 Conflict`              | nome già usato               | `{ "errore": "edificio già registrato con nome: Sede nord" }`           |
| `422 Unprocessable Content` | nome mancante o troppo lungo | `{ "errore": "richiesta non valida: ...", "campi": { "name": "..." } }` |

### `GET /api/buildings`

Elenca gli edifici in ordine alfabetico: `200 OK` con
`[{ "id": 1, "name": "Sede nord", "address": "Via Roma 1, Trento" }]`.

### `POST /api/groups` e `GET /api/groups`

Registra ed elenca i **gruppi di dispositivi** (per esempio
"Climatizzazione"), indipendenti dall'edificio: la dashboard può riassumere
per edificio o per gruppo. Corpo `{ "name": "Climatizzazione" }`, stesse regole
e stessi codici di `POST /api/buildings`. Ruolo previsto: Amministratore.

### `PUT /api/simulators/{id}/assignment`

Assegna un dispositivo a un edificio e/o a un gruppo. Un valore `null` toglie
l'assegnazione. Ruolo previsto: Amministratore.

```json
{ "buildingId": 1, "groupId": 2 }
```

| Status                      | Quando                        | Corpo (esempio)                                      |
| --------------------------- | ----------------------------- | ---------------------------------------------------- |
| `200 OK`                    | assegnazione salvata          | dispositivo aggiornato, con `buildingId` e `groupId` |
| `404 Not Found`             | dispositivo inesistente       | `{ "errore": "simulatore non trovato: 99" }`         |
| `422 Unprocessable Content` | edificio o gruppo inesistente | `{ "errore": "edificio non trovato: 99" }`           |

### `PUT /api/simulators/{id}/functioning`

Attiva o disattiva un dispositivo con `{ "functioning": false }`. Un
dispositivo **disattivato** non accetta nuove misure
(`POST /api/measurements` → `400` con `dispositivo disattivato`), ma il suo
storico resta intatto e consultabile. Ruolo previsto: Amministratore.

| Status                      | Quando                  | Corpo (esempio)                                                                 |
| --------------------------- | ----------------------- | ------------------------------------------------------------------------------- |
| `200 OK`                    | stato aggiornato        | dispositivo aggiornato con `functioning`                                        |
| `404 Not Found`             | dispositivo inesistente | `{ "errore": "simulatore non trovato: 99" }`                                    |
| `422 Unprocessable Content` | `functioning` mancante  | `{ "errore": "...", "campi": { "functioning": "functioning è obbligatorio" } }` |

### `POST /api/thresholds`

Crea una soglia su una grandezza. Ruolo previsto con l'RBAC: **Responsabile**. L'autore della
modifica arriva dall'header facoltativo `X-Autore` (senza header: `anonimo`); dopo l'RBAC sarà
preso dal token. Ogni creazione è registrata nell'audit (`entityType=soglia`, azione `creazione`).

**Corpo della richiesta**

```json
{
    "quantity": "power",
    "scopeType": "BUILDING",
    "scopeId": 3,
    "minValue": null,
    "maxValue": 5.0,
    "active": true
}
```

| Campo       | Obbligatorio | Regola                                                                                                      |
| ----------- | ------------ | ----------------------------------------------------------------------------------------------------------- |
| `quantity`  | sì           | max 100 caratteri; salvata in minuscolo e senza spazi ai lati (`" Power "` → `"power"`)                     |
| `scopeType` | sì           | `ALL` (tutti i dispositivi), `BUILDING` (edificio), `DEVICE` (dispositivo)                                  |
| `scopeId`   | dipende      | id dell'edificio (`BUILDING`) o del dispositivo (`DEVICE`), obbligatorio; deve essere **assente** con `ALL` |
| `minValue`  | almeno uno   | numero finito; se presenti entrambi, `minValue < maxValue`                                                  |
| `maxValue`  | almeno uno   | numero finito                                                                                               |
| `active`    | no           | assente o `null` = `true`                                                                                   |

Una misura **supera** la soglia se il valore è strettamente minore di `minValue` o strettamente
maggiore di `maxValue`; un valore uguale al limite non è un superamento
([domande-cliente.md](./domande-cliente.md), domanda 6).

**Risposte**

| Status                       | Quando                                                               | Corpo (esempio)                                                                                                                                                                                        |
| ---------------------------- | -------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `201 Created`                | soglia creata                                                        | `{ "id": 1, "quantity": "power", "scopeType": "BUILDING", "scopeId": 3, "minValue": null, "maxValue": 5.0, "active": true, "createdAt": "2026-12-03T09:00:00Z", "updatedAt": "2026-12-03T09:00:00Z" }` |
| `400 Bad Request`            | limiti o ambito incoerenti, `scopeType` sconosciuto, JSON non valido | `{ "errore": "minValue deve essere minore di maxValue" }`                                                                                                                                              |
| `422 Unprocessable Content`  | `quantity` o `scopeType` mancanti/troppo lunghi                      | `{ "errore": "richiesta non valida: ...", "campi": { "quantity": "quantity è obbligatorio" } }`                                                                                                        |
| `422 Unprocessable Content`  | `scopeId` di un edificio o dispositivo inesistente                   | `{ "errore": "edificio non trovato: 99" }`                                                                                                                                                             |
| `415 Unsupported Media Type` | il Content-Type non è JSON                                           | `{ "errore": "Content-Type deve essere application/json" }`                                                                                                                                            |

Messaggi `400` possibili: `indicare almeno uno tra minValue e maxValue`,
`minValue deve essere un numero finito`, `maxValue deve essere un numero finito`,
`minValue deve essere minore di maxValue`, `scopeId è obbligatorio per l'ambito BUILDING`
(o `DEVICE`), `scopeId non va indicato per l'ambito ALL`.

### `PUT /api/thresholds/{id}`

Modifica una soglia: stesso corpo e stesse regole di `POST`. Ruolo previsto: **Responsabile**.
Non esiste `DELETE`: una soglia si disattiva con `"active": false` e resta nello storico.
Ogni modifica è registrata nell'audit (azione `modifica`) con valore prima e dopo, per esempio
`grandezza=power, ambito=BUILDING 3, min=null, max=5.0, attiva=true`.

| Status                      | Quando                                 | Corpo (esempio)                                            |
| --------------------------- | -------------------------------------- | ---------------------------------------------------------- |
| `200 OK`                    | soglia aggiornata                      | come `201` di `POST`, con `updatedAt` aggiornato           |
| `400 Bad Request`           | come `POST`                            | `{ "errore": "scopeId non va indicato per l'ambito ALL" }` |
| `404 Not Found`             | `id` inesistente                       | `{ "errore": "soglia non trovata: 99" }`                   |
| `422 Unprocessable Content` | campi mancanti o `scopeId` inesistente | `{ "errore": "dispositivo non trovato: 99" }`              |

### `GET /api/thresholds`

Elenca le soglie ordinate per `id`. Parametro facoltativo `active` (`true`/`false`) per vedere
solo le soglie attive o disattivate. Ruolo previsto: **Operatore energetico** (consultazione).

| Status   | Quando                           | Corpo (esempio)                                                                                                                   |
| -------- | -------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| `200 OK` | elenco disponibile (anche vuoto) | `[{ "id": 1, "quantity": "power", "scopeType": "ALL", "scopeId": null, "minValue": 1.0, "maxValue": 8.0, "active": false, ... }]` |

### `GET /api/thresholds/{id}`

Restituisce una soglia. Ruolo previsto: **Operatore energetico**.

| Status          | Quando           | Corpo (esempio)                          |
| --------------- | ---------------- | ---------------------------------------- |
| `200 OK`        | soglia trovata   | come `201` di `POST`                     |
| `404 Not Found` | `id` inesistente | `{ "errore": "soglia non trovata: 99" }` |

Lo storico delle modifiche si consulta con `GET /api/audit?entityType=soglia`.

### Anomalie: generazione automatica

Ogni misura **accettata** da `POST /api/measurements` viene confrontata, nella
stessa transazione dell'acquisizione, con le soglie **attive** che valgono per
lei (stessa grandezza; ambito `ALL`, oppure `DEVICE` del dispositivo, oppure
`BUILDING` dell'edificio a cui il dispositivo è assegnato). Per ogni soglia
violata nasce un'anomalia collegata alla misura e alla soglia: una misura può
quindi generare più anomalie. Una soglia è violata se il valore è
**strettamente** minore del minimo o **strettamente** maggiore del massimo; un
valore uguale al limite non genera anomalie. La misura originale non viene mai
modificata e la risposta di `POST /api/measurements` resta la stessa.

Esempio: con la soglia
`{ "quantity": "power", "scopeType": "ALL", "maxValue": 5 }` (id 7), la misura

```json
{
    "simulatorId": 3,
    "quantity": "power",
    "value": 7.5,
    "unit": "kW",
    "measuredAt": "2026-12-03T08:01:00Z"
}
```

viene salvata (`201`) e genera l'anomalia:

```json
{
    "id": 12,
    "measurementId": 40,
    "simulatorId": 3,
    "buildingId": 1,
    "thresholdId": 7,
    "quantity": "power",
    "measuredValue": 7.5,
    "unit": "kW",
    "limitValue": 5.0,
    "type": "ABOVE_MAX",
    "occurredAt": "2026-12-03T08:01:00Z",
    "createdAt": "2026-12-03T08:01:02Z",
    "acknowledged": false,
    "acknowledgedBy": null,
    "acknowledgedAt": null
}
```

`type` vale `ABOVE_MAX` (sopra il massimo) o `BELOW_MIN` (sotto il minimo);
`limitValue` è il limite superato, copiato al momento della generazione (se la
soglia viene modificata dopo, l'anomalia mostra ancora il limite originale).
`occurredAt` è l'istante della misura, `createdAt` quello di generazione.
`buildingId` è l'edificio a cui il dispositivo è assegnato al momento della
consultazione (`null` se non assegnato). Il backend scrive nel log
`anomalia generata id=... simulatorId=... grandezza=... valore=... limite=...`.

### `GET /api/anomalies`

Elenca le anomalie dalla più recente (`occurredAt` decrescente). Ruolo
previsto con l'RBAC: Operatore energetico.

| Parametro     | Obbligatorio | Significato                                                                        |
| ------------- | ------------ | ---------------------------------------------------------------------------------- |
| `status`      | no           | `open` (da gestire), `acknowledged` (prese in visione), `all` (predefinito)        |
| `simulatorId` | no           | solo le anomalie di un dispositivo                                                 |
| `buildingId`  | no           | solo le anomalie dei dispositivi assegnati a un edificio                           |
| `from`, `to`  | no           | intervallo su `occurredAt`, ISO-8601 (es. `2026-12-03T08:00:00Z`), estremi inclusi |

| Status                      | Quando                                         | Corpo (esempio)                                                      |
| --------------------------- | ---------------------------------------------- | -------------------------------------------------------------------- |
| `200 OK`                    | sempre, anche senza risultati                  | `[ { "id": 12, "type": "ABOVE_MAX", ... } ]`                         |
| `400 Bad Request`           | `status` non valido o `from` successivo a `to` | `{ "errore": "status deve essere uno tra open, acknowledged, all" }` |
| `422 Unprocessable Content` | dispositivo o edificio inesistente             | `{ "errore": "edificio non trovato: 99" }`                           |

### `GET /api/anomalies/{id}`

Una singola anomalia. Ruolo previsto: Operatore energetico.

| Status          | Quando               | Corpo (esempio)                            |
| --------------- | -------------------- | ------------------------------------------ |
| `200 OK`        | anomalia trovata     | anomalia come nell'esempio sopra           |
| `404 Not Found` | anomalia inesistente | `{ "errore": "anomalia non trovata: 99" }` |

### `GET /api/anomalies/{id}/explanation`

Breve spiegazione testuale (2–4 frasi in italiano) di un'anomalia, di supporto all'operatore.
Ruolo previsto: **Operatore energetico**. È calcolata a ogni richiesta: **non viene salvata** e
**non modifica** misure, soglie o anomalie.

- **Sempre disponibile: spiegazione a regole** (`source: "regole"`). Usa l'anomalia e le ultime
  24 misure dello stesso dispositivo e grandezza fino all'istante dell'anomalia: scostamento dal
  limite (assoluto e in %), andamento precedente (in salita / in discesa / stabile, confronto tra
  la media della prima e della seconda metà, tolleranza 5%), quante misure precedenti superavano
  già il limite (episodio isolato o persistente). Chiude con "Spiegazione di supporto: non
  modifica dati né soglie."
- **Facoltativa: spiegazione con AI** (`source: "ai"`, `model` valorizzato), solo se è
  configurata `ANTHROPIC_API_KEY`. Al servizio esterno vanno solo dati derivati (grandezza, unità,
  valore, limite, tipo, istante, serie dei valori recenti con orario, spiegazione a regole): mai
  IP, MAC, nomi o altri identificativi. Per qualsiasi problema (errore, timeout, rifiuto, testo
  vuoto) la risposta è comunque `200` con la spiegazione a regole. La spiegazione AI di
  un'anomalia resta in memoria nel backend (fino a 500 anomalie, si perde al riavvio): le
  richieste successive per la stessa anomalia non rifanno la chiamata a pagamento.

| Status          | Quando             | Corpo (esempio)                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| --------------- | ------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `200 OK`        | spiegazione pronta | `{ "anomalyId": 11, "text": "Il 03/12/2026 08:00 UTC la grandezza power ha registrato 7,5 kW, oltre il massimo consentito di 5 kW: lo scostamento è di 2,5 kW (50%). Nelle 2 misure precedenti l'andamento era in salita (media da 4 kW a 4,5 kW). Nessuna delle 2 misure precedenti superava il limite: si tratta di un episodio isolato. Spiegazione di supporto: non modifica dati né soglie.", "source": "regole", "model": null, "generatedAt": "2026-12-03T09:00:00Z" }` |
| `200 OK`        | con AI configurata | `{ "anomalyId": 11, "text": "...", "source": "ai", "model": "claude-opus-5-5", "generatedAt": "2026-12-03T09:00:00Z" }`                                                                                                                                                                                                                                                                                                                                                        |
| `404 Not Found` | `id` inesistente   | `{ "errore": "anomalia non trovata: 99" }`                                                                                                                                                                                                                                                                                                                                                                                                                                     |

### `POST /api/anomalies/{id}/acknowledgement`

Registra la **presa visione** di un'anomalia. Nessun corpo; l'autore arriva
dall'header facoltativo `X-Autore` (se manca: `anonimo`), l'istante è quello
del server. La misura e la soglia collegate non vengono modificate. La presa
visione compare nel registro delle modifiche (`GET /api/audit?entityType=anomalia`,
azione `presa visione`, prima `presa in visione=no`, dopo `presa in visione=sì`).
Ruolo previsto: Operatore energetico; con l'RBAC l'autore sarà l'utente del token.

| Status          | Quando                        | Corpo (esempio)                                                                                                     |
| --------------- | ----------------------------- | ------------------------------------------------------------------------------------------------------------------- |
| `200 OK`        | presa visione registrata      | anomalia con `"acknowledged": true`, `"acknowledgedBy": "giulia.verdi"`, `"acknowledgedAt": "2026-12-03T09:00:00Z"` |
| `404 Not Found` | anomalia inesistente          | `{ "errore": "anomalia non trovata: 99" }`                                                                          |
| `409 Conflict`  | anomalia già presa in visione | `{ "errore": "anomalia già presa in visione da giulia.verdi il 2026-12-03T09:00:00Z" }`                             |

### `GET /api/dashboard/scopes`

Ambiti selezionabili nella dashboard di sintesi: tutti gli edifici e tutti i gruppi di
dispositivi, ciascuno ordinato per nome, con il tipo (`building` o `group`). Ruolo previsto con
l'RBAC: Responsabile (indicatori aggregati) e Operatore energetico (consultazione).

**Risposte**

| Status   | Quando                     | Corpo (esempio)                                                                                                                                |
| -------- | -------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- |
| `200 OK` | sempre (anche liste vuote) | `{ "buildings": [{ "id": 1, "name": "Sede nord", "type": "building" }], "groups": [{ "id": 2, "name": "Climatizzazione", "type": "group" }] }` |

### `GET /api/dashboard`

Vista sintetica di un edificio o di un gruppo di dispositivi: indicatori aggregati, trend orario
della potenza, anomalie recenti e freschezza dei dati. Sola lettura. Ruolo previsto con l'RBAC:
Responsabile (indicatori aggregati) e Operatore energetico (consultazione).

**Parametri (query string)**

| Parametro   | Tipo   | Obbligatorio | Descrizione                                                       |
| ----------- | ------ | ------------ | ----------------------------------------------------------------- |
| `scopeType` | testo  | sì           | `building` oppure `group` (senza distinzione maiuscole/minuscole) |
| `scopeId`   | intero | sì           | id dell'edificio o del gruppo                                     |

I **dispositivi dell'ambito** sono quelli assegnati all'edificio (o al gruppo) indicato.

**Contenuto della risposta**

| Campo           | Significato                                                                                                                                                                                                           |
| --------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `kpis`          | cinque indicatori sempre nello stesso ordine (vedi sotto); `value` è un numero, un testo o `null` se non ci sono dati                                                                                                 |
| `trend`         | potenza totale media di ogni ora (media di ciascun dispositivo, poi somma) in kW nelle ultime 24 ore dall'ora corrente, un punto per ogni ora con dati, in ordine cronologico; `label` `HH:00` nel fuso `Europe/Rome` |
| `anomalies`     | le 10 anomalie più recenti dei dispositivi dell'ambito (prese in visione o no), dalla più recente                                                                                                                     |
| `lastUpdatedAt` | `measuredAt` più recente tra le misure dei dispositivi dell'ambito; `null` se non ce ne sono                                                                                                                          |
| `stale`         | `true` se `lastUpdatedAt` è `null` o più vecchio di `SOURCE_OFFLINE_AFTER_SECONDS` (default 300 s)                                                                                                                    |

| Indicatore            | Valore                                                                      | Unità | `status`                                                                                            |
| --------------------- | --------------------------------------------------------------------------- | ----- | --------------------------------------------------------------------------------------------------- |
| `Dispositivi online`  | testo `"online / totale"` (stato come in `GET /api/sources/status`)         | —     | `normal` se tutti online (o nessun dispositivo), `critical` se nessuno online, altrimenti `warning` |
| `Anomalie da gestire` | numero di anomalie non prese in visione                                     | —     | `normal` se 0, `warning` se 1–2, `critical` da 3                                                    |
| `Potenza attuale`     | somma degli ultimi valori `power` dei dispositivi attivi (2 decimali)       | `kW`  | `null` (nessuna valutazione: i superamenti sono nelle anomalie)                                     |
| `Temperatura media`   | media degli ultimi valori `temperature` dei dispositivi attivi (1 decimale) | `Cel` | `null`                                                                                              |
| `Umidità media`       | media degli ultimi valori `humidity` dei dispositivi attivi (1 decimale)    | `%`   | `null`                                                                                              |

Un dispositivo è **attivo** se il suo ultimo valore non è più vecchio di
`SOURCE_OFFLINE_AFTER_SECONDS`: i valori dei dispositivi spenti non entrano negli indicatori.

**Anomalie**: `title` è `"<grandezza> sopra il massimo"` o `"<grandezza> sotto il minimo"`;
`description` è `"Valore <misurato> <unità>, limite <limite> <unità> (dispositivo <id>)"`.
`severity` dipende dallo scostamento relativo dal limite superato: oltre il 50% `critical`, oltre
il 20% `high`, oltre il 5% `medium`, altrimenti `low`. Se il limite è 0 lo scostamento relativo
non è definito e si usa lo scostamento assoluto (nell'unità della grandezza) con le stesse soglie.

**Esempio**: `GET /api/dashboard?scopeType=building&scopeId=1`

```json
{
    "kpis": [
        {
            "label": "Dispositivi online",
            "value": "2 / 2",
            "unit": null,
            "status": "normal"
        },
        {
            "label": "Anomalie da gestire",
            "value": 1,
            "unit": null,
            "status": "warning"
        },
        {
            "label": "Potenza attuale",
            "value": 9.0,
            "unit": "kW",
            "status": null
        },
        {
            "label": "Temperatura media",
            "value": 21.0,
            "unit": "Cel",
            "status": null
        },
        { "label": "Umidità media", "value": 45.0, "unit": "%", "status": null }
    ],
    "trend": [
        { "label": "10:00", "value": 3.25, "unit": "kW" },
        { "label": "11:00", "value": 4.5, "unit": "kW" }
    ],
    "anomalies": [
        {
            "id": 5,
            "title": "power sopra il massimo",
            "description": "Valore 7.5 kW, limite 5.0 kW (dispositivo 3)",
            "severity": "high",
            "occurredAt": "2026-12-03T10:29:30Z",
            "acknowledged": false
        }
    ],
    "lastUpdatedAt": "2026-12-03T10:29:30Z",
    "stale": false
}
```

**Risposte**

| Status                      | Quando                                                    | Corpo (esempio)                                                                                  |
| --------------------------- | --------------------------------------------------------- | ------------------------------------------------------------------------------------------------ |
| `200 OK`                    | ambito esistente (anche senza dispositivi o senza misure) | vedi esempio; ambito vuoto: `"0 / 0"`, valori `null`, `trend` e `anomalies` vuoti, `stale: true` |
| `400 Bad Request`           | `scopeType` diverso da `building`/`group`                 | `{ "errore": "scopeType deve essere uno tra building, group" }`                                  |
| `400 Bad Request`           | parametro mancante o di tipo sbagliato (`scopeId=abc`)    | `{ "errore": "richiesta non valida o incompleta" }`                                              |
| `422 Unprocessable Content` | `scopeId` non corrisponde a un edificio/gruppo            | `{ "errore": "edificio non trovato: 99" }` / `{ "errore": "gruppo non trovato: 99" }`            |

### `GET /api/audit`

Registro delle modifiche alle configurazioni, dalla più recente. Filtro
facoltativo `entityType` (`edificio`, `gruppo`, `dispositivo`, `soglia`,
`anomalia`).
Ruolo previsto: Amministratore.

```json
[
    {
        "id": 7,
        "occurredAt": "2026-12-03T10:15:00Z",
        "author": "mario.rossi",
        "action": "assegnazione",
        "entityType": "dispositivo",
        "entityId": 4,
        "previousValue": "edificio=null, gruppo=null",
        "newValue": "edificio=1, gruppo=2"
    }
]
```

Ogni modifica è scritta anche nel log del backend
(`audit autore=... azione=... entita=... id=... prima=... dopo=...`).

## Test collegati

> `POST /api/simulators`, `GET /api/simulators` e `POST /api/measurements` →
> [MeasurementApiTests.java](../backend/src/integrationTest/java/it/energymonitor/backend/MeasurementApiTests.java):
> acquisizione da più dispositivi, riuso della grandezza, dispositivo inesistente
> (`422`), registrazione con IP/MAC mancanti o malformati (`422`) o già
> registrati (`409`), richiesta non valida, campi troppo lunghi, JSON malformato, stato
> dell'ultimo invio per ogni sorgente, log di esito senza corpo della richiesta e
> mascheramento dei segreti in messaggi e stack trace.
>
> Edifici, gruppi, assegnazione, disattivazione e audit →
> [BuildingApiTests.java](../backend/src/integrationTest/java/it/energymonitor/backend/BuildingApiTests.java)
> e [BuildingServiceTests.java](../backend/src/test/java/it/energymonitor/backend/service/BuildingServiceTests.java).
>
> Stato delle sorgenti →
> [SourceStatusApiTests.java](../backend/src/integrationTest/java/it/energymonitor/backend/SourceStatusApiTests.java)
> e [SourceStatusServiceTests.java](../backend/src/test/java/it/energymonitor/backend/service/SourceStatusServiceTests.java).
>
> `GET /api/measurements` e `GET /api/measurements/latest` →
> [MeasurementQueryApiTests.java](../backend/src/integrationTest/java/it/energymonitor/backend/MeasurementQueryApiTests.java)
> (filtri per dispositivo, edificio, gruppo, grandezza e periodo, ordine crescente, limite,
> ultimi valori, errori `400`/`422`) e
> [MeasurementQueryServiceTests.java](../backend/src/test/java/it/energymonitor/backend/service/MeasurementQueryServiceTests.java)
> (validazioni).
>
> `/api/thresholds` →
> [ThresholdApiTests.java](../backend/src/integrationTest/java/it/energymonitor/backend/ThresholdApiTests.java)
> e [ThresholdServiceTests.java](../backend/src/test/java/it/energymonitor/backend/service/ThresholdServiceTests.java):
> creazione, lettura, modifica e disattivazione, limiti e ambito non validi (`400`), campi
> mancanti e riferimenti inesistenti (`422`), soglia inesistente (`404`), audit con autore e
> valori prima/dopo, semantica del superamento e soglie applicabili a una misura.
>
> Anomalie e presa visione →
> [AnomalyApiTests.java](../backend/src/integrationTest/java/it/energymonitor/backend/AnomalyApiTests.java)
> e [AnomalyServiceTests.java](../backend/src/test/java/it/energymonitor/backend/service/AnomalyServiceTests.java).
>
> Spiegazione delle anomalie →
> [AnomalyExplanationApiTests.java](../backend/src/integrationTest/java/it/energymonitor/backend/AnomalyExplanationApiTests.java),
> [RuleBasedExplanationServiceTests.java](../backend/src/test/java/it/energymonitor/backend/service/RuleBasedExplanationServiceTests.java)
> e [AnomalyExplanationServiceTests.java](../backend/src/test/java/it/energymonitor/backend/service/AnomalyExplanationServiceTests.java).
>
> Dashboard di sintesi →
> [DashboardApiTests.java](../backend/src/integrationTest/java/it/energymonitor/backend/DashboardApiTests.java)
> e [DashboardServiceTests.java](../backend/src/test/java/it/energymonitor/backend/service/DashboardServiceTests.java).
>
> Filtro di mascheramento →
> [SensitiveDataMaskingConverterTests.java](../backend/src/test/java/it/energymonitor/backend/logging/SensitiveDataMaskingConverterTests.java).
>
> `GET /actuator/health` →
> [PlatformHealthTests.java](../backend/src/integrationTest/java/it/energymonitor/backend/PlatformHealthTests.java):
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
>
> Client di riferimento: il [simulatore di dispositivi](../simulator/README.md) usa
> `GET`/`POST /api/simulators` (con `Authorization: Bearer` se è impostato `SIMULATOR_TOKEN`)
> e `POST /api/measurements` con `measuredAt` esplicito, anche nel passato per lo storico.

Il testo di errore `simulatore non trovato` è mantenuto perché fa parte del
comportamento implementato dall'API v0.1; non indica un'entità distinta nel
modello di dominio.
