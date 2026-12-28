(() => {
    const form = document.querySelector('#configurarTurnos');
    const dialogo = document.querySelector('#dialogoTurnos');
    const abrir = document.querySelector('[data-configurar-turnos]');
    const todos = document.querySelector('[data-marcar-turnos]');
    const casillas = Array.from(document.querySelectorAll('input[form="configurarTurnos"][name="seleccion"]'));
    const visibles = () => casillas.filter(c => !c.closest('tr').hidden);
    function actualizar() {
        const cantidad = casillas.filter(c => c.checked).length;
        abrir.disabled = cantidad === 0;
        abrir.textContent = cantidad ? 'Configurar bloque (' + cantidad + ')' : 'Configurar bloque';
        if (todos) {
            const pagina = visibles();
            todos.disabled = !pagina.length;
            todos.checked = pagina.length > 0 && pagina.every(c => c.checked);
            todos.indeterminate = !todos.checked && pagina.some(c => c.checked);
        }
    }
    todos?.addEventListener('change', () => {
        visibles().forEach(c => { c.checked = todos.checked; });
        actualizar();
    });
    casillas.forEach(c => c.addEventListener('change', actualizar));
    if (todos) new MutationObserver(actualizar).observe(todos.closest('table'), {
        subtree: true, attributes: true, attributeFilter: ['hidden']
    });
    abrir.addEventListener('click', () => dialogo.showModal());
    form.querySelector('[data-volver-turnos]').addEventListener('click', () => dialogo.close());
    const duracion = form.querySelector('[data-duracion]');
    const campoAjuste = form.querySelector('[data-campo-ajuste]');
    const horas = duracion.querySelector('[data-horas]');
    const minutos = duracion.querySelector('[data-minutos]');
    function actualizarDuracion() {
        const cancelar = form.elements.accion.value === 'retirar';
        if (!horas.value && Number(minutos.value)) horas.value = '0';
        if (horas.value === '24') minutos.value = '0';
        const total = Number(horas.value) * 60 + Number(minutos.value);
        horas.disabled = cancelar;
        minutos.disabled = cancelar || horas.value === '24';
        horas.setCustomValidity(!cancelar && horas.value && total === 0 ? 'Seleccione al menos un minuto.' : '');
        form.elements.minutos.value = String(total);
        form.elements.minutos.disabled = cancelar;
        duracion.hidden = cancelar;
        campoAjuste.hidden = cancelar;
        form.elements.campo.disabled = cancelar;
    }
    for (const campo of [form.elements.accion, form.elements.campo, horas, minutos]) campo.addEventListener('change', actualizarDuracion);
    window.addEventListener('pageshow', actualizar);
    actualizarDuracion();
    actualizar();
})();
