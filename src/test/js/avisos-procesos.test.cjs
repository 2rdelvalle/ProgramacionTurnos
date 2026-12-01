const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const vm=require('node:vm');
const source=fs.readFileSync('src/main/resources/static/js/avisos-procesos.js','utf8');
function ejecutar(mensajes){
 const llamadas=[];
 const contenedor={hidden:false,addEventListener(){},querySelectorAll(){return mensajes.map(m=>({classList:{contains:()=>m.error},querySelector:()=>({textContent:m.texto})}));}};
 vm.runInNewContext(source,{document:{readyState:'complete',getElementById:()=>contenedor,querySelector:()=>null,querySelectorAll:()=>[]},window:{mdqAlert:(texto,opciones)=>llamadas.push({texto,opciones})}});
 return {llamadas,contenedor};
}
test('éxito confirmado se presenta en diálogo con OK',()=>{
 const r=ejecutar([{texto:'Se aprobaron 100 propuestas.',error:false}]);
 assert.equal(r.llamadas.length,1);assert.equal(r.llamadas[0].texto,'Se aprobaron 100 propuestas.');
 assert.equal(r.llamadas[0].opciones.textoAceptar,'OK');assert.equal(r.contenedor.hidden,true);
});
test('error prevalece sobre éxito y no se muestra éxito al cancelar sin respuesta',()=>{
 const r=ejecutar([{texto:'Completado',error:false},{texto:'Revise el horario',error:true}]);
 assert.equal(r.llamadas[0].texto,'Revise el horario');assert.equal(r.llamadas[0].opciones.icono,'error');
 assert.equal(ejecutar([]).llamadas.length,0);
});

test('entrar con mensajes vacíos u ocultos no abre un error',()=>{let cantidad=0;const nodos=[{textContent:'',hidden:false,getClientRects:()=>[1]},{textContent:'Mensaje de un formulario oculto',hidden:false,getClientRects:()=>[]}];vm.runInNewContext(source,{document:{readyState:'complete',getElementById:()=>null,querySelectorAll:()=>nodos},window:{mdqAlert:()=>cantidad++}});assert.equal(cantidad,0);});
