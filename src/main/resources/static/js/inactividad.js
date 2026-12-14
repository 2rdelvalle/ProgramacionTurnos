(() => {
  const aviso = document.querySelector('#aviso-inactividad');
  if (!aviso?.dataset.grupo) return;
  const clave = 'turnos.actividad.' + aviso.dataset.grupo;
  const diferencia = Date.now() - (Number(aviso.dataset.ahora) || Date.now());
  let hasta = Number(aviso.dataset.hasta) + diferencia;
  let enviando = false;
  let ultimoPulso = 0;
  let saliendo = false;

  function compartir(valor) {
    try { localStorage.setItem(clave, String(valor)); } catch {}
  }
  function salir() {
    if (saliendo) return;
    saliendo = true;
    location.replace(aviso.dataset.salida);
  }
  function actualizar() {
    if (saliendo) return;
    const segundos = Math.ceil((hasta - Date.now()) / 1000);
    if (segundos <= 0) { salir(); return; }
    if (segundos <= 30) {
      document.querySelector('#segundos-inactividad').textContent = segundos;
      if (!aviso.open) aviso.showModal();
    } else if (aviso.open) aviso.close();
  }
  async function actividad(evento) {
    if (!evento.isTrusted || document.hidden || enviando || saliendo) return;
    const ahora = Date.now();
    if (ahora >= hasta) { actualizar(); return; }
    if (aviso.open && !evento.target.closest?.('#continuar-sesion')) return;
    if (!aviso.open && ahora - ultimoPulso < 1500) return;
    const token = aviso.dataset.token;
    if (!token) return;
    ultimoPulso = ahora;
    enviando = true;
    try {
      const r = await fetch(aviso.dataset.pulso, {
        method: 'POST', body: new URLSearchParams({_csrf: token}),
        headers: {Accept: 'application/json'}, cache: 'no-store'
      });
      if (r.status === 401 || (r.redirected && new URL(r.url).pathname.endsWith('/login'))) { compartir('salir'); salir(); return; }
      if (r.ok) {
        const limite = await r.json();
        if (Number.isFinite(limite)) { hasta = Math.max(hasta, limite + diferencia); compartir(hasta); actualizar(); }
      }
    } catch { /* Sin conexión se conserva la última confirmación del servidor. */ }
    finally { enviando = false; }
  }
  try {
    sessionStorage.setItem('turnos.grupoActual', clave);
    const previo = localStorage.getItem(clave);
    if (previo === 'salir') { salir(); return; }
    hasta = Math.max(hasta, Number(previo) || 0);
  } catch {}
  compartir(hasta);
  window.addEventListener('storage', e => {
    if (e.key !== clave) return;
    if (e.newValue === 'salir') salir();
    else { hasta = Math.max(hasta, Number(e.newValue) || 0); actualizar(); }
  });
  document.addEventListener('click', actividad, true);
  document.addEventListener('input', actividad, true);
  document.addEventListener('keydown', e => { if (!aviso.open && !e.repeat) actividad(e); }, true);
  document.addEventListener('visibilitychange', e => { if (!document.hidden) actividad(e); });
  aviso.addEventListener('cancel', e => e.preventDefault());
  window.addEventListener('pageshow', actualizar);
  setInterval(actualizar, 500);
  actualizar();
})();
