const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),vm=require('node:vm'),path=require('node:path');
const codigo=fs.readFileSync(path.join(__dirname,'../../main/resources/static/js/app.js'),'utf8');
function montar(bloques){
 const nodo=()=>({children:[],dataset:{},hidden:false,listeners:{},classList:{contains:()=>false},addEventListener(k,f){this.listeners[k]=f},appendChild(n){this.children.push(n)},insertBefore(n){this.children.push(n)},scrollIntoView(){}});
 const filas=Array.from({length:25},nodo),padre=nodo(),contenedor=nodo();contenedor.parentNode=padre;contenedor.getAttribute=()=>'.fila';contenedor.querySelectorAll=()=>filas;
 const tabla={tBodies:[{rows:filas}],parentNode:{parentNode:padre,classList:{contains:()=>true}}};
 const document={readyState:'complete',createElement:nodo,querySelector:s=>s==='[data-paginar=".operacion-linea"]'&&bloques?contenedor:null,querySelectorAll:s=>s==='table.tabla'?(bloques?[]:[tabla]):s==='[data-paginar]'?(bloques?[contenedor]:[]):[],addEventListener(){}};
 const inicio=codigo.indexOf('var refrescarPaginasBloques = []');
 const fin=codigo.indexOf('function normalizar(texto)',inicio);
 vm.runInNewContext(codigo.slice(inicio,fin),{document});
 return {filas,barra:padre.children[0]};
}
for(const bloques of [false,true])test('pagina siguiente y anterior '+(bloques?'bloques':'tabla'),()=>{
 const {filas,barra}=montar(bloques);const visibles=()=>filas.flatMap((f,i)=>f.hidden?[]:[i]);
 const tamano=bloques?5:10;
 assert.deepEqual(visibles(),Array.from({length:tamano},(_,i)=>i));
 barra.children[2].listeners.click();assert.deepEqual(visibles(),Array.from({length:tamano},(_,i)=>i+tamano));
 barra.children[2].listeners.click();assert.deepEqual(visibles(),bloques?[10,11,12,13,14]:[20,21,22,23,24]);if(!bloques)assert.equal(barra.children[2].disabled,true);
 barra.children[0].listeners.click();assert.equal(visibles()[0],tamano);
});
test('estilo de operaciones no fuerza display sobre tarjetas ocultas',()=>{
 const css=fs.readFileSync(path.join(__dirname,'../../main/resources/static/css/entrega.css'),'utf8');
 assert.doesNotMatch(css,/\.operacion-linea\s*\{[^}]*display\s*:\s*grid\s*!important/);
 assert.match(css,/\[hidden\]\s*\{\s*display\s*:\s*none\s*!important/);
});
