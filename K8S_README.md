# Kubernetes — EnergyMonitor

Questa guida descrive l'avvio locale su Windows con Kubernetes di Docker
Desktop. Kubernetes esegue backend e frontend; PostgreSQL resta in un
container Docker Compose sull'host. I manifest del repository non installano
né il cluster Kubernetes né l'Ingress Controller.

> Per la procedura di rilascio, la checklist e il rollback vedi
> [docs/deployment.md](docs/deployment.md). Per le variabili d'ambiente vedi
> [docs/configuration.md](docs/configuration.md).

## Architettura

- Backend Spring Boot: Deployment e Service sulla porta `8080`.
- Frontend Angular servito da Nginx: Deployment e Service sulla porta `80`.
- PostgreSQL: Docker Compose, porta `5433` sull'host e `5432` nel container.
- Ingress NGINX: inoltra `/api` al backend e `/` al frontend.
- Il ConfigMap usa `host.docker.internal:5433` per raggiungere PostgreSQL da
  Kubernetes di Docker Desktop.

## Prerequisiti

- Docker Desktop installato, con Kubernetes abilitato e avviato. Vale anche su
  macOS e su Linux (Docker Desktop per Linux); con altri cluster locali vedi la
  nota in fondo al passo 3.
- `docker` e `kubectl` disponibili nel terminale.
- Ingress Controller NGINX installato nel cluster nel namespace
  `ingress-nginx`. Il file `k8s/ingress.yaml` configura solo la risorsa
  applicativa Ingress, non installa il controller. Se manca, si installa una
  volta per cluster dal manifest ufficiale, alla versione usata nei test:

    ```
    kubectl apply -f https://raw.githubusercontent.com/kubernetes/ingress-nginx/controller-v1.12.1/deploy/static/provider/cloud/deploy.yaml
    kubectl -n ingress-nginx rollout status deployment/ingress-nginx-controller --timeout=300s
    ```

- File `config/dev.env` configurato. Se non esiste, dalla root del repository
  copiare `.env.example` in `config/dev.env` e impostare i valori PostgreSQL
  come descritto in [docs/configuration.md](docs/configuration.md).

Verifica che il contesto Kubernetes selezionato sia quello di Docker Desktop
e che il service dell'Ingress Controller esista:

```
kubectl config current-context
kubectl get service ingress-nginx-controller -n ingress-nginx
```

## Avvio

Esegui i comandi seguenti dalla root del repository.

### 1. Avvia PostgreSQL

```
docker compose --env-file config/dev.env up -d postgres
docker compose --env-file config/dev.env ps
```

Attendi che il servizio PostgreSQL risulti `healthy`. La porta host
`POSTGRES_PORT` in `config/dev.env` deve essere `5433`, in accordo con
`k8s/configmap.yaml`.

Il cluster è l'ambiente TEST e usa un database separato da DEV. Crealo una
sola volta:

```
docker exec energymonitor-postgres sh -c 'createdb -U "$POSTGRES_USER" energymonitor_test'
```

### 2. Crea e applica il Secret locale

Il file `k8s/secret-example.yaml` è un template: non applicarlo direttamente,
perché la password è un segnaposto. Creane una copia locale:

Windows (PowerShell):

```powershell
Copy-Item k8s/secret-example.yaml k8s/energymonitor-postgres-secret.local.yaml
notepad k8s/energymonitor-postgres-secret.local.yaml
```

macOS e Linux (al posto di `nano` va bene qualsiasi editor):

```bash
cp k8s/secret-example.yaml k8s/energymonitor-postgres-secret.local.yaml
nano k8s/energymonitor-postgres-secret.local.yaml
```

Imposta nel file locale `POSTGRES_USER` e `POSTGRES_PASSWORD` agli stessi
valori di `config/dev.env`. Il nome del database non va nel Secret: è nella
ConfigMap (`energymonitor_test`). Se il tuo file locale contiene ancora
`POSTGRES_DB`, toglilo: con `envFrom` il Secret prevale sulla ConfigMap e il
backend userebbe il database di DEV. Mantieni il nome
del Secret `energymonitor-postgres-secret`, poi applica soltanto la copia
locale:

```
kubectl apply -f k8s/energymonitor-postgres-secret.local.yaml
```

Lo stesso Secret contiene i valori del login, da impostare nel file locale
prima di applicarlo:

- `JWT_SECRET`: stringa casuale di almeno 32 byte che firma i token. Se manca
  o è più corta il backend non parte;
- `ADMIN_EMAIL` e `ADMIN_PASSWORD`: credenziali del primo amministratore, che
  il backend crea all'avvio se non esiste già un utente con quella email.

La durata dei token è `JWT_TTL_SECONDS`, in secondi: non è un segreto e ha
come default `3600`; per cambiarla si aggiunge la variabile a
`k8s/configmap.yaml`. Dopo aver modificato Secret o ConfigMap, riapplicali e
riavvia il backend con
`kubectl rollout restart deployment/energymonitor-backend`.

Il file `k8s/energymonitor-postgres-secret.local.yaml` è escluso da Git.
Non committarlo e non inserire credenziali reali nei manifest versionati.

### 2b. Crea il certificato TLS

L'Ingress risponde in HTTPS su `energymonitor.local`. Genera il certificato
self-signed e il Secret `energymonitor-tls` come descritto in
[docs/deployment.md §2](docs/deployment.md#2-come-si-arriva-dallesterno).
La cartella `k8s/tls/` è esclusa da Git.

### 3. Costruisci le immagini

Genera il JAR del backend e costruisci la relativa immagine:

```powershell
.\backend\gradlew.bat -p backend bootJar   # Windows (PowerShell)
```

```bash
./backend/gradlew -p backend bootJar       # macOS e Linux
```

```
docker build -f docker/backend/Dockerfile -t energymonitor-backend:1.1.0 ./backend
```

Il tag deve essere la versione scritta in `k8s/deployment-backend.yaml`, mai
`latest` o `local`.

Il Dockerfile frontend legge `config/config.json` per generare la build
Angular. Crea la configurazione dal template, sostituisci il valore
segnaposto con la licenza PrimeNG valida e costruisci l'immagine dalla root:

Windows (PowerShell):

```powershell
Copy-Item config.json.example config/config.json
notepad config/config.json
docker build -f docker/frontend/Dockerfile -t energymonitor-frontend:1.1.0 ./
```

macOS e Linux:

```bash
cp config.json.example config/config.json
nano config/config.json
docker build -f docker/frontend/Dockerfile -t energymonitor-frontend:1.1.0 ./
```

`config/config.json` è escluso da Git. In Docker Desktop le immagini locali
sono usate dai Deployment con `imagePullPolicy: IfNotPresent`. Per cluster
diversi da quello di Docker Desktop, rendi le immagini accessibili al runtime
del cluster prima del deployment.

Ad esempio su Linux, con minikube o kind al posto di Docker Desktop, le immagini
costruite in locale si caricano nel cluster con
`minikube image load energymonitor-backend:1.1.0` oppure
`kind load docker-image energymonitor-backend:1.1.0` (e lo stesso per il
frontend). In questo caso `host.docker.internal` nella ConfigMap può non
raggiungere PostgreSQL: va sostituito con l'indirizzo dell'host visto dal
cluster.

### 4. Applica i manifest applicativi

Applica i manifest uno per volta. Non usare `kubectl apply -f k8s/`: quel
comando includerebbe anche `secret-example.yaml`, che potrebbe sovrascrivere
il Secret locale con la password segnaposto.

```
kubectl apply -f k8s/configmap.yaml
kubectl apply -f k8s/deployment-backend.yaml
kubectl apply -f k8s/deployment-frontend.yaml
kubectl apply -f k8s/service-backend.yaml
kubectl apply -f k8s/service-frontend.yaml
kubectl apply -f k8s/ingress.yaml
```

Attendi che entrambi i Deployment siano pronti e controlla le risorse:

```
kubectl rollout status deployment/energymonitor-backend --timeout=180s
kubectl rollout status deployment/energymonitor-frontend --timeout=180s
kubectl get pods
kubectl get services
kubectl get ingress
```

I pod dovrebbero risultare `1/1 Running`. Le probe del backend usano gli
endpoint di Spring Boot Actuator:

- startup e liveness: `GET /actuator/health/liveness`, che verifica solo che
  l'applicazione sia viva (un database irraggiungibile non riavvia il pod);
- readiness: `GET /actuator/health/readiness`, che risponde `UP` solo se anche
  PostgreSQL è raggiungibile, quindi il pod non riceve traffico finché il
  database non è disponibile.

### 5. Accedi all'applicazione

In un terminale dedicato, inoltra la porta HTTPS del controller Ingress:

```
kubectl -n ingress-nginx port-forward service/ingress-nginx-controller 8443:443
```

Lascia il port-forward in esecuzione. L'Ingress risponde solo all'host
`energymonitor.local`: aggiungi `127.0.0.1 energymonitor.local` al file hosts
(vedi [docs/deployment.md](docs/deployment.md)) e apri
`https://energymonitor.local:8443/`. L'Ingress instrada:

- `/` al frontend Angular;
- `/api/...` al backend Spring Boot.

Puoi verificare le risposte da un altro terminale (su macOS e Linux `curl` al
posto di `curl.exe`):

```powershell
curl.exe -k -I --resolve energymonitor.local:8443:127.0.0.1 https://energymonitor.local:8443/
curl.exe -k --resolve energymonitor.local:8443:127.0.0.1 https://energymonitor.local:8443/api/simulators
```

## Configurazione PostgreSQL

`k8s/configmap.yaml` fornisce `SPRING_PROFILES_ACTIVE=test`, host, porta e
nome del database, con gli stessi valori di `config/test.env`. Le credenziali
(`POSTGRES_USER`, `POSTGRES_PASSWORD`) sono fornite dal Secret
`energymonitor-postgres-secret`, che deve corrispondere a `config/dev.env`
(stesso server PostgreSQL).
La porta `5433` è quella pubblicata sull'host da Docker Compose; PostgreSQL
continua ad ascoltare sulla porta `5432` all'interno del container.

## Diagnostica

### Stato e log

```
kubectl get pods
kubectl describe pod -l app=energymonitor-backend
kubectl logs deployment/energymonitor-backend --tail=100
kubectl logs deployment/energymonitor-frontend --tail=100
kubectl logs -n ingress-nginx deployment/ingress-nginx-controller --tail=100
```

Se il backend è in `CrashLoopBackOff`, controlla anche i log del container
precedente:

```
kubectl logs deployment/energymonitor-backend --previous --tail=100
```

Cause frequenti:

- PostgreSQL non è avviato o non è ancora `healthy`;
- host, porta o credenziali del Secret non corrispondono alla configurazione
  Docker Compose;
- `host.docker.internal` non è raggiungibile dal cluster;
- il Secret applicato ha il nome errato o contiene ancora il valore
  segnaposto;
- nel Secret manca `JWT_SECRET` (nei log: `Configurazione mancante: JWT_SECRET`)
  o è più corto di 32 byte (nei log: `WeakKeyException`);
- il JAR non è stato rigenerato prima di costruire l'immagine backend;
- il cluster non vede l'immagine locale usata dal Deployment.

### Porta locale `8443` occupata

Controlla quale processo ascolta sulla porta:

```powershell
Get-NetTCPConnection -LocalPort 8443 -State Listen -ErrorAction SilentlyContinue |
  Select-Object OwningProcess,LocalAddress,LocalPort   # Windows (PowerShell)
```

```bash
lsof -iTCP:8443 -sTCP:LISTEN   # macOS
ss -ltnp | grep 8443           # Linux
```

Se esiste già un port-forward, usa quello o interrompilo con `Ctrl+C` nel
terminale che lo esegue. In alternativa inoltra una porta locale diversa:

```
kubectl -n ingress-nginx port-forward service/ingress-nginx-controller 8444:443
```

Poi apri `https://energymonitor.local:8444/`.

### Pagina predefinita di Nginx

Se appare `Welcome to nginx!`, il pod potrebbe usare una vecchia immagine
frontend. Ricostruiscila con una **nuova** versione e rilasciala (procedura in
[docs/deployment.md](docs/deployment.md)):

```
docker build -f docker/frontend/Dockerfile -t energymonitor-frontend:<versione> ./
kubectl set image deployment/energymonitor-frontend frontend=energymonitor-frontend:<versione>
kubectl rollout status deployment/energymonitor-frontend --timeout=180s
```

Il Dockerfile corrente installa la configurazione Nginx per la SPA e copia
`/app/dist/browser` in `/usr/share/nginx/html/`.
