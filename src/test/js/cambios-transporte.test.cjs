const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

function preparar() {
    const masiva = { id: 'masiva-form', method: 'post', elements: [], isConnected: true };
    const fila = { id: 'fila-1', method: 'post', elements: [], isConnected: true };
    const casillas = [1, 2].map(id => ({
        type: 'checkbox', name: 'programacionIds', value: String(id), checked: false,
        form: masiva, dataset: { tambienEnvia: 'fila-' + id }
    }));
    masiva.elements = casillas;
    const eventos = {};
    const ventana = {};
    const document = {
        forms: [masiva, fila],
        addEventListener(tipo, funcion) { eventos[tipo] = funcion; },
        querySelector() { return null; },
        createElement() { return { setAttribute() {}, addEventListener() {}, showModal() {} }; },
        body: { append() {} }
    };
    const window = { navigation: { addEventListener(tipo, funcion) { ventana[tipo] = funcion; } }, addEventListener(tipo, funcion) { ventana[tipo] = funcion; } };
    const script = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/cambios-formulario.js'), 'utf8');
    vm.runInNewContext(script, { document, window, queueMicrotask });
    assert.equal(ventana.beforeunload, undefined);
    function bloqueado(handler, target) {
        const evento = { target, cancelable: true, canIntercept: true, defaultPrevented: false, preventDefault() { this.defaultPrevented = true; } };
        handler(evento);
        return evento.defaultPrevented;
    }
    return {
        marcar(indice) { casillas[indice].checked = true; eventos.change({ target: casillas[indice] }); },
        envioBloqueado: () => bloqueado(eventos.submit, fila),
        salidaBloqueada: () => bloqueado(ventana.navigate, window)
    };
}

test('Enviar resuelve la selección de su fila y permite la redirección', () => {
    const pagina = preparar();
    pagina.marcar(0);
    assert.equal(pagina.salidaBloqueada(), true);
    assert.equal(pagina.envioBloqueado(), false);
    assert.equal(pagina.salidaBloqueada(), false);
});

test('Enviar sigue protegiendo la selección pendiente de otra persona', () => {
    const pagina = preparar();
    pagina.marcar(0);
    pagina.marcar(1);
    assert.equal(pagina.envioBloqueado(), true);
    assert.equal(pagina.salidaBloqueada(), true);
});
