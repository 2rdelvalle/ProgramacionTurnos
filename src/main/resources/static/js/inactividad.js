(() => {
  const aviso = document.querySelector('#aviso-inactividad');
  if (!aviso?.dataset.grupo) return;
  const clave = 'turnos.actividad.' + aviso.dataset.grupo;
  const diferencia = Date.now() - (Number(aviso.dataset.ahora) || Date.now());
  let hasta = Number(aviso.dataset.hasta) + diferencia;
  let advertir = Number(aviso.dataset.aviso) ? Number(aviso.dataset.aviso) + diferencia : hasta - 30000;
  let ultimaEdicion = false;
  let pendiente = false;
  let enviando = false;
  let ultimoPulso = 0;
  let saliendo = false;

  function compartir(valor) {
    try { localStorage.setItem(clave, String(valor)); } catch {}
  }
  function salir() {
    if (saliendo) return;
    saliendo = true;
    if (window.dispatchEvent) window.dispatchEvent(new Event('sesion-expirada'));
    location.replace(aviso.dataset.salida);
  }
  function actualizar() {
    if (saliendo) return;
    const segundos = Math.ceil((hasta - Date.now()) / 1000);
    if (segundos <= 0) { salir(); return; }
    if (Date.now() >= advertir) {
      const cambios = Boolean(window.hayCambiosPendientes?.());
      document.querySelector('#avisoCambios[open]')?.close();
      document.querySelector('#titulo-inactividad').textContent = cambios ? 'Tienes cambios sin guardar' : '¿Sigues ahí?';
      document.querySelector('#datos-pendientes-inactividad').hidden = !cambios;
      document.querySelector('#segundos-inactividad').textContent = Math.floor(segundos / 60) + ':' + String(segundos % 60).padStart(2, '0');
      if (!aviso.open) aviso.showModal();
    } else if (aviso.open) aviso.close();
  }
  async function actividad(evento) {
    if (!evento.isTrusted || document.hidden || saliendo) return;
    const ahora = Date.now();
    if (ahora >= hasta) { actualizar(); return; }
    if (ahora >= advertir && !aviso.open) actualizar();
    if (aviso.open && !evento.target.closest?.('#continuar-sesion')) return;
    const editando = Boolean(window.hayCambiosPendientes?.());
    if (enviando) { if (editando !== ultimaEdicion) pendiente = true; return; }
    if (!aviso.open && editando === ultimaEdicion && ahora - ultimoPulso < 1500) return;
    const token = aviso.dataset.token;
    if (!token) return;
    ultimoPulso = ahora;
    enviando = true;
    ultimaEdicion = editando;
    try {
      const r = await fetch(aviso.dataset.pulso, {
        method: 'POST', body: new URLSearchParams({_csrf: token, editando}),
        headers: {Accept: 'application/json'}, cache: 'no-store'
      });
      if (r.status === 401 || (r.redirected && new URL(r.url).pathname.endsWith('/login'))) { compartir('salir'); salir(); return; }
      if (r.ok) {
        const limite = await r.json();
        if (Number.isFinite(limite)) {
          hasta = limite + diferencia;
          const proximoAviso = Number(r.headers.get('X-Aviso-Inactividad'));
          advertir = proximoAviso > 0 ? proximoAviso + diferencia : hasta - 30000;
          compartir(JSON.stringify({hasta, advertir}));
          actualizar();
        }
      }
    } catch { /* Sin conexión se conserva la última confirmación del servidor. */ }
    finally {
      enviando = false;
      if (pendiente) { pendiente = false; actividad(evento); }
    }
  }
  try {
    sessionStorage.setItem('turnos.grupoActual', clave);
    const previo = localStorage.getItem(clave);
    if (previo === 'salir') { salir(); return; }
  } catch {}
  compartir(JSON.stringify({hasta, advertir}));
  window.addEventListener('storage', e => {
    if (e.key !== clave) return;
    if (e.newValue === 'salir') salir();
    else {
      try {
        const plazo = JSON.parse(e.newValue);
        if (Number.isFinite(plazo?.hasta) && Number.isFinite(plazo.advertir)) {
          hasta = plazo.hasta; advertir = plazo.advertir; actualizar();
        }
      } catch {}
    }
  });
  document.addEventListener('click', actividad, true);
  for (const tipo of ['input', 'change']) {
    // Esperar a que los demás listeners del formulario registren el valor editado.
    document.addEventListener(tipo, e => setTimeout(() => actividad(e), 0));
  }
  document.addEventListener('keydown', e => { if (!aviso.open && !e.repeat) actividad(e); }, true);
  document.addEventListener('visibilitychange', e => { if (!document.hidden) actividad(e); });
  aviso.addEventListener('cancel', e => e.preventDefault());
  window.addEventListener('pageshow', actualizar);
  setInterval(actualizar, 500);
  actualizar();
})();
