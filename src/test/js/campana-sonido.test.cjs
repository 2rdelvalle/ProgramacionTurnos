const test=require('node:test'),assert=require('node:assert/strict'),vm=require('node:vm'),fs=require('node:fs');
const source=fs.readFileSync('src/main/resources/static/js/seguimiento.js','utf8').split('\n})();')[0]+'\n})();';
function entorno(storage=new Map()){
 let respuesta={cursor:10,total:0,eventos:[],recientes:[]},poll,sonidos=0,url='',volumen=0,destino='';const eventos={},cola=[],peticiones=[];
 function nodo(){return {hidden:true,textContent:'',events:{},addEventListener(n,f){this.events[n]=f},setAttribute(){},getAttribute(n){return n==='data-usuario'?'7':'/notificaciones/area'},replaceChildren(){},append(){},appendChild(){},contains(){return true}};}
 const menu=nodo(),boton=nodo(),panel=nodo(),previa=nodo(),lectura=nodo(),leerBoton=nodo();lectura.action="/notificaciones/leidas";lectura.querySelector=s=>s==="button"?leerBoton:{value:"token-csrf"};menu.querySelector=s=>s==='[data-leer-avisos]'?lectura:s==='[data-campana]'?boton:s==='.campana-panel'?panel:s==='[data-campana-avance]'?previa:nodo();
 class Audio{constructor(){this.state='suspended';this.currentTime=0;}resume(){if(eventos.permitido)this.state='running';return Promise.resolve()}createGain(){return {gain:{setValueAtTime(){},linearRampToValueAtTime(v){volumen=v},exponentialRampToValueAtTime(){}},connect(){}}}createOscillator(){return {frequency:{setValueAtTime(){}},connect(){},start(){sonidos++},stop(){}}}}
 vm.runInNewContext(source,{document:{querySelector:()=>menu,addEventListener:(n,f)=>eventos[n]=f,createElement:nodo},window:{AudioContext:Audio,addEventListener(){},location:{assign:u=>destino=u}},sessionStorage:{getItem:k=>storage.get(k),setItem:(k,v)=>storage.set(k,v)},AbortController:class{signal={};abort(){}},fetch:async (u,opciones)=>{peticiones.push({url:u,opciones});url=u;return {ok:true,json:async()=>respuesta}},setTimeout:(f,ms)=>{if(ms===750)cola.push(f);return 1},clearTimeout(){},setInterval:(f,ms)=>{assert.equal(ms,5000);poll=f}});
 return {menu,boton,panel,previa,storage,lectura,leerBoton,peticiones,emitir:r=>{respuesta=r;poll()},activar:()=>{eventos.permitido=true;eventos.pointerdown()},drenar:()=>{while(cola.length)cola.shift()()},get sonidos(){return sonidos},get volumen(){return volumen},get url(){return url},get destino(){return destino}};
}
const esperar=()=>new Promise(r=>setImmediate(r));
test('avisos automáticos se conservan entre páginas y esperan desbloqueo de audio',async()=>{
 const a=entorno();await esperar();assert.equal(a.sonidos,0);
 a.emitir({cursor:11,total:1,eventos:[{id:11,nombre:'Comida',mensaje:'Cena asignada'}],recientes:[]});await esperar();assert.equal(a.previa.hidden,false);assert.equal(a.sonidos,0);
 const b=entorno(a.storage);assert.match(b.url,/despues=11/);await esperar();b.activar();await esperar();assert.equal(b.sonidos,0);
});
test('cada evento nuevo suena y clic abre notificaciones conservando hover',async()=>{
 const a=entorno();await esperar();a.activar();await esperar();
 a.emitir({cursor:13,total:3,eventos:[{id:11,nombre:'Aprobación'},{id:12,nombre:'Transporte'},{id:13,nombre:'Envío'}],recientes:[]});await esperar();a.drenar();assert.equal(a.sonidos,1);
 a.emitir({cursor:13,total:3,eventos:[],recientes:[]});await esperar();assert.equal(a.sonidos,1);
 a.boton.events.mouseenter();assert.equal(a.panel.hidden,false);a.boton.events.click();assert.equal(a.destino,'/notificaciones/area');
});

test('marcar como leídas desde la campana usa POST con CSRF sin navegar',async()=>{
 const a=entorno();await esperar();let evitado=false;
 a.lectura.events.submit({preventDefault(){evitado=true}});await esperar();
 assert.equal(evitado,true);const p=a.peticiones.find(p=>p.opciones.method==='POST');
 assert.equal(p.url,'/notificaciones/leidas/rapido');assert.equal(p.opciones.headers['X-CSRF-TOKEN'],'token-csrf');assert.equal(a.destino,'');assert.equal(a.leerBoton.disabled,false);
});

test('la vista previa no activa el desplegable de la campana',async()=>{const a=entorno();await esperar();assert.equal(a.menu.events.mouseenter,undefined);assert.equal(a.previa.events.mouseenter,undefined);assert.equal(typeof a.boton.events.mouseenter,'function');});
