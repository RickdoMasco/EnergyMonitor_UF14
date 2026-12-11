// Generazione dei valori simulati.
// Tutte le funzioni di questo file sono "pure": non leggono l'orologio, non fanno
// chiamate di rete e ricevono il generatore casuale come parametro. Così i test
// possono passare una data e un numero casuale fissi e ottenere sempre lo stesso risultato.

const HOURS_PER_DAY = 24;
const MINUTES_PER_HOUR = 60;
const MS_PER_MINUTE = 60 * 1000;
const MINUTES_PER_DAY = HOURS_PER_DAY * MINUTES_PER_HOUR;

// Ora del giorno (0-23) in cui ogni grandezza raggiunge il suo massimo.
// Consumi e potenza hanno il picco nelle ore lavorative, la temperatura nel
// primo pomeriggio, l'umidità all'alba (quando l'aria è più fresca).
const PEAK_HOUR_BY_QUANTITY = {
    energy_consumption: 13,
    power: 13,
    temperature: 15,
    humidity: 5,
};
const DEFAULT_PEAK_HOUR = 13;

// Quota dell'intervallo min–max usata da ciascuna componente del valore:
// una base fissa, l'andamento giornaliero e un rumore casuale (in più o in meno).
const BASE_SHARE = 0.1;
const DAILY_SHARE = 0.7;
const NOISE_SHARE = 0.1;

const DECIMALS_FACTOR = 100;

/** Arrotonda un numero a 2 decimali. */
export function roundToTwoDecimals(value) {
    return Math.round(value * DECIMALS_FACTOR) / DECIMALS_FACTOR;
}

/** Limita un valore all'intervallo [min, max]. */
export function clamp(value, min, max) {
    return Math.min(max, Math.max(min, value));
}

/**
 * Fattore giornaliero tra 0 e 1: vale 1 all'ora di picco della grandezza e 0
 * dodici ore dopo (una sinusoide sull'ora del giorno, nel fuso orario locale).
 */
export function dailyFactor(quantityName, date) {
    const peakHour = PEAK_HOUR_BY_QUANTITY[quantityName] ?? DEFAULT_PEAK_HOUR;
    const hourOfDay = date.getHours() + date.getMinutes() / MINUTES_PER_HOUR;
    const angle = (2 * Math.PI * (hourOfDay - peakHour)) / HOURS_PER_DAY;
    return (1 + Math.cos(angle)) / 2;
}

/**
 * Genera un valore realistico per una grandezza.
 *
 * @param {{quantity: string, min: number, max: number}} quantity configurazione della grandezza
 * @param {Date} date istante della misura (decide l'andamento giornaliero)
 * @param {() => number} random generatore casuale tra 0 e 1 (di default Math.random)
 * @returns {number} valore con 2 decimali, sempre compreso tra min e max
 */
export function generateValue(quantity, date, random = Math.random) {
    const { min, max } = quantity;
    const range = max - min;
    const noise = (random() * 2 - 1) * NOISE_SHARE;
    const share =
        BASE_SHARE + DAILY_SHARE * dailyFactor(quantity.quantity, date) + noise;
    const value = min + range * share;
    return clamp(roundToTwoDecimals(clamp(value, min, max)), min, max);
}

/**
 * Costruisce il corpo JSON di POST /api/measurements per una grandezza.
 */
export function buildMeasurement(
    simulatorId,
    quantity,
    date,
    random = Math.random
) {
    return {
        simulatorId,
        quantity: quantity.quantity,
        value: generateValue(quantity, date, random),
        unit: quantity.unit,
        measuredAt: date.toISOString(),
    };
}

/**
 * Istanti dello storico: dagli ultimi `days` giorni fino a `now` (escluso),
 * un istante ogni `stepMinutes` minuti, dal più vecchio al più recente.
 */
export function historyTimestamps(days, stepMinutes, now) {
    const totalSteps = Math.floor((days * MINUTES_PER_DAY) / stepMinutes);
    const timestamps = [];
    for (let step = totalSteps; step >= 1; step--) {
        timestamps.push(
            new Date(now.getTime() - step * stepMinutes * MS_PER_MINUTE)
        );
    }
    return timestamps;
}
