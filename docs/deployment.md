# Procedura di rilascio e rollback

|                        |                                            |
| ---------------------- | ------------------------------------------ |
| **Progetto**           | Energy Monitor — AlpEnergia Servizi S.p.A. |
| **Team**               | TEnergy                                    |
| **Data**               | 01/12/2026                                 |
| **Versione documento** | 0.2                                        |

## 1. Ambiente di pubblicazione

L'ambiente pubblicato è **TEST** ([configuration.md](configuration.md)):
Kubernetes di Docker Desktop, namespace `default`. PostgreSQL resta fuori dal
cluster, nel container Docker Compose sull'host, con un database dedicato
(`energymonitor_test`).

| Componente               | Dove                                | Immagine / porta                |
| ------------------------ | ----------------------------------- | ------------------------------- |
| Backend Spring Boot      | Deployment `energymonitor-backend`  | `energymonitor-backend:1.1.0`   |
| Frontend Angular (Nginx) | Deployment `energymonitor-frontend` | `energymonitor-frontend:1.1.0`  |
| PostgreSQL               | Docker Compose, fuori dal cluster   | 5433 host / 5432 container      |
| Ingress NGINX            | namespace `ingress-nginx`           | 443 (HTTPS), 80 rediretto a 443 |

Le immagini si costruiscono in locale. Il cluster di Docker Desktop usa lo
stesso archivio immagini di Docker, quindi non serve un registry
(`imagePullPolicy: IfNotPresent`). Su MicroK8s si farebbe il push su
`localhost:32000` con lo stesso tag.

**Hostname:** `energymonitor.local`, in HTTPS.

## 2. Come si arriva dall'esterno

L'Ingress NGINX risponde **solo** all'host `energymonitor.local`, termina TLS
e instrada per path:

- `/` → Service `energymonitor-frontend` (porta 80)
- `/api` → Service `energymonitor-backend` (porta 8080)

### Certificato TLS (una volta per PC)

Certificato self-signed, valido 365 giorni. Chiave e certificato restano in
`k8s/tls/`, cartella esclusa da Git: si generano su ogni PC.

Windows (PowerShell):

```powershell
New-Item -ItemType Directory -Force k8s\tls
openssl req -x509 -nodes -newkey rsa:2048 -days 365 `
  -keyout k8s/tls/energymonitor.local.key -out k8s/tls/energymonitor.local.crt `
  -subj "/CN=energymonitor.local" -addext "subjectAltName=DNS:energymonitor.local"
kubectl create secret tls energymonitor-tls `
  --cert=k8s/tls/energymonitor.local.crt --key=k8s/tls/energymonitor.local.key
```

macOS e Linux:

```bash
mkdir -p k8s/tls
openssl req -x509 -nodes -newkey rsa:2048 -days 365 \
  -keyout k8s/tls/energymonitor.local.key -out k8s/tls/energymonitor.local.crt \
  -subj "/CN=energymonitor.local" -addext "subjectAltName=DNS:energymonitor.local"
kubectl create secret tls energymonitor-tls \
  --cert=k8s/tls/energymonitor.local.crt --key=k8s/tls/energymonitor.local.key
```

Su Windows `openssl` è incluso in Git for Windows (`C:\Program Files\Git\usr\bin`);
su macOS e Linux è già installato.

### Accesso

```
kubectl -n ingress-nginx port-forward service/ingress-nginx-controller 8443:443
```

Per aprirlo dal browser, aggiungere al file hosts la riga
`127.0.0.1 energymonitor.local`, poi aprire `https://energymonitor.local:8443/`.
Il file è `C:\Windows\System32\drivers\etc\hosts` su Windows (serve un
editor avviato come amministratore) e `/etc/hosts` su macOS e Linux (si modifica
con `sudo`, ad esempio `sudo nano /etc/hosts`).
Il browser avvisa che il certificato è self-signed: è atteso in laboratorio.

Senza toccare il file hosts, da terminale (su macOS e Linux `curl` al posto di
`curl.exe`):

```powershell
curl.exe -k --resolve energymonitor.local:8443:127.0.0.1 https://energymonitor.local:8443/api/simulators
```

## 3. Procedura di rilascio

Comandi dalla root del repository. `<versione>` è un tag semantico
(`0.2.0`), mai `latest` o `local`. Si rilascia **un componente alla volta**.

1. Verificare che tutti i test passino (unit e integrazione, serve Docker):

    ```powershell
    .\backend\gradlew.bat -p backend check   # Windows (PowerShell)
    ```

    ```bash
    ./backend/gradlew -p backend check       # macOS e Linux
    ```

2. Costruire il JAR e l'immagine del componente da rilasciare:

    ```powershell
    .\backend\gradlew.bat -p backend bootJar   # su macOS e Linux: ./backend/gradlew -p backend bootJar
    docker build -f docker/backend/Dockerfile -t energymonitor-backend:<versione> ./backend
    docker build -f docker/frontend/Dockerfile -t energymonitor-frontend:<versione> ./
    ```

3. Configurazione dell'ambiente pronta: ConfigMap, Secret e certificato
   applicati (primo rilascio, vedi [K8S_README.md](../K8S_README.md)).

4. Aggiornare l'immagine e annotare il motivo del rilascio, che finisce nella
   history (stessi comandi su tutti i sistemi):

    ```
    kubectl set image deployment/energymonitor-backend energymonitor-backend=energymonitor-backend:<versione>
    kubectl annotate deployment/energymonitor-backend kubernetes.io/change-cause="rilascio <versione>: <cosa cambia>" --overwrite
    ```

5. Osservare il rollout:

    ```
    kubectl rollout status deployment/energymonitor-backend --timeout=180s
    ```

6. Verifica post-rilascio (su macOS e Linux `curl` al posto di `curl.exe`):

    ```powershell
    curl.exe -k -I --resolve energymonitor.local:8443:127.0.0.1 https://energymonitor.local:8443/
    curl.exe -k --resolve energymonitor.local:8443:127.0.0.1 https://energymonitor.local:8443/api/simulators
    kubectl logs deployment/energymonitor-backend --tail=50
    ```

    Atteso: `200` per la pagina del frontend, la lista dei dispositivi in
    JSON, nessun `ERROR` nuovo nei log.

    `/actuator/health` non è sotto `/api`: dall'Ingress risponde il frontend.
    Per la salute del backend si usa la porta del Service (atteso
    `{"groups":["liveness","readiness"],"status":"UP"}`):

    ```powershell
    kubectl port-forward service/energymonitor-backend 18080:8080
    curl.exe http://localhost:18080/actuator/health   # macOS e Linux: curl
    ```

7. Aggiornare manifest e registro: il tag in `k8s/deployment-*.yaml` deve
   essere quello rilasciato, e va aggiunta una riga in §7.

## 4. Procedura di rollback

**Criterio:** si torna indietro se il passo 5 non termina entro il timeout o
se il passo 6 non passa (l'app non risponde, routing sbagliato, errori nuovi
nei log). Stessi comandi su tutti i sistemi:

```
kubectl rollout undo deployment/energymonitor-backend
kubectl rollout status deployment/energymonitor-backend --timeout=180s
kubectl rollout history deployment/energymonitor-backend
```

Poi si ripete la verifica del passo 6 sulla versione ripristinata. Per tornare
a una revisione precisa: `kubectl rollout undo deployment/<nome> --to-revision=<n>`.

## 5. Rilascio e rollback eseguiti in laboratorio

Eseguiti il 01/12/2026 sul backend, in TEST.

1. **Rilascio 0.1.0** (codice di `develop` prima delle correzioni):
   rollout completato, `/actuator/health` → `UP`. Verificato anche il difetto
   noto: registrando `AA:BB:CC:DD:EE:10` e poi `aa-bb-cc-dd-ee-10`, entrambe le
   richieste ricevono `201` ([bug-report-01](bug-report-01.md)).
2. **Rilascio 0.2.0**: `set image` + `rollout status` → `successfully rolled
out`. Verifica: `UP`, e il secondo MAC in altro formato ora riceve
   `409 {"errore":"sensore già registrato con macAddress: AA:BB:CC:DD:EE:20"}`.
   Nessun `ERROR` nei log.
3. **Rilascio sbagliato 0.2.1** (configurazione non corretta: tag che non
   esiste):
    - `kubectl rollout status --timeout=60s` →
      `error: timed out waiting for the condition`;
    - `kubectl get pods`: il nuovo Pod è in `ErrImagePull`
      (`pull access denied, repository does not exist`), il Pod `0.2.0`
      resta `Running` e continua a servire. Il rolling update non spegne la
      versione buona finché la nuova non è pronta.
4. **Rollback**: `kubectl rollout undo deployment/energymonitor-backend` →
   `successfully rolled out`, immagine di nuovo `energymonitor-backend:0.2.0`,
   `/actuator/health` → `UP`. History dopo il rollback:

    ```text
    REVISION  CHANGE-CAUSE
    1         rilascio 0.1.0
    3         rilascio 0.2.1 (tag errato)
    4         rilascio 0.2.0: MAC canonico, controllo configurazione
    ```

    La revisione 2 (0.2.0) è diventata la 4: Kubernetes riapplica la
    revisione precedente come nuova revisione.

5. **Rilascio 0.3.0**: dipendenze aggiornate dopo il controllo CVE (Tomcat
   11.0.25, Jackson 3.1.7, vedi [security-review.md](security-review.md)
   C7). `rollout status` → `successfully rolled out`, `/actuator/health` →
   `UP`, `GET /api/simulators` → `200`, nessun `ERROR` nei log.

6. **Verifica attraverso l'Ingress**, eseguita dopo aver installato il controller
   `ingress-nginx` (`controller-v1.12.1`, vedi [K8S_README.md](../K8S_README.md)),
   con `port-forward` su 8443 (HTTPS) e 8080 (HTTP):

    | Richiesta                                                  | Atteso                 | Ottenuto                                         |
    | ---------------------------------------------------------- | ---------------------- | ------------------------------------------------ |
    | `https://energymonitor.local:8443/`                        | pagina del frontend    | `200 text/html`                                  |
    | `https://energymonitor.local:8443/api/simulators`          | JSON dal backend       | `200`, lista dei dispositivi di TEST             |
    | `http://energymonitor.local:8080/`                         | redirect a HTTPS       | `308` → `https://energymonitor.local/`           |
    | `https://altro.local:8443/api/simulators` (host sbagliato) | rifiutata              | `404`                                            |
    | `https://127.0.0.1:8443/api/simulators` (nessun host)      | rifiutata              | `404`                                            |
    | certificato presentato per `energymonitor.local`           | il nostro, self-signed | `CN=energymonitor.local`, SAN DNS, TLS 1.3       |
    | certificato presentato per un host sconosciuto             | quello di default      | `Kubernetes Ingress Controller Fake Certificate` |

    Il certificato è stato letto con
    `openssl s_client -connect 127.0.0.1:8443 -servername energymonitor.local`.
    Il percorso completo frontend → backend → database di TEST attraverso
    l'Ingress è verificato in [configuration.md](configuration.md#integrazione-end-to-end).

## 6. Checklist di rilascio

### Prima

- [ ] `.\backend\gradlew.bat -p backend check` (macOS e Linux: `./backend/gradlew -p backend check`) superato (unit + integrazione)
- [ ] Immagine taggata con versione, non `latest` né `local`
- [ ] ConfigMap allineata a `config/test.env`
- [ ] Secret `energymonitor-postgres-secret` (con `JWT_SECRET`) e `energymonitor-tls` presenti
      (`kubectl get secret`)
- [ ] Database `energymonitor_test` esistente

### Durante

- [ ] Un componente alla volta
- [ ] `kubectl annotate ... kubernetes.io/change-cause=...`
- [ ] Osservare `kubectl rollout status` di ogni Deployment

### Dopo

- [ ] L'app risponde su `https://energymonitor.local:8443/`
- [ ] Routing corretto: `/` al frontend, `/api` al backend
- [ ] Nessun errore nuovo nei log
- [ ] Tag aggiornato in `k8s/deployment-*.yaml` e riga in §7

### Se qualcosa non va

- [ ] `kubectl rollout undo deployment/<nome>`
- [ ] Ripetere la verifica sulla versione ripristinata
- [ ] Annotare l'esito in §7

## 7. Registro dei rilasci

| Data       | Componente | Versione | Esito                         | Rollback eseguito? |
| ---------- | ---------- | -------- | ----------------------------- | ------------------ |
| 01/12/2026 | backend    | 0.1.0    | ok                            | no                 |
| 01/12/2026 | frontend   | 0.1.0    | ok                            | no                 |
| 01/12/2026 | backend    | 0.2.0    | ok                            | no                 |
| 01/12/2026 | backend    | 0.2.1    | fallito: immagine inesistente | sì, a 0.2.0        |
| 01/12/2026 | backend    | 0.3.0    | ok                            | no                 |
