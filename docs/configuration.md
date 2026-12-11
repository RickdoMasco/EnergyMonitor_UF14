# Configurazione — Energy Monitor

|              |                                            |
| ------------ | ------------------------------------------ |
| **Progetto** | Energy Monitor (AlpEnergia Servizi S.p.A.) |
| **Team**     | TEnergy                                    |
| **Data**     | 01/12/2026                                 |
| **Versione** | v2                                         |

## Variabili d'ambiente

Il backend legge queste variabili all'avvio. Se manca una variabile
obbligatoria, l'avvio si ferma subito (vedi [Comportamento all'avvio](#comportamento-allavvio)).

| Variabile                      | Scopo                                                                                                                                | Default           | Obbligatoria | Ambiente(i)                                                                                                                 |
| ------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------ | ----------------- | ------------ | --------------------------------------------------------------------------------------------------------------------------- |
| `SPRING_PROFILES_ACTIVE`       | profilo Spring; sceglie anche il file `config/<profilo>.env`                                                                         | `dev`             | No           | DEV `dev`, TEST `test`                                                                                                      |
| `POSTGRES_HOST`                | host del database visto dal backend                                                                                                  | `localhost`       | No           | DEV `localhost`, TEST `host.docker.internal` (il Pod esce sull'host)                                                        |
| `POSTGRES_PORT`                | porta del database                                                                                                                   | `5432`            | No           | `5433` in entrambi (porta pubblicata da Docker Compose)                                                                     |
| `POSTGRES_DB`                  | nome del database                                                                                                                    | nessuno           | Sì           | DEV `energymonitor`, TEST `energymonitor_test`                                                                              |
| `POSTGRES_USER`                | utente del database                                                                                                                  | nessuno           | Sì           | uguale in tutti (secret in TEST)                                                                                            |
| `POSTGRES_PASSWORD`            | password del database                                                                                                                | nessuno           | Sì           | secret, mai nel repository                                                                                                  |
| `SOURCE_OFFLINE_AFTER_SECONDS` | secondi senza contatti dopo i quali una sorgente è considerata offline; usata anche per indicare dati non aggiornati nella dashboard | `300`             | No           | `300` in DEV e TEST                                                                                                         |
| `ANTHROPIC_API_KEY`            | chiave del servizio AI per la spiegazione delle anomalie; vuota = AI disattivata, si usa solo la spiegazione a regole                | vuota             | No           | secret: DEV in `config/dev.env` (non versionato), TEST nel Secret facoltativo `energymonitor-ai-secret`; mai nel repository |
| `AI_MODEL`                     | modello usato per la spiegazione AI                                                                                                  | `claude-opus-5-5` | No           | uguale in DEV e TEST                                                                                                        |
| `AI_TIMEOUT_SECONDS`           | attesa massima della risposta AI; oltre si usa la spiegazione a regole (nessun nuovo tentativo)                                      | `10`              | No           | `10` in DEV e TEST                                                                                                          |

Il frontend non legge variabili d'ambiente a runtime: chiama sempre `/api` sulla
stessa origine. In DEV ci pensa il proxy di `ng serve` ([`frontend/proxy.conf.json`](../frontend/proxy.conf.json)
→ `http://localhost:8080`), in TEST l'Ingress. Per questo non serve una
variabile `CORS_ORIGIN`.

La build del frontend legge `config/config.json` (template:
[`config.json.example`](../config.json.example)) per la licenza PrimeUI. Il
file è escluso da Git.

La spiegazione AI è facoltativa: senza `ANTHROPIC_API_KEY` il backend parte normalmente e
`GET /api/anomalies/{id}/explanation` risponde con la spiegazione a regole. La chiave è un
secret: non va in `config/test.env`, in `k8s/configmap.yaml` né nei log. In TEST si crea, solo se
si vuole provare l'AI, il Secret dedicato:

    kubectl create secret generic energymonitor-ai-secret --from-literal=ANTHROPIC_API_KEY=<chiave>

Il Deployment lo legge con `optional: true`, quindi senza Secret il Pod parte comunque.

## Dove vive la configurazione, per ambiente

|                        | DEV                                           | TEST                                                                            |
| ---------------------- | --------------------------------------------- | ------------------------------------------------------------------------------- |
| Dove gira              | PC dello sviluppatore: `bootRun` + `ng serve` | Kubernetes di Docker Desktop, dietro l'Ingress                                  |
| File                   | `config/dev.env` (non versionato)             | [`config/test.env`](../config/test.env) (versionato, senza secret)              |
| Come arriva al backend | Spring importa `config/dev.env` all'avvio     | ConfigMap [`k8s/configmap.yaml`](../k8s/configmap.yaml) + Secret, via `envFrom` |
| Database               | `energymonitor` sul PostgreSQL di Compose     | `energymonitor_test` sullo stesso PostgreSQL, database separato                 |
| Dati                   | dati di sviluppo                              | dati di prova, separati da quelli di DEV                                        |

### DEV

`config/dev.env`, creato copiando il template:

```powershell
Copy-Item .env.example config\dev.env   # Windows (PowerShell)
```

```bash
cp .env.example config/dev.env         # macOS e Linux
```

Si compilano i valori, poi si avviano database e backend dalla root.

Windows (PowerShell):

```powershell
docker compose --env-file .\config\dev.env up -d --build
.\backend\gradlew.bat -p backend bootRun
```

macOS e Linux:

```bash
docker compose --env-file config/dev.env up -d --build
./backend/gradlew -p backend bootRun
```

Spring importa `config/dev.env` secondo
[`application.properties`](../backend/src/main/resources/application.properties).
Le tabelle sono create o aggiornate da Hibernate all'avvio (vedi
[data-model.md](data-model.md#evoluzione-dello-schema)).

### TEST

`config/test.env` contiene solo valori non segreti ed è nel repository.
`k8s/configmap.yaml` riporta gli stessi valori: se si cambia uno, va cambiato
anche l'altro. Utente e password arrivano dal Secret.

Il database di TEST si crea una sola volta sul PostgreSQL di Compose (stesso
comando su tutti i sistemi):

```
docker exec energymonitor-postgres sh -c 'createdb -U "$POSTGRES_USER" energymonitor_test'
```

La procedura di rilascio in TEST è in [deployment.md](deployment.md).

Per avviare in locale il backend con il profilo `test`, bisogna fornire utente
e password come variabili d'ambiente, perché `config/test.env` non li contiene.

Windows (PowerShell):

```powershell
$env:SPRING_PROFILES_ACTIVE = "test"; $env:POSTGRES_HOST = "localhost"
$env:POSTGRES_USER = "energymonitor"; $env:POSTGRES_PASSWORD = "<password>"
.\backend\gradlew.bat -p backend bootRun
```

macOS e Linux:

```bash
export SPRING_PROFILES_ACTIVE=test POSTGRES_HOST=localhost
export POSTGRES_USER=energymonitor POSTGRES_PASSWORD="<password>"
./backend/gradlew -p backend bootRun
```

Le variabili d'ambiente del sistema prevalgono sui valori dei file `config/*.env`.

### Integrazione end-to-end

Verificata il 01/12/2026 in entrambi gli ambienti, con lo stesso codice e
senza ricompilare: cambia solo la configurazione.

| Passo              | DEV                                                                                  | TEST                                                                                                             |
| ------------------ | ------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------- |
| Ingresso           | `ng serve` su `http://localhost:4200`, `/api` inoltrato dal proxy a `localhost:8080` | Ingress `https://energymonitor.local:8443`, `/api` instradato al Service del backend                             |
| Frontend           | pagina **Sensori attivi** aperta nel browser: mostra il dispositivo `192.168.1.10`   | `GET /` → `200 text/html`                                                                                        |
| Backend → database | `GET /api/simulators` dal frontend → `200`, dati di `energymonitor`                  | `POST /api/simulators` e `POST /api/measurements` → `201`; `GET /api/simulators` riporta `lastOutcome: ACCEPTED` |
| Database usato     | `energymonitor`                                                                      | `energymonitor_test`                                                                                             |

Separazione dei dati: il dispositivo `AA:BB:CC:20:00:01`, registrato in TEST
attraverso l'Ingress, è presente in `energymonitor_test` (1 riga) e assente in
`energymonitor` di DEV (0 righe). Gli apici intorno al MAC si scrivono in modo
diverso nelle due shell.

Windows (PowerShell):

```powershell
docker exec energymonitor-postgres sh -c 'psql -U "$POSTGRES_USER" -d energymonitor_test -Atc "select count(*) from sensor_simulators where mac_address = ''AA:BB:CC:20:00:01''"'
```

macOS e Linux:

```bash
docker exec energymonitor-postgres sh -c 'psql -U "$POSTGRES_USER" -d energymonitor_test -Atc "select count(*) from sensor_simulators where mac_address = '\''AA:BB:CC:20:00:01'\''"'
```

Durante la prova DEV è emerso un secondo guasto, non voluto: il proxy di
`ng serve` riceveva `404` da nginx e il backend non partiva
(`Port 8080 was already in use`). La causa era un `kubectl port-forward`
dell'Ingress lasciato aperto sulla stessa porta. Chiuso il port-forward, la
catena ha risposto correttamente. Prima di avviare il backend in DEV,
controllare che nessun port-forward usi la porta 8080; per l'Ingress basta
la 8443 indicata in [deployment.md](deployment.md).

### Test automatici

Non usano nessuno dei due ambienti. Gli unit test non hanno database, i test
di integrazione avviano un PostgreSQL usa e getta con Testcontainers (serve
Docker).

Windows (PowerShell):

```powershell
.\backend\gradlew.bat -p backend test              # unit
.\backend\gradlew.bat -p backend integrationTest   # integrazione, PostgreSQL reale
.\backend\gradlew.bat -p backend check             # tutti e due
```

macOS e Linux:

```bash
./backend/gradlew -p backend test              # unit
./backend/gradlew -p backend integrationTest   # integrazione, PostgreSQL reale
./backend/gradlew -p backend check             # tutti e due
```

## Simulatore di dispositivi

La configurazione dei dispositivi simulati è nel file `simulator/devices.json` (copia locale di
`simulator/devices.example.json`, ignorata da Git): indirizzo del backend (`apiUrl`), intervallo
di invio, passo dello storico e, per ogni dispositivo, IP, MAC, stato `offline` e grandezze con
`min`/`max`. Variabili d'ambiente lette dal simulatore:

| Variabile                      | Obbligatoria | Significato                                                                                     |
| ------------------------------ | ------------ | ----------------------------------------------------------------------------------------------- |
| `SIMULATOR_TOKEN`              | no           | token inviato come `Authorization: Bearer` su `GET`/`POST /api/simulators`                      |
| `NODE_TLS_REJECT_UNAUTHORIZED` | no           | `0` solo in laboratorio verso l'Ingress TEST con certificato self-signed; mai in altri ambienti |

Dettagli in [simulator/README.md](../simulator/README.md).

## Secret

| Valore                                        | DEV                                               | TEST                                                                                                                                                                                      |
| --------------------------------------------- | ------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `POSTGRES_PASSWORD`, `POSTGRES_USER`          | `config/dev.env`, escluso da Git (`config/*.env`) | Secret `energymonitor-postgres-secret`, applicato da `k8s/energymonitor-postgres-secret.local.yaml` (escluso da Git), template in [`k8s/secret-example.yaml`](../k8s/secret-example.yaml) |
| `JWT_SECRET`, `ADMIN_EMAIL`, `ADMIN_PASSWORD` | `config/dev.env`                                  | stesso Secret `energymonitor-postgres-secret`                                                                                                                                             |
| Licenza PrimeUI                               | `config/config.json`, escluso da Git              | stesso file, copiato nell'immagine del frontend in build                                                                                                                                  |

Nel repository ci sono solo segnaposto (`.env.example`,
`k8s/secret-example.yaml`, `config.json.example`). Il Secret di Kubernetes è
codificato in base64, non cifrato: chi ha accesso al cluster può leggerlo.

Se una password finisce in un commit, cancellare il file non basta: va
cambiata la password.

## Comportamento all'avvio

All'avvio il backend controlla `POSTGRES_DB`, `POSTGRES_USER`,
`POSTGRES_PASSWORD` e `JWT_SECRET`
([`RequiredConfigurationCheck`](../backend/src/main/java/it/energymonitor/backend/config/RequiredConfigurationCheck.java)).
Se ne manca una, o è vuota, scrive il nome di tutte quelle mancanti e termina
con codice 1, prima di provare a collegarsi al database:

```text
ERROR o.s.boot.SpringApplication : Application run failed
java.lang.IllegalStateException: Configurazione mancante: POSTGRES_USER, POSTGRES_PASSWORD. Impostare le variabili o il file config/<profilo>.env (vedi docs/configuration.md)
```

Output reale del 01/12/2026, ottenuto avviando il jar con
`SPRING_PROFILES_ACTIVE=test` senza fornire utente e password, prima che
`JWT_SECRET` entrasse tra le variabili controllate. Un `JWT_SECRET` presente ma
più corto di 32 byte ferma comunque l'avvio, con un errore `WeakKeyException`.
Senza `ADMIN_EMAIL` e `ADMIN_PASSWORD` il backend parte, ma non crea il primo
amministratore e lo segnala nei log.

Senza questo controllo, l'errore arrivava più tardi come
`Unable to determine Dialect without JDBC metadata`, che non nomina la variabile
mancante.

### File legacy `.env`

Per compatibilità, il backend importa anche un `.env` nella root del
repository, **dopo** `config/<profilo>.env`: se esiste, i suoi valori
prevalgono. È esattamente il guasto qui sotto. Usare solo `config/dev.env` e
cancellare eventuali `.env` vecchi.

## Guasto diagnosticato

Guasto introdotto volutamente il 01/12/2026 in DEV: un `.env` nella root,
rimasto da una configurazione precedente, con `POSTGRES_PORT=5432`.

- **Sintomo**: il backend non parte. `curl http://localhost:8080/actuator/health`
  non risponde. Nel log:
  `Connection to localhost:5432 refused`, poi
  `Unable to determine Dialect without JDBC metadata` e
  `Application run failed`. Il container PostgreSQL però risulta avviato.
- **Ipotesi**: nel percorso backend → database sono coinvolti tre elementi:
    1. il container PostgreSQL (spento o su un'altra porta?);
    2. i valori di host e porta che il backend usa davvero;
    3. il file da cui quei valori arrivano.
- **Verifica**:
    - `docker port energymonitor-postgres` → `5432/tcp -> 0.0.0.0:5433`.
      Il database è acceso e ascolta sulla **5433**.
    - `Select-String POSTGRES_PORT config\dev.env` (macOS e Linux:
      `grep POSTGRES_PORT config/dev.env`) → `POSTGRES_PORT=5433`.
      Il file di DEV è corretto.
    - Il log dice invece `localhost:5432`. Quindi il valore effettivo arriva da
      un'altra sorgente. In `application.properties`, `spring.config.import`
      carica anche `./.env` e `../.env` dopo `config/<profilo>.env`.
    - `Get-Content .env` (macOS e Linux: `cat .env`) → `POSTGRES_PORT=5432`.
- **Causa**: il `.env` legacy nella root viene importato dopo
  `config/dev.env` e sovrascrive la porta corretta con `5432`.
- **Correzione**: cancellato `.env` dalla root (una sola modifica). Al nuovo
  avvio, `curl http://localhost:8080/actuator/health` →
  `{"groups":["liveness","readiness"],"status":"UP"}` e
  `GET /api/simulators` restituisce i dati di DEV. La precedenza del file
  legacy è ora documentata qui sopra.
