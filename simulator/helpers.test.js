// Test delle funzioni pure di helpers.js (node --test).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import {
    buildUrl,
    findSimulatorIdByMac,
    managementHeaders,
    normalizeMac,
    parseArgs,
    validateConfig,
} from './helpers.js';

test('normalizeMac ignora maiuscole/minuscole e il separatore', () => {
    assert.equal(normalizeMac('aa-bb-cc-dd-ee-ff'), 'AA:BB:CC:DD:EE:FF');
    assert.equal(normalizeMac(' AA:bb:CC:dd:EE:ff '), 'AA:BB:CC:DD:EE:FF');
});

test('findSimulatorIdByMac trova il dispositivo anche con MAC scritto diversamente', () => {
    const simulators = [
        { id: 1, macAddress: 'AA:BB:CC:DD:EE:01' },
        { id: 2, macAddress: 'AA:BB:CC:DD:EE:02' },
    ];
    assert.equal(findSimulatorIdByMac(simulators, 'aa-bb-cc-dd-ee-02'), 2);
    assert.equal(findSimulatorIdByMac(simulators, 'AA:BB:CC:DD:EE:99'), null);
    assert.equal(findSimulatorIdByMac([], 'AA:BB:CC:DD:EE:01'), null);
});

test('buildUrl non crea doppie barre', () => {
    assert.equal(
        buildUrl('http://localhost:8080/', '/api/simulators'),
        'http://localhost:8080/api/simulators'
    );
    assert.equal(
        buildUrl('http://localhost:8080', '/api/measurements'),
        'http://localhost:8080/api/measurements'
    );
});

test("managementHeaders aggiunge Authorization solo se c'è un token", () => {
    assert.deepEqual(managementHeaders(undefined), {
        'Content-Type': 'application/json',
    });
    assert.equal(managementHeaders('abc').Authorization, 'Bearer abc');
});

test('parseArgs legge le opzioni e usa i default', () => {
    assert.deepEqual(parseArgs([]), {
        config: 'devices.json',
        historyDays: 0,
        once: false,
    });
    assert.deepEqual(
        parseArgs(['--config', 'altro.json', '--history', '7', '--once']),
        {
            config: 'altro.json',
            historyDays: 7,
            once: true,
        }
    );
});

test('parseArgs rifiuta opzioni sconosciute o valori non validi', () => {
    assert.throws(() => parseArgs(['--boh']), /opzione sconosciuta/);
    assert.throws(() => parseArgs(['--history']), /richiede un valore/);
    assert.throws(() => parseArgs(['--history', '0']), /maggiore di zero/);
    assert.throws(() => parseArgs(['--history', 'tre']), /maggiore di zero/);
    assert.throws(
        () => parseArgs(['--config', '--once']),
        /richiede un valore/
    );
});

test('la configurazione di esempio è valida e ha una sorgente offline', () => {
    const exampleUrl = new URL('./devices.example.json', import.meta.url);
    const example = JSON.parse(readFileSync(exampleUrl, 'utf8'));
    assert.deepEqual(validateConfig(example), []);
    assert.ok(example.devices.length >= 3);
    assert.ok(example.devices.some(device => device.offline === true));
});

test('validateConfig segnala i campi mancanti o incoerenti', () => {
    const errors = validateConfig({
        apiUrl: '',
        intervalSeconds: 0,
        historyStepMinutes: 60,
        devices: [
            {
                name: 'D1',
                quantities: [{ quantity: 'power', unit: 'kW', min: 5, max: 1 }],
            },
        ],
    });
    assert.ok(errors.includes('apiUrl è obbligatorio'));
    assert.ok(
        errors.includes(
            'intervalSeconds deve essere un numero maggiore di zero'
        )
    );
    assert.ok(errors.includes('D1: ipAddress è obbligatorio'));
    assert.ok(errors.includes('D1: macAddress è obbligatorio'));
    assert.ok(errors.includes('D1, power: min deve essere minore di max'));

    const noDevices = {
        apiUrl: 'x',
        intervalSeconds: 1,
        historyStepMinutes: 1,
        devices: [],
    };
    assert.deepEqual(validateConfig(noDevices), [
        'devices deve contenere almeno un dispositivo',
    ]);
});
