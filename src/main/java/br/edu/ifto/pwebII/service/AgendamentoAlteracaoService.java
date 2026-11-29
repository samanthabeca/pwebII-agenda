package br.edu.ifto.pwebII.service;

import br.edu.ifto.pwebII.model.entity.Agenda;
import br.edu.ifto.pwebII.model.entity.Agendamento;
import br.edu.ifto.pwebII.model.entity.Consulta;
import br.edu.ifto.pwebII.model.entity.Medico;
import br.edu.ifto.pwebII.model.entity.Paciente;
import br.edu.ifto.pwebII.model.entity.StatusAgenda;
import br.edu.ifto.pwebII.model.entity.StatusAgendamento;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendaRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendamentoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.ConsultaRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.MedicoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.PacienteRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class AgendamentoAlteracaoService {

    private static final String MOTIVO_CANCELAMENTO_PELO_PACIENTE = "Cancelado pelo próprio paciente.";

    private final AgendaRepository agendaRep;
    private final AgendamentoRepository agendamentoRep;
    private final PacienteRepository pacienteRep;
    private final MedicoRepository medicoRep;
    private final ConsultaRepository consultaRep;

    public AgendamentoAlteracaoService(AgendaRepository agendaRep, AgendamentoRepository agendamentoRep,
                                       PacienteRepository pacienteRep, MedicoRepository medicoRep,
                                       ConsultaRepository consultaRep) {
        this.agendaRep = agendaRep;
        this.agendamentoRep = agendamentoRep;
        this.pacienteRep = pacienteRep;
        this.medicoRep = medicoRep;
        this.consultaRep = consultaRep;
    }

    /**
     * Mantém o registro da reserva e libera seu horário. A agenda é bloqueada
     * antes de reler o agendamento para que uma confirmação concorrente não
     * seja perdida.
     */
    @Transactional
    public void cancelar(Long agendamentoId, Authentication autenticacao) {
        cancelar(agendamentoId, null, null, autenticacao);
    }

    /**
     * Cancela um agendamento sem apagá-lo. Para a equipe e para o médico da
     * agenda, horários futuros só são liberados quando essa decisão é
     * informada explicitamente.
     * A data e o status são conferidos após os bloqueios pessimistas.
     *
     * @return true quando o horário foi disponibilizado novamente
     */
    @Transactional
    public boolean cancelar(Long agendamentoId, Boolean disponibilizarHorario, Authentication autenticacao) {
        return cancelar(agendamentoId, disponibilizarHorario, null, autenticacao);
    }

    @Transactional
    public boolean cancelar(Long agendamentoId, Boolean disponibilizarHorario, String motivoCancelamento,
                            Authentication autenticacao) {
        Agenda agenda = bloquearAgendaDoAgendamento(agendamentoId);
        Agendamento agendamento = bloquearAgendamento(agendamentoId);

        validarVinculo(agenda, agendamento);
        validarPodeCancelar(agendamento, autenticacao);
        if (agendamento.getStatus() != StatusAgendamento.AGENDADO
                && agendamento.getStatus() != StatusAgendamento.CONFIRMADO) {
            throw new RegraAgendaException("Este agendamento não pode mais ser cancelado.");
        }
        if (agenda.getStatus() != StatusAgenda.AGENDADO) {
            throw new RegraAgendaException("O horário não está vinculado a uma reserva ativa.");
        }

        boolean horarioFuturo = agenda.getData().atTime(agenda.getHorario()).isAfter(LocalDateTime.now());
        boolean cancelamentoComDecisaoDeHorario = possuiPerfil(autenticacao, "ROLE_ADMIN")
                || possuiPerfil(autenticacao, "ROLE_SECRETARIA") || possuiPerfil(autenticacao, "ROLE_MEDICO");
        if (cancelamentoComDecisaoDeHorario && horarioFuturo && disponibilizarHorario == null) {
            throw new RegraAgendaException("Informe se o horário deve ser disponibilizado novamente.");
        }
        if (cancelamentoComDecisaoDeHorario && (motivoCancelamento == null || motivoCancelamento.isBlank())) {
            throw new RegraAgendaException("Informe o motivo do cancelamento.");
        }
        if (cancelamentoComDecisaoDeHorario && motivoCancelamento.trim().length() > 500) {
            throw new RegraAgendaException("O motivo do cancelamento deve ter no máximo 500 caracteres.");
        }

        boolean horarioLiberado = horarioFuturo && (!cancelamentoComDecisaoDeHorario
                || Boolean.TRUE.equals(disponibilizarHorario));
        agendamento.setStatus(StatusAgendamento.CANCELADO);
        agendamento.setMotivoCancelamento(cancelamentoComDecisaoDeHorario
                ? motivoCancelamento.trim()
                : MOTIVO_CANCELAMENTO_PELO_PACIENTE);
        agenda.setStatus(horarioLiberado ? StatusAgenda.DISPONIVEL : StatusAgenda.AGENDADO);
        agendamentoRep.save(agendamento);
        agendaRep.save(agenda);
        return horarioLiberado;
    }

    /** Registra o comparecimento pela equipe e cria a consulta uma única vez. */
    @Transactional
    public void confirmarPresenca(Long agendamentoId, Authentication autenticacao) {
        Agenda agenda = bloquearAgendaDoAgendamento(agendamentoId);
        Agendamento agendamento = bloquearAgendamento(agendamentoId);

        validarVinculo(agenda, agendamento);
        validarPodeConfirmarPresencaPelaEquipe(agendamento, autenticacao);
        if (agendamento.getStatus() != StatusAgendamento.AGENDADO) {
            if (agendamento.getStatus() != StatusAgendamento.CONFIRMADO) {
                throw new RegraAgendaException("Este agendamento não pode ter a presença confirmada.");
            }
        }
        if (agenda.getStatus() != StatusAgenda.AGENDADO) {
            throw new RegraAgendaException("O horário não está vinculado a uma reserva ativa.");
        }

        if (consultaRep.findByAgendamentoId(agendamentoId).isPresent()) {
            throw new RegraAgendaException("Já existe uma consulta vinculada a este agendamento.");
        }

        Consulta consulta = new Consulta();
        consulta.setAgendamento(agendamento);
        agendamento.setConsulta(consulta);
        consulta.setPaciente(agendamento.getPaciente());
        consulta.setMedico(agenda.getMedico());
        consulta.setData(agenda.getData().atTime(agenda.getHorario()));
        consulta.setStatus(br.edu.ifto.pwebII.model.entity.StatusConsulta.CRIADA);
        consultaRep.save(consulta);
        agendamento.setStatus(StatusAgendamento.REALIZADO);
        agendamento.setTokenConfirmacaoPresenca(null);
        agendamento.setExpiracaoTokenConfirmacao(null);
        agendamentoRep.save(agendamento);
    }

    /** Confirmação do paciente é apenas informativa e não cria consulta. */
    @Transactional
    public void confirmarPresencaPeloPaciente(Long agendamentoId, Authentication autenticacao) {
        Agenda agenda = bloquearAgendaDoAgendamento(agendamentoId);
        Agendamento agendamento = bloquearAgendamento(agendamentoId);
        validarVinculo(agenda, agendamento);
        validarPodeConfirmarPresencaPeloPaciente(agendamento, autenticacao);
        if (agendamento.getStatus() != StatusAgendamento.AGENDADO) {
            throw new RegraAgendaException("Este agendamento não está aguardando confirmação.");
        }
        if (agenda.getStatus() != StatusAgenda.AGENDADO) {
            throw new RegraAgendaException("O horário não está vinculado a uma reserva ativa.");
        }
        agendamento.setStatus(StatusAgendamento.CONFIRMADO);
        agendamentoRep.save(agendamento);
    }

    private Agenda bloquearAgendaDoAgendamento(Long agendamentoId) {
        Long agendaId = agendamentoRep.findAgendaIdById(agendamentoId)
                .orElseThrow(() -> new RegraAgendaException("O agendamento informado não existe mais."));
        return agendaRep.findByIdComBloqueio(agendaId)
                .orElseThrow(() -> new RegraAgendaException("O horário deste agendamento não existe mais."));
    }

    private Agendamento bloquearAgendamento(Long agendamentoId) {
        return agendamentoRep.findByIdComBloqueio(agendamentoId)
                .orElseThrow(() -> new RegraAgendaException("O agendamento informado não existe mais."));
    }

    private void validarVinculo(Agenda agenda, Agendamento agendamento) {
        if (!agenda.getId_agenda().equals(agendamento.getAgenda().getId_agenda())) {
            throw new RegraAgendaException("O agendamento não pertence ao horário informado.");
        }
    }

    private void validarPodeCancelar(Agendamento agendamento, Authentication autenticacao) {
        if (possuiPerfil(autenticacao, "ROLE_ADMIN") || possuiPerfil(autenticacao, "ROLE_SECRETARIA")) {
            return;
        }
        if (possuiPerfil(autenticacao, "ROLE_MEDICO")) {
            Medico medico = medicoRep.findByEmailIgnoreCase(autenticacao.getName())
                    .orElseThrow(() -> new RegraAgendaException("Não foi possível identificar o médico autenticado."));
            if (medico.getId().equals(agendamento.getAgenda().getMedico().getId())) {
                return;
            }
            throw new RegraAgendaException("O médico só pode cancelar agendamentos da própria agenda.");
        }
        if (!possuiPerfil(autenticacao, "ROLE_PACIENTE")) {
            throw new RegraAgendaException("Você não tem permissão para cancelar este agendamento.");
        }

        Paciente paciente = pacienteRep.findByEmailIgnoreCase(autenticacao.getName())
                .orElseThrow(() -> new RegraAgendaException("Não foi possível identificar o paciente autenticado."));
        if (!paciente.getId().equals(agendamento.getPaciente().getId())) {
            throw new RegraAgendaException("Você só pode cancelar os próprios agendamentos.");
        }
    }

    private void validarPodeConfirmarPresencaPelaEquipe(Agendamento agendamento, Authentication autenticacao) {
        if (possuiPerfil(autenticacao, "ROLE_ADMIN") || possuiPerfil(autenticacao, "ROLE_SECRETARIA")) {
            return;
        }
        if (possuiPerfil(autenticacao, "ROLE_MEDICO")) {
            Medico medico = medicoRep.findByEmailIgnoreCase(autenticacao.getName())
                    .orElseThrow(() -> new RegraAgendaException("Não foi possível identificar o médico autenticado."));
            if (medico.getId().equals(agendamento.getAgenda().getMedico().getId())) {
                return;
            }
            throw new RegraAgendaException("O médico só pode confirmar presença nos próprios horários.");
        }
        throw new RegraAgendaException("Você não tem permissão para confirmar a presença.");
    }

    private void validarPodeConfirmarPresencaPeloPaciente(Agendamento agendamento, Authentication autenticacao) {
        if (!possuiPerfil(autenticacao, "ROLE_PACIENTE")) {
            throw new RegraAgendaException("Você não tem permissão para confirmar a presença.");
        }
        Paciente paciente = pacienteRep.findByEmailIgnoreCase(autenticacao.getName())
                .orElseThrow(() -> new RegraAgendaException("Não foi possível identificar o paciente autenticado."));
        if (!paciente.getId().equals(agendamento.getPaciente().getId())) {
            throw new RegraAgendaException("Você só pode confirmar os próprios agendamentos.");
        }
    }

    private boolean possuiPerfil(Authentication autenticacao, String perfil) {
        return autenticacao != null && autenticacao.isAuthenticated()
                && autenticacao.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals(perfil));
    }
}
