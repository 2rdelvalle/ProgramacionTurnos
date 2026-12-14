const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

function entorno() {
    const eventos = {};
    const formulario = {
        getAttribute: () => '/mi-app/programaciones/candidatos',
        addEventListener(k, fn) { (eventos[k] ||= []).push(fn); }
    };
    const solicitudes = [];
    const document = {
        getElementById(id) {
            if (id === 'formulario-lote') return formulario;
            if (id === 'fichas') return { querySelectorAll: () => [] };
            return null;
        },
        createElement: () => ({ dataset: {} })
    };
    const motivo={value:"",disabled:true,required:false};
    const bloque={hidden:false,style:{},querySelector:s=>s==="textarea"?motivo:null};
    const persona = {
        selectedOptions: [],
        value: '', children: [],
        set innerHTML(value) { this.children = []; this.value = ''; },
        appendChild(opcion) { this.children.push(opcion); }
    };
    const campos = {
        areaId: { value: '1' }, fecha: { value: '2026-12-31' },
        horaInicio: { value: '23:00' }, horaFin: { value: '01:00' },
        fechaFin: { value: '' }, colaboradorId: persona
    };
    const aviso = {};
    const ficha = {
        querySelector(selector) {
            if (selector === '[data-compatibilidad]') return aviso;
            if(selector === "[data-excepcion]")return bloque;
            const sufijo = selector.match(/\[name\$="\.(\w+)"\]/);
            return sufijo ? campos[sufijo[1]] || null : null;
        }
    };
    vm.runInNewContext(fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/lote.js'), 'utf8'), {
        document, window: {}, URLSearchParams,
        fetch(url) { return new Promise((resolve, reject) => solicitudes.push({ url, resolve, reject })); }
    });
    const cambiar = () => eventos.change.forEach(fn => fn({ target: {
        closest: () => ficha,
        matches: selector => selector === 'select, input[type=date], input[type=time]'
    } }));
    const elegir=excepcion=>{persona.selectedOptions=[{value:"1",dataset:{requiereExcepcion:excepcion}}];eventos.change.forEach(fn=>fn({target:{closest:()=>ficha,matches:s=>s==='[name$=".colaboradorId"]'}}));};
    return { cambiar, elegir, motivo, bloque, solicitudes, campos, persona, aviso };
}

const esperar = () => new Promise(resolve => setImmediate(resolve));
const responder = (solicitud, nombre) => solicitud.resolve({ ok: true, json: async () => [{
    id: 1, nombreCompleto: nombre, horasEjecutadas: 0, disponible: true, cumpleAptitud: true
}] });

test('consulta el día siguiente para un turno que cruza medianoche y conserva el prefijo', () => {
    const e = entorno();
    e.cambiar();
    const url = new URL(e.solicitudes[0].url, 'http://localhost');
    assert.equal(url.pathname, '/mi-app/programaciones/candidatos');
    assert.equal(url.searchParams.get('fin'), '2027-01-01T01:00');
});

test('respeta la fecha final explícita de una propuesta de varios días', () => {
    const e = entorno();
    e.campos.fechaFin.value = '2027-01-03';
    e.cambiar();
    assert.equal(new URL(e.solicitudes[0].url, 'http://localhost').searchParams.get('fin'), '2027-01-03T01:00');
});

test('una respuesta antigua no sustituye los candidatos de la última consulta', async () => {
    const e = entorno();
    e.cambiar();
    e.campos.areaId.value = '2';
    e.cambiar();
    responder(e.solicitudes[1], 'Área nueva');
    await esperar();
    responder(e.solicitudes[0], 'Área anterior');
    await esperar();
    assert.match(e.persona.children[0].textContent, /Área nueva/);
});

test('vaciar el área invalida consultas pendientes y limpia el selector', async () => {
    const e = entorno();
    e.cambiar();
    e.campos.areaId.value = '';
    e.cambiar();
    responder(e.solicitudes[0], 'Área anterior');
    await esperar();
    assert.equal(e.persona.children.length, 0);
    assert.match(e.aviso.textContent, /Seleccione área y fecha/);
});

test('un error de una consulta anterior no borra el resultado vigente', async () => {
    const e = entorno();
    e.cambiar();
    e.campos.areaId.value = '2';
    e.cambiar();
    responder(e.solicitudes[1], 'Actual');
    await esperar();
    const aviso = e.aviso.textContent;
    e.solicitudes[0].reject(new Error('falló la solicitud antigua'));
    await esperar();
    assert.equal(e.aviso.textContent, aviso);
});

test('la excepción siempre es visible y solo es obligatoria para quien la necesita',()=>{const e=entorno();e.elegir('0');assert.equal(e.bloque.hidden,false);assert.equal(e.motivo.disabled,true);e.elegir('1');assert.equal(e.motivo.disabled,false);assert.equal(e.motivo.required,true);e.motivo.value='Justificación';e.elegir('0');assert.equal(e.motivo.required,false);assert.equal(e.motivo.value,'');});
test('selector muestra horas reales y signos comparados con el promedio',async()=>{const e=entorno();e.cambiar();e.solicitudes[0].resolve({ok:true,json:async()=>[0,5,10].map((h,i)=>({id:i+1,nombreCompleto:'Persona '+i,horasEjecutadas:h,cumpleAptitud:i!==2,disponible:true}))});await esperar();assert.match(e.persona.children[0].textContent,/− .*0 h/);assert.match(e.persona.children[1].textContent,/= .*5 h/);assert.match(e.persona.children[2].textContent,/\+ .*10 h.*Sin aptitud/);});
