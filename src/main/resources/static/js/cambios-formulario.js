(() => {
    'use strict';
    const originales = new WeakMap();
    const modificados = new Set();
    const elegible = form => form && form.method.toLowerCase() === 'post';
    function valores(form) {
        return Array.from(form.elements)
            .filter(c => c.name && !c.disabled && !['hidden','submit','button','reset','image'].includes(c.type))
            .map(c => [c.dataset.tambienEnvia, c.name, c.type === 'file' ? Array.from(c.files, f => [f.name,f.size,f.lastModified])
                : c.multiple && c.options ? Array.from(c.selectedOptions, o => o.value)
                : ['radio','checkbox'].includes(c.type) ? [c.checked,c.value] : c.value]);
    }
    function tieneCambios(form, envio) {
        // Una casilla de selección masiva también queda resuelta al asignar esa misma fila.
        const relevantes = campos => envio?.id ? campos.filter(([otroEnvio]) => otroEnvio !== envio.id) : campos;
        return JSON.stringify(relevantes(originales.get(form) || [])) !== JSON.stringify(relevantes(valores(form)));
    }
    function registrar(form) {
        if (elegible(form) && !originales.has(form)) originales.set(form, valores(form));
    }
    Array.from(document.forms).forEach(registrar);
    document.addEventListener('focusin', e => registrar(e.target.form));
    function revisar(form) {
        if (!elegible(form)) return;
        if (!tieneCambios(form)) modificados.delete(form);
        else modificados.add(form);
    }
    for (const evento of ['input','change']) document.addEventListener(evento,e => revisar(e.target.form));
    document.addEventListener('reset', e => setTimeout(() => revisar(e.target),0));
    let salidaAutorizada = false;
    let enviando = null;
    // Se ejecuta después de las validaciones y confirmaciones de la acción.
    document.addEventListener('submit', e => {
        const form = e.target;
        if (e.defaultPrevented || (form.target && form.target !== '_self')) return;
        const otro = pendientes(form, e.submitter?.dataset.envioId)[0];
        if (otro && !salidaAutorizada) {
            e.preventDefault();
            const boton = e.submitter;
            preguntar(() => {
                if (form.hasAttribute('data-confirm')) form.setAttribute('data-mdq-ok','1');
                try { form.requestSubmit(boton || undefined); }
                finally {
                    form.removeAttribute('data-mdq-ok');
                    if (enviando !== form) salidaAutorizada = false;
                }
            });
            return;
        }
        enviando = form;
        queueMicrotask(() => { if (e.defaultPrevented) { enviando = null; salidaAutorizada = false; } });
    });
    const pendientes = (envio = enviando, id = null) => [...modificados].filter(f => {
        if (!f.isConnected || f === envio) return false;
        if (!tieneCambios(f, envio)) return false;
        return !(id && Array.from(f.elements).some(c => c.dataset.tambienEnvia === id)
            && JSON.stringify((originales.get(f) || []).filter(([otroEnvio]) => otroEnvio !== id))
                === JSON.stringify(valores(f).filter(([otroEnvio]) => otroEnvio !== id)));
    });
    window.hayCambiosPendientes = () => pendientes().length > 0;
    window.addEventListener('sesion-expirada', () => { salidaAutorizada = true; });
    window.addEventListener('pageshow', () => { salidaAutorizada = false; enviando = null; });
    document.addEventListener('click', e => {
        const link=e.target.closest('a[href]');
        if (!link || link.download || link.hasAttribute('download') || link.target && link.target !== '_self'
            || e.button || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey || e.defaultPrevented) return;
        const url=new URL(link.href,location.href);
        if (!['https:','http:'].includes(url.protocol) || link.getAttribute('href').startsWith('#')) return;
        const form=pendientes()[0];
        if (!form) return;
        e.preventDefault(); e.stopImmediatePropagation();
        preguntar(() => location.assign(link.href));
    }, true);
    window.navigation?.addEventListener('navigate', e => {
        if (salidaAutorizada || !e.cancelable || !e.canIntercept || e.hashChange || e.formData || e.downloadRequest != null) return;
        const form = pendientes()[0];
        if (!form) return;
        e.preventDefault();
        preguntar(() => {
            if (e.navigationType === 'traverse') window.navigation.traverseTo(e.destination.key);
            else if (e.navigationType === 'reload') location.reload();
            else if (e.navigationType === 'replace') location.replace(e.destination.url);
            else location.assign(e.destination.url);
        });
    });
    function preguntar(salir) {
        if (document.querySelector('#avisoCambios')) return;
        const dialog=document.createElement('dialog');
        dialog.id='avisoCambios';
        dialog.setAttribute('aria-labelledby','tituloCambios');
        dialog.innerHTML='<header class="cambios-cabecera"><span aria-hidden="true" class="cambios-icono fas fa-pen-to-square"></span><h2 id="tituloCambios">Tienes cambios sin guardar</h2></header><p>Hay datos pendientes en este formulario. Puedes revisarlos antes de salir.</p><div><button class="boton" value="seguir" autofocus>Seguir editando</button> <button class="boton boton--fantasma" value="salir">Salir sin guardar</button></div>';
        document.body.append(dialog);
        dialog.addEventListener('close',()=>dialog.remove());
        dialog.addEventListener('click',ev=>{
            const btn=ev.target.closest('button');
            if (!btn) return;
            dialog.close();
            if(btn.value==='salir'){salidaAutorizada=true; salir();return;}
        });
        dialog.showModal();
    }
})();
