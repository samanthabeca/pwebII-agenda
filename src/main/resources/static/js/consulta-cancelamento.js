(() => {
    const modal = document.getElementById('modalCancelarConsulta');
    const form = document.getElementById('formCancelarConsulta');
    if (!modal || !form) return;

    const consultaId = document.getElementById('consultaIdCancelar');
    const aviso = document.getElementById('avisoCancelamentoConsulta');
    const opcoesHorario = document.getElementById('opcoesDisponibilizarHorario');
    const opcoes = [...form.querySelectorAll('input[name="disponibilizarHorario"]')];

    modal.addEventListener('show.bs.modal', (event) => {
        const botao = event.relatedTarget;
        const horarioFuturo = botao?.dataset.horarioFuturo === 'true';
        form.reset();
        consultaId.value = botao?.dataset.consultaId || '';
        opcoesHorario.classList.toggle('d-none', !horarioFuturo);
        opcoes.forEach((opcao) => {
            opcao.disabled = !horarioFuturo;
            opcao.required = horarioFuturo;
        });
        aviso.textContent = horarioFuturo
            ? 'Este horário é futuro. Informe se ele deve voltar a ficar disponível para encaixe.'
            : 'Este horário já passou e permanecerá agendado na agenda.';
    });
})();
