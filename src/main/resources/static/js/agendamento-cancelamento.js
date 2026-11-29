(() => {
    const modal = document.getElementById('modalCancelarAgendamento');
    const form = document.getElementById('formCancelarAgendamento');
    if (!modal || !form) return;

    const aviso = document.getElementById('avisoCancelamentoAgendamento');
    const opcoesHorario = document.getElementById('opcoesDisponibilizarHorarioAgendamento');
    const opcoes = [...form.querySelectorAll('input[name="disponibilizarHorario"]')];

    modal.addEventListener('show.bs.modal', (event) => {
        const botao = event.relatedTarget;
        const horarioFuturo = botao?.dataset.horarioFuturo === 'true';
        form.reset();
        form.action = botao?.dataset.cancelarUrl || '';
        opcoesHorario.classList.toggle('d-none', !horarioFuturo);
        opcoes.forEach((opcao) => {
            opcao.disabled = !horarioFuturo;
            opcao.required = horarioFuturo;
        });
        aviso.textContent = horarioFuturo
            ? 'Este horário é futuro. Informe se ele deve voltar a ficar disponível.'
            : 'Este horário já passou e permanecerá agendado na agenda.';
    });
})();
