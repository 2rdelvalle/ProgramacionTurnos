(() => {
    'use strict';
    const originales = new WeakMap();
    const modificados = new Set();
    const elegible = form => form && form.method.toLowerCase() === 'post';
    function valores(form) {
        return JSON.stringify(Array.from(form.elements)
            .filter(c => c.name && !c.disabled && !['hidden','submit','button','reset','image'].includes(c.type))
            .map(c => [c.name, c.type === 'file' ? Array.from(c.files, f => [f.name,f.size,f.lastModified])
                : c.multiple && c.options ? Array.from(c.selectedOptions, o => o.value)
                : ['radio','checkbox'].includes(c.type) ? [c.checked,c.value] : c.value]));
    }
    function registrar(form) {
        if (elegible(form) && !originales.has(form)) originales.set(form, valores(form));
    }
    Array.from(document.forms).forEach(registrar);
    document.addEventListener('focusin', e => registrar(e.target.form));
    function revisar(form) {
        if (!elegible(form)) return;
        if (originales.get(form) === valores(form)) modificados.delete(form);
        else modificados.add(form);
    }
    for (const evento of ['input','change']) document.addEventListener(evento,e => revisar(e.target.form));
    document.addEventListener('reset', e => setTimeout(() => revisar(e.target),0));
    let salidaAutorizada = false;
    let enviando = null;
    document.addEventListener('submit', e => {
        enviando = e.target;
        queueMicrotask(() => { if (e.defaultPrevented) enviando = null; });
    }, true);
    const pendientes = () => [...modificados].filter(f => f.isConnected && f !== enviando);
    window.addEventListener('pageshow', () => { salidaAutorizada = false; enviando = null; });
    window.addEventListener('beforeunload', e => {
        if (!salidaAutorizada && pendientes().length) { e.preventDefault(); e.returnValue = ''; }
    });
    document.addEventListener('click', e => {
        const link=e.target.closest('a[href]');
        if (!link || link.download || link.hasAttribute('download') || link.target && link.target !== '_self'
            || e.button || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey || e.defaultPrevented) return;
        const url=new URL(link.href,location.href);
        if (!['https:','http:'].includes(url.protocol) || link.getAttribute('href').startsWith('#')) return;
        const form=pendientes()[0];
        if (!form) return;
        e.preventDefault(); e.stopImmediatePropagation();
        preguntar(form, () => location.assign(link.href));
    }, true);
    window.navigation?.addEventListener('navigate', e => {
        if (salidaAutorizada || !e.cancelable || !e.canIntercept || e.hashChange || e.formData || e.downloadRequest != null) return;
        const form = pendientes()[0];
        if (!form) return;
        e.preventDefault();
        preguntar(form, () => {
            if (e.navigationType === 'traverse') window.navigation.traverseTo(e.destination.key);
            else if (e.navigationType === 'reload') location.reload();
            else if (e.navigationType === 'replace') location.replace(e.destination.url);
            else location.assign(e.destination.url);
        });
    });
    function preguntar(form, salir) {
        if (document.querySelector('#avisoCambios')) return;
        const dialog=document.createElement('dialog');
        dialog.id='avisoCambios';
        dialog.setAttribute('aria-labelledby','tituloCambios');
        dialog.innerHTML='<h2 id="tituloCambios">Tienes cambios sin guardar</h2><p>¿Quieres revisar los cambios antes de salir?</p><div><button class="boton" value="guardar">Ir a guardar o enviar</button> <button class="boton boton--contorno" value="seguir">Seguir editando</button> <button class="boton boton--fantasma" value="salir">Salir sin guardar</button></div>';
        document.body.append(dialog);
        dialog.addEventListener('close',()=>dialog.remove());
        dialog.addEventListener('click',ev=>{
            const btn=ev.target.closest('button');
            if (!btn) return;
            dialog.close();
            if(btn.value==='salir'){salidaAutorizada=true; salir();return;}
            if(btn.value==='guardar'){
                for(let p=form;p;p=p.parentElement) if(p.tagName==='DETAILS') p.open=true;
                const action=Array.from(form.elements).find(c=>c.type==='submit' && !c.disabled && c.getClientRects().length);
                const target=action || Array.from(form.elements).find(c=>c.getClientRects().length);
                if(target){target.scrollIntoView({block:'center'}); target.focus();}
            }
        });
        dialog.showModal();
    }
})();
