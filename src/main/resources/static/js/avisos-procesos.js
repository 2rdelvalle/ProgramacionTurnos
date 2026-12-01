(function () {
    'use strict';
    function mostrar() {
        var contenedor=document.getElementById('lytAvisos');
        var avisos=contenedor?Array.from(contenedor.querySelectorAll('.lyt-aviso')):[];
        if(contenedor)contenedor.addEventListener('click',function(e){var b=e.target.closest('.lyt-aviso__cerrar');if(b)b.closest('.lyt-aviso').hidden=true;});
        if(typeof window.mdqAlert!=='function')return;
        var errores=avisos.filter(function(a){return a.classList.contains('lyt-aviso--error');});
        var lista=errores.length?errores:avisos;
        var texto=lista.map(function(a){return a.querySelector('.lyt-aviso__texto').textContent.trim();}).filter(Boolean).join('\n');
        if(!texto){var validaciones=Array.from(document.querySelectorAll('.campo__error, .alerta--error')).filter(function(n){return n.textContent.trim() && !n.hidden && n.getClientRects().length>0;});if(validaciones.length){texto=validaciones.map(function(n){return n.textContent.trim();}).join('\n');errores=validaciones;}}
        if(!texto)return;
        if(contenedor)contenedor.hidden=true;
        window.mdqAlert(texto,{titulo:errores.length?'No se pudo completar':'Operación completada',icono:errores.length?'error':'success',textoAceptar:'OK'});
    }
    if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',mostrar);else mostrar();
})();
