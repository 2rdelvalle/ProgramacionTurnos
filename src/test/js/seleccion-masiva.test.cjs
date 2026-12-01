const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');const vm=require('node:vm');const path=require('node:path');
function entorno(n=3){
  const nodo=()=>({listeners:{},addEventListener(k,f){this.listeners[k]=f;},textContent:'',hidden:false,checked:false});
  const contador=nodo(),error=nodo(),pagina=nodo(),todos=nodo(),ninguno=nodo();
  const cajas=Array.from({length:n},(_,i)=>{const fila={hidden:i>=2,classList:{toggle(){}}};return {checked:false,closest(){return fila;}};});
  const form={dataset:{seleccionMasiva:'programacion'},elements:{fecha:{value:'2030-01-01'},hasta:{value:''},horaInicio:{value:'07:00'},horaFin:{value:'19:00'}},listeners:{},setAttribute(){},addEventListener(k,f){this.listeners[k]=f;},querySelector(s){return {'[data-cuenta-masiva]':contador,'[data-error-masiva]':error,'[data-marcar-pagina]':pagina}[s]||null;},querySelectorAll(s){if(s.startsWith('input'))return cajas;return s==='[data-marcar-todos]'?[todos]:[ninguno];}};
  vm.runInNewContext(fs.readFileSync(path.join(__dirname,'../../main/resources/static/js/seleccion-masiva.js'),'utf8'),{document:{querySelectorAll(){return [form];}},window:{}});
  const enviar=()=>{const evento={prevented:false,preventDefault(){this.prevented=true;},submitter:nodo()};form.listeners.submit(evento);return evento;};
  return {form,cajas,contador,error,pagina,todos,ninguno,enviar};
}
test('seleccionar página excluye las filas ocultas por paginación',()=>{const e=entorno();e.pagina.checked=true;e.pagina.listeners.change();assert.deepEqual(e.cajas.map(c=>c.checked),[true,true,false]);});
test('seleccionar todo incluye otras páginas y comunica el total',()=>{const e=entorno();e.todos.listeners.click();assert.ok(e.cajas.every(c=>c.checked));assert.match(e.contador.textContent,/3 persona/);});
test('bloquea personas por días superiores a cien sin enviar un lote parcial',()=>{const e=entorno(60);e.form.elements.hasta.value='2030-01-02';e.todos.listeners.click();assert.equal(e.enviar().prevented,true);assert.match(e.error.textContent,/100/);});
test('exige selección y permite corregirla antes de enviar',()=>{const e=entorno();assert.equal(e.enviar().prevented,true);e.todos.listeners.click();assert.equal(e.enviar().prevented,false);assert.equal(e.enviar().prevented,true);});
test('impide rangos invertidos y horas idénticas',()=>{const e=entorno();e.todos.listeners.click();e.form.elements.hasta.value='2029-12-31';assert.equal(e.enviar().prevented,true);e.form.elements.hasta.value='';e.form.elements.horaFin.value='07:00';assert.equal(e.enviar().prevented,true);});
