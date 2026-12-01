(function () {
  'use strict';
  document.querySelectorAll('[data-seleccion-masiva]').forEach(function (form) {
    var cajas=Array.from(form.querySelectorAll('input[name="ids"]:not(:disabled)'));
    var contador=form.querySelector('[data-cuenta-masiva]');
    var error=form.querySelector('[data-error-masiva]');
    if(!contador || !error)return;
    var pagina=form.querySelector('[data-marcar-pagina]');
    var enviando=false;
    function cantidad() { return cajas.filter(function(c){return c.checked;}).length; }
    function dias() {
      if(form.dataset.seleccionMasiva!=='programacion')return 1;
      var desde=form.elements.fecha.value, hasta=form.elements.hasta.value||desde;
      if(!desde)return 0;
      return Math.floor((Date.parse(hasta+'T00:00:00Z')-Date.parse(desde+'T00:00:00Z'))/86400000)+1;
    }
    function visibles() {return cajas.filter(function(c){var fila=c.closest('tr');return !fila || !fila.hidden;});}
    function actualizar() {
      var n=cantidad(), d=dias(), total=n*d;
      contador.textContent=n+' persona(s) seleccionada(s)'+(form.dataset.seleccionMasiva==='programacion'?' · '+Math.max(0,d)+' día(s) · '+Math.max(0,total)+' / 100 fichas':' · máximo 100');
      var mensaje=d<1?'La fecha final debe ser igual o posterior a la inicial.':total>100?'La selección supera 100 fichas. Reduzca las personas o los días.':'';
      error.textContent=mensaje;error.hidden=!mensaje;
      if(pagina){var v=visibles(), marcadas=v.filter(function(c){return c.checked;}).length;pagina.checked=v.length>0&&marcadas===v.length;pagina.indeterminate=marcadas>0&&marcadas<v.length;}
      cajas.forEach(function(c){var fila=c.closest('tr');if(fila)fila.classList.toggle('fila-seleccionada',c.checked);});
      return n>0 && d>0 && total<=100;
    }
    form.querySelectorAll('[data-marcar-todos]').forEach(function(b){b.addEventListener('click',function(){cajas.forEach(function(c){c.checked=true;});actualizar();});});
    form.querySelectorAll('[data-desmarcar]').forEach(function(b){b.addEventListener('click',function(){cajas.forEach(function(c){c.checked=false;});actualizar();});});
    if(pagina)pagina.addEventListener('change',function(){var marcado=pagina.checked;visibles().forEach(function(c){c.checked=marcado;});actualizar();});
    form.addEventListener('change',actualizar);
    form.addEventListener('submit',function(e){
      if(enviando || !actualizar()) {e.preventDefault();if(!enviando && cantidad()===0){error.textContent='Seleccione al menos una persona.';error.hidden=false;}return;}
      if(form.dataset.seleccionMasiva==='programacion' && form.elements.horaInicio.value===form.elements.horaFin.value){e.preventDefault();error.textContent='La hora de inicio y la de fin deben ser diferentes.';error.hidden=false;return;}
      enviando=true;form.setAttribute('aria-busy','true');
      if(e.submitter){e.submitter.textContent='Procesando selección…';e.submitter.disabled=true;}
    });
    var cuerpo=form.querySelector('tbody');
    if(cuerpo && window.MutationObserver)new MutationObserver(function(){if(pagina){var v=visibles(), n=v.filter(function(c){return c.checked;}).length;pagina.checked=v.length>0&&n===v.length;pagina.indeterminate=n>0&&n<v.length;}}).observe(cuerpo,{subtree:true,attributes:true,attributeFilter:['hidden']});
    actualizar();
  });
})();
