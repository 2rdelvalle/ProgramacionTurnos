const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const path = require('node:path');
const script = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/inactividad.js'), 'utf8');

async function probarPulso(status) {
    const eventos = new Map();
    const salidas = [];
    const guardado = new Map();
    const aviso = {
        dataset: {grupo: 'prueba', ahora: Date.now(), hasta: Date.now() + 60000,
            token: 'csrf', pulso: '/sesion/actividad', salida: '/login?expirado'},
        open: false, addEventListener() {}
    };
    vm.runInNewContext(script, {
        document: {hidden: false, querySelector: () => aviso, addEventListener: (k, v) => eventos.set(k, v)},
        window: {addEventListener() {}}, location: {replace: url => salidas.push(url)},
        sessionStorage: {setItem() {}}, localStorage: {getItem: k => guardado.get(k), setItem: (k,v) => guardado.set(k,v)},
        fetch: async () => ({status, ok: false, redirected: false}), URLSearchParams, URL, setInterval() {}
    });
    await eventos.get('click')({isTrusted: true, target: {}});
    return {salidas, avisoCompartido: guardado.get('turnos.actividad.prueba')};
}

test('un pulso rechazado con 403 conserva las pestañas abiertas', async () => {
    const resultado = await probarPulso(403);
    assert.deepEqual(resultado.salidas, []);
    assert.notEqual(resultado.avisoCompartido, 'salir');
});

test('una sesión vencida por el servidor avisa a las demás pestañas', async () => {
    const resultado = await probarPulso(401);
    assert.deepEqual(resultado.salidas, ['/login?expirado']);
    assert.equal(resultado.avisoCompartido, 'salir');
});
