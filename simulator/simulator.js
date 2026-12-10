// Simulatore di dispositivi EnergyMonitor.
// Legge i dispositivi da un file JSON esterno, li registra sul backend se serve
// e invia misure tramite le API REST, come farebbero dei sensori veri.
//
// Uso: node simulator.js [--config devices.json] [--history <giorni>] [--once]

import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { buildMeasurement, historyTimestamps } from './values.js';
import {
    buildUrl,
    findSimulatorIdByMac,
    managementHeaders,
    parseArgs,
    validateConfig,
} from './helpers.js';

const SIMULATORS_PATH = '/api/simulators';
const MEASUREMENTS_PATH = '/api/measurements';
const REQUEST_TIMEOUT_MS = 5000;
const MS_PER_SECOND = 1000;
const HTTP_CREATED = 201;
const EXIT_ERROR = 1;

// Token facoltativo per le chiamate di gestione dei dispositivi (dopo l'autenticazione).
const token = process.env.SIMULATOR_TOKEN;

/** Errore "atteso" da mostrare all'utente con un messaggio chiaro, senza stack trace. */
class SimulatorError extends Error {}

function log(message) {
    console.log(`[${new Date().toLocaleTimeString('it-IT')}] ${message}`);
}

function readConfig(path) {
    let text;
    try {
        text = readFileSync(path, 'utf8');
    } catch {
        throw new SimulatorError(
            `file di configurazione non trovato: ${path}\n` +
                "Crealo copiando l'esempio devices.example.json in devices.json (vedi simulator/README.md)"
        );
    }
    let config;
    try {
        config = JSON.parse(text);
    } catch (error) {
        throw new SimulatorError(
            `il file ${path} non è un JSON valido: ${error.message}`
        );
    }
    const errors = validateConfig(config);
    if (errors.length > 0) {
        throw new SimulatorError(
            `configurazione non valida:\n - ${errors.join('\n - ')}`
        );
    }
    return config;
}

/** Esegue una richiesta HTTP con timeout e restituisce { status, body }. */
async function request(url, options = {}) {
    const response = await fetch(url, {
        ...options,
        signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
    });
    const text = await response.text();
    let body = null;
    try {
        body = text ? JSON.parse(text) : null;
    } catch {
        body = text;
    }
    return { status: response.status, body };
}

/** Descrive un errore di rete in modo leggibile (es. backend spento). */
function describeNetworkError(error) {
    if (error.name === 'TimeoutError') {
        return `nessuna risposta entro ${REQUEST_TIMEOUT_MS / MS_PER_SECOND} secondi`;
    }
    const cause = error.cause?.code ?? error.cause?.message ?? error.message;
    return `backend non raggiungibile (${cause})`;
}

function describeRejection(response) {
    const reason = response.body?.errore ?? JSON.stringify(response.body);
    return `HTTP ${response.status} ${reason}`;
}

/**
 * Ricava il simulatorId di ogni dispositivo: lo cerca per MAC tra quelli già
 * registrati e, se manca, lo registra con POST /api/simulators.
 */
async function resolveSimulatorIds(config) {
    const headers = managementHeaders(token);
    let list;
    try {
        list = await request(buildUrl(config.apiUrl, SIMULATORS_PATH), {
            headers,
        });
    } catch (error) {
        throw new SimulatorError(
            `impossibile leggere i dispositivi da ${config.apiUrl}: ${describeNetworkError(error)}.\n` +
                'Controlla che il backend sia avviato e che apiUrl nel file di configurazione sia corretto.'
        );
    }
    if (list.status !== 200 || !Array.isArray(list.body)) {
        throw new SimulatorError(
            `GET ${SIMULATORS_PATH} ha risposto ${describeRejection(list)}` +
                (token
                    ? ''
                    : ' (se il backend richiede autenticazione imposta SIMULATOR_TOKEN)')
        );
    }

    const devices = [];
    for (const device of config.devices) {
        let simulatorId = findSimulatorIdByMac(list.body, device.macAddress);
        if (simulatorId !== null) {
            log(`${device.name}: già registrato con id ${simulatorId}`);
        } else {
            simulatorId = await registerDevice(config.apiUrl, device, headers);
        }
        if (simulatorId !== null) {
            devices.push({ ...device, simulatorId });
        }
    }
    return devices;
}

async function registerDevice(apiUrl, device, headers) {
    try {
        const response = await request(buildUrl(apiUrl, SIMULATORS_PATH), {
            method: 'POST',
            headers,
            body: JSON.stringify({
                ipAddress: device.ipAddress,
                macAddress: device.macAddress,
            }),
        });
        if (response.status === HTTP_CREATED) {
            log(`${device.name}: registrato con id ${response.body.id}`);
            return response.body.id;
        }
        log(
            `${device.name}: registrazione rifiutata, ${describeRejection(response)} (dispositivo escluso)`
        );
    } catch (error) {
        log(
            `${device.name}: registrazione fallita, ${describeNetworkError(error)} (dispositivo escluso)`
        );
    }
    return null;
}

/** Invia una misura e restituisce true se il backend l'ha accettata (201). */
async function sendMeasurement(apiUrl, device, measurement) {
    const prefix = `${device.name} | ${measurement.quantity} = ${measurement.value} ${measurement.unit}`;
    try {
        const response = await request(buildUrl(apiUrl, MEASUREMENTS_PATH), {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(measurement),
        });
        if (response.status === HTTP_CREATED) {
            return {
                accepted: true,
                message: `${prefix} → HTTP ${response.status} accettata`,
            };
        }
        return {
            accepted: false,
            message: `${prefix} → rifiutata, ${describeRejection(response)}`,
        };
    } catch (error) {
        return {
            accepted: false,
            message: `${prefix} → errore: ${describeNetworkError(error)}`,
        };
    }
}

/**
 * Invia lo storico degli ultimi `days` giorni. I dispositivi lavorano in parallelo,
 * le misure di uno stesso dispositivo una dopo l'altra. Anche i dispositivi
 * "offline" inviano lo storico: sono i dati raccolti prima che la sorgente si spegnesse.
 */
async function sendHistory(config, devices, days) {
    const timestamps = historyTimestamps(
        days,
        config.historyStepMinutes,
        new Date()
    );
    log(
        `Invio dello storico: ${days} giorni, un punto ogni ${config.historyStepMinutes} minuti`
    );

    const results = await Promise.all(
        devices.map(async device => {
            let accepted = 0;
            let rejected = 0;
            for (const date of timestamps) {
                for (const quantity of device.quantities) {
                    const measurement = buildMeasurement(
                        device.simulatorId,
                        quantity,
                        date
                    );
                    const result = await sendMeasurement(
                        config.apiUrl,
                        device,
                        measurement
                    );
                    if (result.accepted) {
                        accepted++;
                    } else {
                        rejected++;
                        log(result.message);
                    }
                }
            }
            log(
                `${device.name}: storico inviato, ${accepted} accettate, ${rejected} rifiutate`
            );
            return { accepted, rejected };
        })
    );

    const totalAccepted = results.reduce((sum, r) => sum + r.accepted, 0);
    const totalRejected = results.reduce((sum, r) => sum + r.rejected, 0);
    log(
        `Riepilogo storico: ${totalAccepted} misure accettate, ${totalRejected} rifiutate`
    );
}

/** Invia una misura per ogni grandezza del dispositivo, con l'ora attuale. */
async function sendCurrentValues(apiUrl, device) {
    const now = new Date();
    for (const quantity of device.quantities) {
        const result = await sendMeasurement(
            apiUrl,
            device,
            buildMeasurement(device.simulatorId, quantity, now)
        );
        log(result.message);
    }
}

/**
 * Avvia un ciclo indipendente per ogni dispositivo acceso. Un errore su un
 * dispositivo viene solo registrato nel log: gli altri continuano a inviare.
 */
function startLiveLoops(config, devices) {
    const intervalMs = config.intervalSeconds * MS_PER_SECOND;
    const timers = [];
    for (const device of devices) {
        if (device.offline) {
            log(
                `${device.name}: offline, non invia misure (sorgente non raggiungibile)`
            );
            continue;
        }
        const tick = () =>
            sendCurrentValues(config.apiUrl, device).catch(error =>
                log(`${device.name}: errore imprevisto, ${error.message}`)
            );
        tick();
        timers.push(setInterval(tick, intervalMs));
    }
    log(
        `Invio ogni ${config.intervalSeconds} secondi. Premi Ctrl+C per fermare.`
    );

    process.on('SIGINT', () => {
        timers.forEach(clearInterval);
        log('Simulatore fermato.');
        process.exit(0);
    });
}

async function main() {
    let options;
    try {
        options = parseArgs(process.argv.slice(2));
    } catch (error) {
        throw new SimulatorError(error.message);
    }
    const configPath = resolve(options.config);
    const config = readConfig(configPath);
    log(
        `Configurazione: ${configPath} (${config.devices.length} dispositivi, backend ${config.apiUrl})`
    );

    const devices = await resolveSimulatorIds(config);
    if (devices.length === 0) {
        throw new SimulatorError(
            'nessun dispositivo registrato: niente da inviare'
        );
    }

    if (options.historyDays > 0) {
        await sendHistory(config, devices, options.historyDays);
    }
    if (options.once) {
        log('Opzione --once: invio periodico non avviato.');
        return;
    }
    startLiveLoops(config, devices);
}

main().catch(error => {
    // Gli errori previsti (configurazione, backend spento, opzioni) mostrano solo il
    // messaggio; quelli imprevisti anche lo stack trace, utile per capire il problema.
    if (error instanceof SimulatorError) {
        console.error(`Errore: ${error.message}`);
    } else {
        console.error('Errore imprevisto:', error);
    }
    process.exitCode = EXIT_ERROR;
});
