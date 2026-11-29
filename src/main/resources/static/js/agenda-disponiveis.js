(() => {
    const especialidadeSelect = document.getElementById('especialidadeId');
    const medicoSelect = document.getElementById('medicoId');
    if (!especialidadeSelect || !medicoSelect) return;

    const opcoesMedicos = [...medicoSelect.options].filter((opcao) => opcao.value);

    const atualizarMedicos = () => {
        const especialidadeId = especialidadeSelect.value;
        const medicosDaEspecialidade = opcoesMedicos.filter((opcao) =>
            !especialidadeId || opcao.dataset.especialidadeId === especialidadeId);

        opcoesMedicos.forEach((opcao) => {
            const disponivel = medicosDaEspecialidade.includes(opcao);
            opcao.hidden = !disponivel;
            opcao.disabled = !disponivel;
        });

        const medicoSelecionado = medicoSelect.selectedOptions[0];
        if (!medicoSelecionado || medicoSelecionado.disabled) {
            medicoSelect.value = '';
        }
    };

    especialidadeSelect.addEventListener('change', atualizarMedicos);
    atualizarMedicos();
})();
