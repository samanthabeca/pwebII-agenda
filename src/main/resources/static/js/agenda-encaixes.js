(() => {
    const especialidadeSelect = document.getElementById('especialidadeId');
    const medicoSelect = document.getElementById('medicoId');
    if (!especialidadeSelect || !medicoSelect || medicoSelect.disabled) return;

    const opcoesMedicos = [...medicoSelect.options].filter((opcao) => opcao.value);
    especialidadeSelect.addEventListener('change', () => {
        const especialidadeId = especialidadeSelect.value;
        opcoesMedicos.forEach((opcao) => {
            const disponivel = !especialidadeId || opcao.dataset.especialidadeId === especialidadeId;
            opcao.hidden = !disponivel;
            opcao.disabled = !disponivel;
        });

        const selecionado = medicoSelect.selectedOptions[0];
        if (selecionado?.disabled) {
            medicoSelect.value = '';
        }
    });
})();
