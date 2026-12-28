document.querySelectorAll('select[data-cargos-por-area]').forEach(cargos => {
    const area = cargos.form.elements.namedItem('areaId');
    const opciones = Array.from(cargos.options);
    function actualizar() {
        const anterior = cargos.value;
        const disponibles = opciones.filter(opcion => !opcion.value || (opcion.dataset.areas || '').split(',').includes(area.value));
        cargos.replaceChildren(...disponibles);
        cargos.value = disponibles.some(opcion => opcion.value === anterior) ? anterior : '';
        cargos.options[0].text = disponibles.length > 1 ? 'Seleccione un cargo' : 'Sin cargos asociados al área';
    }
    actualizar();
    area.addEventListener('change', actualizar);
    window.addEventListener('pageshow', actualizar);
});
