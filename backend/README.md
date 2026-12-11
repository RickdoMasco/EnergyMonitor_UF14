# Backend

Il backend è un'applicazione Java 21 con Spring Boot e Gradle. Il flusso
principale è organizzato in controller API (`api`), logica applicativa
(`service`), dominio (`domain`) e persistenza JPA (`persistence`).

> Panoramica del progetto: [README principale](../README.md). Variabili
> d'ambiente e profili: [docs/configuration.md](../docs/configuration.md).
> Contratto delle API: [docs/API.md](../docs/API.md).

## Avvio in sviluppo

I comandi seguenti partono dalla root del repository. Prima di avviare il
backend, crea `config/dev.env` copiando il template `.env.example` e valorizza
le variabili PostgreSQL (vedi [docs/configuration.md](../docs/configuration.md)).
Nello stesso file imposta `JWT_SECRET`, una stringa casuale di almeno 32
byte che firma i token di login: senza, o se è più corta, il backend non
parte. Per il primo accesso imposta anche `ADMIN_EMAIL` e `ADMIN_PASSWORD`:
all'avvio il backend crea quell'utente con ruolo `Administrator`, se non
esiste già. Dettagli in
[docs/API.md](../docs/API.md#autenticazione-e-ruoli).

Per lo sviluppo locale senza un PostgreSQL già installato, avvia il database
Docker (stesso comando su Windows, macOS e Linux):

```
docker compose --env-file config/dev.env up -d --build
```

Poi avvia Spring Boot in un altro terminale.

Windows (PowerShell):

```powershell
.\backend\gradlew.bat -p backend bootRun
```

macOS e Linux:

```bash
./backend/gradlew -p backend bootRun
```

Il profilo predefinito è `dev`; l'applicazione legge `config/dev.env` e
ascolta su `http://localhost:8080`. Per i comandi bash/zsh e i dettagli della
configurazione, consulta [`docs/configuration.md`](../docs/configuration.md).

Hibernate crea e aggiorna lo schema PostgreSQL in avvio; non occorre eseguire
migrazioni SQL manuali. La scelta e i suoi limiti sono in
[`docs/data-model.md`](../docs/data-model.md#evoluzione-dello-schema).

## Test

Windows (PowerShell):

```powershell
.\backend\gradlew.bat -p backend test              # unit: src/test, senza database
.\backend\gradlew.bat -p backend integrationTest   # integrazione: src/integrationTest, PostgreSQL reale
.\backend\gradlew.bat -p backend check             # tutti e due
```

macOS e Linux:

```bash
./backend/gradlew -p backend test              # unit: src/test, senza database
./backend/gradlew -p backend integrationTest   # integrazione: src/integrationTest, PostgreSQL reale
./backend/gradlew -p backend check             # tutti e due
```

Gli unit test verificano la logica senza Spring né database. I test di
integrazione chiamano l'API su un PostgreSQL 17 avviato da Testcontainers,
quindi richiedono Docker in esecuzione.

## Configurazione locale

`config/dev.env` e gli altri file `config/*.env` sono locali, ignorati da Git
e possono contenere credenziali: non committarli. Il backend conserva anche
il supporto legacy per `.env` alla root, ma il file in `config/` è il percorso
raccomandato. `docker compose` non carica automaticamente i file di ambiente
del backend: passagli esplicitamente `--env-file .\config\dev.env`.
