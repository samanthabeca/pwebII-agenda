package br.edu.ifto.pwebII.service;

import br.edu.ifto.pwebII.model.entity.Agenda;
import br.edu.ifto.pwebII.model.entity.Agendamento;
import br.edu.ifto.pwebII.model.entity.Medico;
import br.edu.ifto.pwebII.model.entity.Paciente;
import br.edu.ifto.pwebII.model.entity.StatusAgenda;
import br.edu.ifto.pwebII.model.entity.StatusAgendamento;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendaRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendamentoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.MedicoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.PacienteRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AgendamentoAlteracaoService {

    private final AgendaRepository agendaRep;
    private final AgendamentoRepository agendamentoRep;
    private final PacienteRepository pacienteRep;
    private final MedicoRepository medicoRep;

    public AgendamentoAlteracaoService(AgendaRepository agendaRep, AgendamentoRepository agendamentoRep,
                                       PacienteRepository pacienteRep, MedicoRepository medicoRep) {
        this.agendaRep = agendaRep;
        this.agendamentoRep = agendamentoRep;
        this.pacienteRep = pacienteRep;
        this.medicoRep = medicoRep;
    }

    /**
     * Mantém o registro da reserva e libera seu horário exclusivamente para
     * encaixe. A agenda é bloqueada antes de reler o agendamento para que uma
     * confirmação concorrente não seja perdida.
     */
    @Transactional
    public void cancelar(Long agendamentoId, Authentication autenticacao) {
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

        agendamento.setStatus(StatusAgendamento.CANCELADO);
        agenda.setStatus(StatusAgenda.DISPONIVEL_ENCAIXE);
        agendamentoRep.save(agendamento);
        agendaRep.save(agenda);
    }

    /**
     * Confirma a presença de um agendamento ativo usando o mesmo bloqueio da
     * agenda adotado no cancelamento.
     */
    @Transactional
    public void confirmarPresenca(Long agendamentoId, Authentication autenticacao) {
        Agenda agenda = bloquearAgendaDoAgendamento(agendamentoId);
        Agendamento agendamento = bloquearAgendamento(agendamentoId);

        validarVinculo(agenda, agendamento);
        validarPodeConfirmarPresenca(agendamento, autenticacao);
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
        if (!possuiPerfil(autenticacao, "ROLE_PACIENTE")) {
            throw new RegraAgendaException("Você não tem permissão para cancelar este agendamento.");
        }

        Paciente paciente = pacienteRep.findByEmailIgnoreCase(autenticacao.getName())
                .orElseThrow(() -> new RegraAgendaException("Não foi possível identificar o paciente autenticado."));
        if (!paciente.getId().equals(agendamento.getPaciente().getId())) {
            throw new RegraAgendaException("Você só pode cancelar os próprios agendamentos.");
        }
    }

    private void validarPodeConfirmarPresenca(Agendamento agendamento, Authentication autenticacao) {
        if (possuiPerfil(autenticacao, "ROLE_ADMIN") || possuiPerfil(autenticacao, "ROLE_SECRETARIA")) {
            return;
        }
        if (!possuiPerfil(autenticacao, "ROLE_MEDICO")) {
            throw new RegraAgendaException("Você não tem permissão para confirmar a presença.");
        }

        Medico medico = medicoRep.findByEmailIgnoreCase(autenticacao.getName())
                .orElseThrow(() -> new RegraAgendaException("Não foi possível identificar o médico autenticado."));
        if (!medico.getId().equals(agendamento.getAgenda().getMedico().getId())) {
            throw new RegraAgendaException("O médico só pode confirmar presença nos próprios horários.");
        }
    }

    private boolean possuiPerfil(Authentication autenticacao, String perfil) {
        return autenticacao != null && autenticacao.isAuthenticated()
                && autenticacao.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals(perfil));
    }
}
