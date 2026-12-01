(() => {
    'use strict';
    const endpoint = document.currentScript.dataset.url;
    const pendientes = () => Array.from(document.querySelectorAll(
        '[data-aviso-estado="PENDIENTE"], [data-aviso-estado="FALLIDO"]'));
    if (!pendientes().length) return;

    let consultando = false;
    let timer;
    async function actualizar() {
        if (document.hidden || consultando) return;
        clearTimeout(timer);
        consultando = true;
        try {
            const campos = pendientes();
            const ids = [...new Set(campos.map(c => c.dataset.avisoId))];
            const cambiados = new Set();
            for (let i = 0; i < ids.length; i += 100) {
                const url = new URL(endpoint, location.href);
                url.searchParams.set('ids', ids.slice(i,i+100).join(','));
                const respuesta = await fetch(url, {cache:'no-store', signal:AbortSignal.timeout(10000)});
                if (!respuesta.ok || respuesta.redirected) return;
                const estados = await respuesta.json();
                campos.forEach(c => {
                    const id = c.dataset.avisoId;
                    if (estados[id] && estados[id] !== c.dataset.avisoEstado) cambiados.add(id);
                });
            }
            if (!cambiados.size) return;
            const pagina = await fetch(location.href, {cache:'no-store', signal:AbortSignal.timeout(15000)});
            if (!pagina.ok || pagina.redirected) return;
            const html = new DOMParser().parseFromString(await pagina.text(),'text/html');
            for (const id of cambiados) {
                for (const tag of ['td','div']) {
                    const selector = tag + '[data-aviso-id="' + CSS.escape(id) + '"]';
                    const nuevo = html.querySelector(selector);
                    const actual = document.querySelector(selector);
                    if (nuevo && actual) actual.replaceWith(document.importNode(nuevo,true));
                }
            }
        } catch {
            // Un corte de red se recupera en la siguiente consulta.
        } finally {
            consultando = false;
            if (!document.hidden && pendientes().length) timer = setTimeout(actualizar, 5000);
        }
    }
    document.addEventListener('visibilitychange', () => {
        clearTimeout(timer);
        if (!document.hidden) actualizar();
    });
    timer = setTimeout(actualizar, 2000);
})();
