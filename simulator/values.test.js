// Test delle funzioni pure di values.js (node --test).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
    buildMeasurement,
    dailyFactor,
    generateValue,
    historyTimestamps,
    roundToTwoDecimals,
} from './values.js';

const POWER = { quantity: 'power', unit: 'kW', min: 1, max: 25 };
const HUMIDITY = { quantity: 'humidity', unit: '%', min: 30, max: 60 };
const QUANTITIES = [
    { quantity: 'energy_consumption', unit: 'kWh', min: 0.5, max: 12 },
    POWER,
    { quantity: 'temperature', unit: 'Cel', min: -5.25, max: 3.75 },
    HUMIDITY,
    { quantity: 'sconosciuta', unit: 'x', min: 0, max: 0.01 },
];
const MIDDLE_RANDOM = () => 0.5;
const MINUTES_PER_DAY = 24 * 60;
const MINUTE_STEP = 7;

/** Data locale del 15 gennaio 2026 all'ora indicata. */
function at(hour, minutes = 0) {
    return new Date(2026, 0, 15, hour, minutes);
}

/** Generatore casuale ripetibile (LCG), per avere test deterministici. */
function seededRandom(seed) {
    const modulus = 2 ** 32;
    let state = seed;
    return () => {
        state = (state * 1664525 + 1013904223) % modulus;
        return state / modulus;
    };
}

test('i valori restano sempre tra min e max per ogni ora e molti valori casuali', () => {
    const random = seededRandom(42);
    const generators = [
        random,
        random,
        random,
        () => 0,
        () => 0.999999,
        MIDDLE_RANDOM,
    ];
    for (const quantity of QUANTITIES) {
        for (let minute = 0; minute < MINUTES_PER_DAY; minute += MINUTE_STEP) {
            for (const rnd of generators) {
                const value = generateValue(quantity, at(0, minute), rnd);
                assert.ok(
                    value >= quantity.min && value <= quantity.max,
                    `${quantity.quantity}: ${value} fuori da [${quantity.min}, ${quantity.max}]`
                );
            }
        }
    }
});

test('la potenza nelle ore di punta è maggiore che di notte', () => {
    const peak = generateValue(POWER, at(13), MIDDLE_RANDOM);
    const night = generateValue(POWER, at(1), MIDDLE_RANDOM);
    assert.ok(peak > night, `picco ${peak} non maggiore della notte ${night}`);
});

test("l'umidità ha il massimo all'alba e il minimo nel pomeriggio", () => {
    const dawn = generateValue(HUMIDITY, at(5), MIDDLE_RANDOM);
    const afternoon = generateValue(HUMIDITY, at(17), MIDDLE_RANDOM);
    assert.ok(dawn > afternoon);
});

test('il fattore giornaliero vale 1 al picco e 0 dodici ore dopo', () => {
    assert.equal(dailyFactor('power', at(13)), 1);
    assert.ok(dailyFactor('power', at(1)) < 1e-9);
});

test('i valori hanno al massimo 2 decimali', () => {
    const random = seededRandom(7);
    for (let hour = 0; hour < 24; hour++) {
        const value = generateValue(POWER, at(hour, 17), random);
        assert.equal(value, roundToTwoDecimals(value));
    }
    assert.equal(roundToTwoDecimals(3.14159), 3.14);
    assert.equal(roundToTwoDecimals(2.006), 2.01);
});

test('buildMeasurement prepara il corpo di POST /api/measurements', () => {
    const date = new Date('2026-01-15T12:00:00.000Z');
    const measurement = buildMeasurement(3, POWER, date, MIDDLE_RANDOM);
    assert.deepEqual(measurement, {
        simulatorId: 3,
        quantity: 'power',
        value: generateValue(POWER, date, MIDDLE_RANDOM),
        unit: 'kW',
        measuredAt: '2026-01-15T12:00:00.000Z',
    });
});

test('historyTimestamps genera un punto per passo, nel passato e in ordine', () => {
    const now = new Date('2026-01-15T12:00:00.000Z');
    const timestamps = historyTimestamps(2, 60, now);
    assert.equal(timestamps.length, 48);
    assert.equal(timestamps[0].toISOString(), '2026-01-13T12:00:00.000Z');
    assert.equal(timestamps.at(-1).toISOString(), '2026-01-15T11:00:00.000Z');
    for (let i = 1; i < timestamps.length; i++) {
        assert.ok(timestamps[i] > timestamps[i - 1]);
    }
    assert.ok(timestamps.every(date => date < now));
});
