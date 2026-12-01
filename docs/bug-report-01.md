# Bug report — 01

| Progetto       | Team / cliente                      | Data       | Versione | Autore                 |
| -------------- | ----------------------------------- | ---------- | -------- | ---------------------- |
| Energy Monitor | TEnergy / AlpEnergia Servizi S.p.A. | 01/12/2026 | v0.1     | _Alessandro Passerini_ |

## Sintomo

Lo stesso dispositivo si può registrare due volte. Basta scrivere il MAC
address con un formato diverso (minuscole, `-` al posto di `:`). Nella lista
dei sensori compaiono due dispositivi distinti con lo stesso MAC.

## Passi per riprodurre

1. `POST /api/simulators` con `{"ipAddress":"192.168.1.10","macAddress":"AA:BB:CC:DD:EE:FF"}` → `201 Created`
2. `POST /api/simulators` con `{"ipAddress":"192.168.1.11","macAddress":"aa-bb-cc-dd-ee-ff"}`
3. Atteso `409 Conflict` (MAC già registrato), ottenuto `201 Created`: nel
   database ci sono due righe per lo stesso dispositivo fisico.

Riprodotto in modo affidabile dal test di integrazione qui sotto, prima della
correzione: `Status expected:<409> but was:<201>`.

## Causa

`BackendService.createSimulator` controllava i duplicati con
`existsByMacAddressIgnoreCase(macAddress)` sul valore così come arrivava. Il
confronto ignorava le maiuscole ma non il separatore. La validazione
(`MAC_ADDRESS_PATTERN` in `BackendRequests`) accetta sia `:` sia `-`, quindi
`AA:BB:CC:DD:EE:FF` e `aa-bb-cc-dd-ee-ff` risultavano due stringhe diverse. Lo
stesso valore non normalizzato veniva poi salvato.

## Correzione

Il MAC viene ridotto alla forma canonica `AA:BB:CC:DD:EE:FF` (maiuscolo,
separatore `:`) prima del controllo duplicati e del salvataggio
(`domain/MacAddress.normalize`, usato in `BackendService.createSimulator`).
Aggiunto il test di regressione
`MeasurementApiTests.rejectsDuplicateMacAddressWrittenInAnotherFormat`.

Limite noto: le righe salvate **prima** della correzione con il separatore `-`
restano come sono. Un MAC già salvato come `aa-bb-…` non viene riconosciuto
come duplicato di `AA:BB:…`. In DEV basta ricreare i dati. Prima di avere dati
reali serve una migrazione che normalizzi la colonna `mac_address`.

## Test aggiunto

| Test                                                                         | Percorso                                                                             | Verifica                                                                                         |
| ---------------------------------------------------------------------------- | ------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------ |
| `rejectsDuplicateMacAddressWrittenInAnotherFormat`                           | `backend/src/integrationTest/java/it/energymonitor/backend/MeasurementApiTests.java` | via API, su PostgreSQL reale: il secondo MAC in altro formato riceve `409` e resta una sola riga |
| `savesMacAddressInCanonicalForm`, `checksDuplicateMacAddressInCanonicalForm` | `backend/src/test/java/it/energymonitor/backend/service/BackendServiceTests.java`    | unit: il service salva e confronta la forma canonica                                             |
| `MacAddressTests` (3 casi)                                                   | `backend/src/test/java/it/energymonitor/backend/domain/MacAddressTests.java`         | unit: separatori, maiuscole, spazi                                                               |

Verificato davvero il 01/12/2026 sul test di integrazione:

- **senza la correzione** (riga di `createSimulator` riportata a
  `normalizeRequired(...)`): `rejectsDuplicateMacAddressWrittenInAnotherFormat() FAILED`;
- **con la correzione**: `BUILD SUCCESSFUL`.

## Verifica di regressione

Suite completa eseguita il 01/12/2026 con `gradlew check`: **31/31 test
passano**.

- 15 unit (`test`)
- 16 di integrazione su PostgreSQL 17 con Testcontainers (`integrationTest`),
  incluso quello nuovo
