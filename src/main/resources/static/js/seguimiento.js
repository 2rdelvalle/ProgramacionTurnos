(function () {
 'use strict';
 var menu=document.querySelector('[data-menu-campana]');if(!menu)return;
 var boton=menu.querySelector('[data-campana]'),panel=menu.querySelector('.campana-panel');
 var contador=menu.querySelector('[data-contador-campana]'),lista=menu.querySelector('[data-recientes-campana]'),estado=menu.querySelector('[data-estado-campana]'),avance=menu.querySelector('[data-campana-avance]');
 var clave='mardique.avisos.'+menu.getAttribute('data-usuario'),cursor=null,pendientes=0,audio=null,cargando=false,temporizador,ocultar,sonando=false;
 try{var guardado=JSON.parse(sessionStorage.getItem(clave)||'null');if(guardado){cursor=guardado.cursor;pendientes=0;}}catch(e){}
 function guardar(){try{sessionStorage.setItem(clave,JSON.stringify({cursor:cursor,pendientes:Math.min(1,pendientes)}));}catch(e){}}
 function reproducir(){
  if(sonando||!pendientes||!audio||audio.state!=='running')return;
  try{sonando=true;var oscilador=audio.createOscillator(),volumen=audio.createGain(),t=audio.currentTime;
   oscilador.type='triangle';oscilador.frequency.setValueAtTime(740,t);oscilador.frequency.setValueAtTime(1040,t+.18);
   volumen.gain.setValueAtTime(0,t);volumen.gain.linearRampToValueAtTime(.32,t+.03);volumen.gain.exponentialRampToValueAtTime(.001,t+.6);
   oscilador.connect(volumen);volumen.connect(audio.destination);oscilador.start(t);oscilador.stop(t+.62);
   pendientes--;guardar();setTimeout(function(){sonando=false;reproducir();},750);
  }catch(e){sonando=false;}
 }
 function habilitarAudio(){try{var Audio=window.AudioContext||window.webkitAudioContext;if(!Audio)return;if(!audio)audio=new Audio();if(audio.state==='suspended')audio.resume().then(reproducir).catch(function(){});else reproducir();}catch(e){}}
 document.addEventListener('pointerdown',habilitarAudio);document.addEventListener('keydown',habilitarAudio);
 function mostrar(aviso){if(!avance)return;var titulo=document.createElement('strong'),texto=document.createElement('span'),enlace=document.createElement('a');titulo.textContent=aviso.nombre;texto.textContent=aviso.mensaje||'';enlace.textContent='Ver notificaciones';enlace.href=boton.getAttribute('data-notificaciones-url');menu.querySelector('[data-contenido-avance]').replaceChildren(titulo,texto,enlace);avance.hidden=false;clearTimeout(ocultar);ocultar=setTimeout(function(){avance.hidden=true;},10000);}
 function cerrar(){panel.hidden=true;boton.setAttribute('aria-expanded','false');}
 function abrir(){clearTimeout(temporizador);panel.hidden=false;boton.setAttribute('aria-expanded','true');actualizar();}
 function actualizar(){
  if(cargando)return;cargando=true;
  var url=boton.getAttribute('data-resumen-url')+(cursor===null?'':'?despues='+encodeURIComponent(cursor));
  var control=new AbortController(),timeout=setTimeout(function(){control.abort();},10000);
  fetch(url,{headers:{Accept:'application/json'},cache:'no-store',signal:control.signal})
   .then(function(r){if(!r.ok||r.redirected)throw Error();return r.json();})
   .then(function(datos){
    var nuevos=datos.eventos||[];if(nuevos.length){pendientes=1;mostrar(nuevos[nuevos.length-1]);}
    if(Number.isFinite(Number(datos.cursor)))cursor=Number(datos.cursor);guardar();habilitarAudio();
    var total=Number(datos.total)||0;contador.textContent=total>99?'99+':'+'+total;contador.hidden=total===0;
    boton.setAttribute('aria-label','Notificaciones: '+total+' sin leer');lista.replaceChildren();estado.textContent=total?total+' notificaciones sin leer.':'No tiene notificaciones sin leer.';
    (datos.recientes||[]).forEach(function(r){var enlace=document.createElement('a');enlace.className='campana-item';enlace.href=boton.getAttribute('data-notificaciones-url');var titulo=document.createElement('strong'),detalle=document.createElement('span');titulo.textContent=r.nombre;detalle.textContent=r.mensaje||r.area||'';enlace.append(titulo,detalle);lista.appendChild(enlace);});
   }).catch(function(){estado.textContent='Reconectando las notificaciones…';}).finally(function(){clearTimeout(timeout);cargando=false;});
 }
 menu.querySelector('[data-cerrar-panel]').addEventListener('click',function(){
  cerrar();
  boton.focus();
 });
 menu.querySelector('[data-cerrar-avance]').addEventListener('click',function(){
  clearTimeout(ocultar);
  avance.hidden=true;
  boton.focus();
 });
 var lectura=menu.querySelector('[data-leer-avisos]');
 if(lectura)lectura.addEventListener('submit',function(e){e.preventDefault();var b=lectura.querySelector('button');b.disabled=true;var token=lectura.querySelector('input[name="_csrf"]');fetch(lectura.action+'/rapido',{method:'POST',headers:{'X-CSRF-TOKEN':token?token.value:'',Accept:'application/json'}}).then(function(r){if(!r.ok||r.redirected)throw Error();return r.json();}).then(function(){contador.hidden=true;estado.textContent='Actualizaciones marcadas como leídas.';actualizar();}).catch(function(){estado.textContent='No se pudieron marcar. Inténtelo de nuevo.';}).finally(function(){b.disabled=false;});});
 boton.addEventListener('mouseenter',abrir);menu.addEventListener('mouseleave',function(){temporizador=setTimeout(cerrar,250);});
 boton.addEventListener('click',function(){window.location.assign(boton.getAttribute('data-notificaciones-url'));});
 menu.addEventListener('focusin',function(){clearTimeout(temporizador);});menu.addEventListener('focusout',function(e){if(!menu.contains(e.relatedTarget))cerrar();});
 document.addEventListener('click',function(e){if(!menu.contains(e.target))cerrar();});document.addEventListener('keydown',function(e){if(e.key==='Escape'){cerrar();if(avance)avance.hidden=true;}});
 window.addEventListener('online',actualizar);window.addEventListener('focus',function(){habilitarAudio();actualizar();});document.addEventListener('visibilitychange',function(){if(!document.hidden){habilitarAudio();actualizar();}});
 actualizar();setInterval(actualizar,5000);
})();


(function () {
    'use strict';
    function mostrarHora(campo) {
        if (!campo || !campo.matches('input[type="time"], input[type="datetime-local"]')) return;
        if (campo.closest('[data-hora-nativa]')) return;
        var etiqueta = campo.nextElementSibling;
        if (!etiqueta || !etiqueta.classList.contains('hora-legible')) {
            etiqueta = document.createElement('small');
            etiqueta.className = 'hora-legible';
            etiqueta.setAttribute('aria-live', 'polite');
            campo.insertAdjacentElement('afterend', etiqueta);
        }
        var hora = campo.value.indexOf('T') >= 0 ? campo.value.split('T')[1] : campo.value;
        var partes = hora.split(':');
        if (!hora || partes.length < 2) { etiqueta.textContent = ''; return; }
        var h = Number(partes[0]);
        etiqueta.textContent = (h % 12 || 12) + ':' + partes[1] + (h >= 12 ? ' PM' : ' AM');
    }
    function iniciar(raiz) {
        raiz.querySelectorAll('input[type="time"], input[type="datetime-local"]').forEach(mostrarHora);
    }
    iniciar(document);
    document.addEventListener('input', function (e) { mostrarHora(e.target); });
    document.addEventListener('change', function (e) { mostrarHora(e.target); });
    new MutationObserver(function (cambios) {
        cambios.forEach(function (cambio) { cambio.addedNodes.forEach(function (nodo) {
            if (nodo.nodeType === 1 && !nodo.classList.contains('hora-legible')) iniciar(nodo);
        }); });
    }).observe(document.body, { childList: true, subtree: true });
})();

(function(){
 'use strict';
 document.querySelectorAll('[data-archivar-en]').forEach(function(item){
  var segundos=Number(item.getAttribute('data-archivar-en'));
  if(Number.isFinite(segundos)&&segundos>=0)setTimeout(function(){item.remove();},Math.min(segundos,300)*1000);
 });
})();
