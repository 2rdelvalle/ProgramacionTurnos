(() => {
    const dias = { SABADO: 6, DOMINGO: 0 };
    const diaMs = 86400000;
    document.addEventListener('change', ({ target }) => {
        if (!target.matches('input[type="radio"][name="tipo"], input[type="radio"][name$=".tipo"]')
                || !target.checked || !Object.hasOwn(dias, target.value)) return;
        const grupo = target.closest('.ficha') || target.form;
        const inicio = grupo.querySelector('[name="fecha"], [name$=".fecha"]');
        if (!inicio?.min) return;
        const fin = grupo.querySelector('[name="hasta"], [name$=".fechaFin"]');
        const hoy = new Date(inicio.min + 'T00:00:00Z');
        const fecha = hoy.getTime() + ((dias[target.value] - hoy.getUTCDay() + 7) % 7) * diaMs;
        if (!Number.isFinite(fecha) || inicio.valueAsNumber === fecha) return;
        const tramo = fin ? fin.valueAsNumber - inicio.valueAsNumber : NaN;
        inicio.valueAsNumber = fecha;
        if (Number.isFinite(tramo) && tramo >= 0) {
            fin.valueAsNumber = fecha + tramo;
            fin.dispatchEvent(new Event('change', { bubbles: true }));
        }
        inicio.dispatchEvent(new Event('change', { bubbles: true }));
    });
})();
