const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

function entorno() {
    function elemento() {
        const atributos = new Map();
        const nodos = new Map();
        return {
            children: [], style: {}, listeners: {},
            classList: { add() {}, remove() {}, contains() { return false; } },
            setAttribute(k, v) { atributos.set(k, v); },
            getAttribute(k) { return atributos.get(k); },
            removeAttribute(k) { atributos.delete(k); },
            addEventListener(k, fn) { this.listeners[k] = fn; },
            appendChild(child) { this.children.push(child); child.parentNode = this; },
            insertBefore(child) { this.appendChild(child); },
            querySelector(selector) {
                if (!nodos.has(selector)) {
                    const nodo = elemento();
                    nodo.parentNode = this;
                    nodos.set(selector, nodo);
                }
                return nodos.get(selector);
            }
        };
    }
    const document = {
        body: elemento(), readyState: 'loading', listeners: {},
        createElement: elemento,
        querySelector() { return null; }, querySelectorAll() { return []; },
        addEventListener(k, fn) { this.listeners[k] = fn; }, removeEventListener() {}
    };
    const window = { matchMedia: () => ({ matches: true }), addEventListener() {} };
    vm.runInNewContext(fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/app.js'), 'utf8'),
        { document, window, setTimeout() {}, requestAnimationFrame(fn) { fn(); } });
    return { document, window, elemento };
}

for (const metodo of ['mdqAlert', 'mdqConfirm', 'mdqPrompt']) {
    test(`${metodo} muestra el mensaje solicitado como texto`, () => {
        const { window, document } = entorno();
        window[metodo]('¿Confirmar <esta> operación?');
        assert.equal(document.body.children[0].querySelector('.mdq-msg').textContent,
            '¿Confirmar <esta> operación?');
    });
}

test('confirmar conserva el botón de envío y evita diálogos duplicados', async () => {
    const { window, document, elemento } = entorno();
    const form = elemento();
    form.matches = () => true;
    form.setAttribute('data-confirm', 'Guardar');
    const submitter = { name: 'accion', value: 'aprobar' };
    let envios = 0;
    form.requestSubmit = boton => {
        assert.equal(boton, submitter);
        assert.equal(form.getAttribute('data-mdq-ok'), '1');
        envios++;
    };
    let resolver;
    let dialogos = 0;
    window.mdqConfirm = () => { dialogos++; return new Promise(resolve => { resolver = resolve; }); };
    const evento = { target: form, submitter, preventDefault() {}, stopPropagation() {} };
    document.listeners.submit(evento);
    document.listeners.submit(evento);
    assert.equal(dialogos, 1);
    resolver(true);
    await Promise.resolve();
    assert.equal(envios, 1);
    assert.equal(form.getAttribute('data-mdq-ok'), undefined);
    assert.equal(form.getAttribute('data-mdq-pendiente'), undefined);
});

test('cancelar no envía el formulario y permite volver a confirmar', async () => {
    const { window, document, elemento } = entorno();
    const form = elemento();
    form.matches = () => true;
    form.requestSubmit = () => assert.fail('No debe enviar');
    window.mdqConfirm = () => Promise.resolve(false);
    document.listeners.submit({ target: form, preventDefault() {}, stopPropagation() {} });
    await Promise.resolve();
    assert.equal(form.getAttribute('data-mdq-pendiente'), undefined);
    assert.equal(form.getAttribute('data-mdq-ok'), undefined);
});
