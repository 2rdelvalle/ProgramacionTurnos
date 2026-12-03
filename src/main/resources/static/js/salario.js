(() => {
    const campo = document.querySelector('input[name="salarioFormateado"]');
    if (!campo) return;
    let anterior = campo.value;
    const formato = /^\d{0,12}(?:,\d{0,2})?$/;
    const agrupar = valor => valor.replace(/\B(?=(\d{3})+(?!\d))/g, '.');
    function validar() {
        const valor = campo.value.replaceAll('.', '').replace(',', '.');
        campo.setCustomValidity(campo.value && !(Number(valor) > 0) ? 'El salario debe ser mayor que cero.' : '');
    }
    campo.addEventListener('paste', e => {
        const texto = e.clipboardData.getData('text');
        const propuesto = campo.value.slice(0, campo.selectionStart) + texto + campo.value.slice(campo.selectionEnd);
        if (!/^(?:\d+|\d{1,3}(?:\.\d{3})+)(?:,\d{1,2})?$/.test(texto) ||
                !formato.test(propuesto.replaceAll('.', ''))) {
            e.preventDefault();
            campo.setCustomValidity('Revise el valor pegado. Ejemplo: 3.000.000,50. Se admiten hasta 12 cifras enteras.');
            campo.reportValidity();
        }
    });
    campo.addEventListener('beforeinput', e => {
        if (campo.selectionStart !== campo.selectionEnd) return;
        const i = campo.selectionStart;
        if (e.inputType === 'deleteContentBackward' && campo.value[i - 1] === '.') campo.setSelectionRange(i - 2, i);
        if (e.inputType === 'deleteContentForward' && campo.value[i] === '.') campo.setSelectionRange(i, i + 2);
    });
    campo.addEventListener('input', () => {
        const bruto = campo.value.replaceAll('.', '');
        const posicion = campo.value.slice(0, campo.selectionStart).replaceAll('.', '').length;
        if (!formato.test(bruto)) {
            campo.value = anterior;
        } else {
            const [pesos, centavos] = bruto.split(',');
            campo.value = agrupar(pesos) + (centavos === undefined ? '' : ',' + centavos);
            let indice = 0, leidos = 0;
            while (indice < campo.value.length && leidos < posicion) {
                if (campo.value[indice++] !== '.') leidos++;
            }
            campo.setSelectionRange(indice, indice);
            anterior = campo.value;
        }
        validar();
    });
    campo.addEventListener('blur', () => {
        if (!campo.value) return;
        const [pesos, centavos = ''] = campo.value.replaceAll('.', '').split(',');
        const normal = agrupar(String(Number(pesos))) + ',' + centavos.padEnd(2, '0');
        if (normal !== campo.value) {
            campo.value = anterior = normal;
            campo.dispatchEvent(new Event('change', { bubbles: true }));
        }
        validar();
    });
    validar();
})();
