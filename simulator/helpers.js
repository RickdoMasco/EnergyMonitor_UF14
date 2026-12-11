// Funzioni di supporto pure (senza rete né file): lettura delle opzioni da riga
// di comando, controllo della configurazione, confronto dei MAC, header HTTP.

export const DEFAULT_CONFIG_FILE = 'devices.json';

/**
 * Porta un MAC in forma canonica: maiuscolo e con ':' come separatore.
 * Esempio: "aa-bb-cc-dd-ee-ff" → "AA:BB:CC:DD:EE:FF" (la stessa forma usata dal backend).
 */
export function normalizeMac(macAddress) {
    return String(macAddress).trim().toUpperCase().replaceAll('-', ':');
}

/**
 * Cerca nell'elenco restituito da GET /api/simulators il dispositivo con il MAC
 * indicato e ne restituisce l'id, oppure null se non è registrato.
 */
export function findSimulatorIdByMac(simulators, macAddress) {
    const wanted = normalizeMac(macAddress);
    const found = simulators.find(
        simulator => normalizeMac(simulator.macAddress) === wanted
    );
    return found ? found.id : null;
}

/** Unisce l'indirizzo base del backend e un percorso, senza doppie barre. */
export function buildUrl(apiUrl, path) {
    return apiUrl.replace(/\/+$/, '') + path;
}

/**
 * Header per le chiamate di gestione dei dispositivi: se c'è un token aggiunge
 * "Authorization: Bearer <token>".
 */
export function managementHeaders(token) {
    const headers = { 'Content-Type': 'application/json' };
    if (token) {
        headers.Authorization = `Bearer ${token}`;
    }
    return headers;
}

/**
 * Legge le opzioni da riga di comando.
 *   --config <file>   file di configurazione (default devices.json)
 *   --history <giorni> invia prima lo storico degli ultimi N giorni
 *   --once            non avvia l'invio periodico
 * Lancia un Error con un messaggio in italiano se un'opzione non è valida.
 */
export function parseArgs(args) {
    const options = {
        config: DEFAULT_CONFIG_FILE,
        historyDays: 0,
        once: false,
    };
    for (let i = 0; i < args.length; i++) {
        const arg = args[i];
        if (arg === '--config') {
            options.config = requireValue(args, ++i, '--config');
        } else if (arg === '--history') {
            const days = Number(requireValue(args, ++i, '--history'));
            if (!Number.isInteger(days) || days <= 0) {
                throw new Error(
                    '--history richiede un numero intero di giorni maggiore di zero'
                );
            }
            options.historyDays = days;
        } else if (arg === '--once') {
            options.once = true;
        } else {
            throw new Error(`opzione sconosciuta: ${arg}`);
        }
    }
    return options;
}

function requireValue(args, index, optionName) {
    const value = args[index];
    if (value === undefined || value.startsWith('--')) {
        throw new Error(`${optionName} richiede un valore`);
    }
    return value;
}

/**
 * Controlla la configurazione letta dal file JSON e restituisce l'elenco degli
 * errori trovati (vuoto se è tutto a posto).
 */
export function validateConfig(config) {
    const errors = [];
    if (typeof config.apiUrl !== 'string' || config.apiUrl.trim() === '') {
        errors.push('apiUrl è obbligatorio');
    }
    if (!isPositiveNumber(config.intervalSeconds)) {
        errors.push('intervalSeconds deve essere un numero maggiore di zero');
    }
    if (!isPositiveNumber(config.historyStepMinutes)) {
        errors.push(
            'historyStepMinutes deve essere un numero maggiore di zero'
        );
    }
    if (!Array.isArray(config.devices) || config.devices.length === 0) {
        errors.push('devices deve contenere almeno un dispositivo');
        return errors;
    }
    config.devices.forEach((device, index) => {
        const label = device.name || `devices[${index}]`;
        if (!device.ipAddress)
            errors.push(`${label}: ipAddress è obbligatorio`);
        if (!device.macAddress)
            errors.push(`${label}: macAddress è obbligatorio`);
        if (
            !Array.isArray(device.quantities) ||
            device.quantities.length === 0
        ) {
            errors.push(
                `${label}: quantities deve contenere almeno una grandezza`
            );
            return;
        }
        device.quantities.forEach(quantity => {
            const name = quantity.quantity || '(senza nome)';
            if (!quantity.quantity || !quantity.unit) {
                errors.push(
                    `${label}: ogni grandezza richiede quantity e unit`
                );
            }
            if (
                !Number.isFinite(quantity.min) ||
                !Number.isFinite(quantity.max)
            ) {
                errors.push(
                    `${label}, ${name}: min e max devono essere numeri`
                );
            } else if (quantity.min >= quantity.max) {
                errors.push(`${label}, ${name}: min deve essere minore di max`);
            }
        });
    });
    return errors;
}

function isPositiveNumber(value) {
    return Number.isFinite(value) && value > 0;
}
