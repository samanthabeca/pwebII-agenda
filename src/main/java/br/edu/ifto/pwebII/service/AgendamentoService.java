package br.edu.ifto.pwebII.service;

import br.edu.ifto.pwebII.model.entity.Agenda;
import br.edu.ifto.pwebII.model.entity.Agendamento;
import br.edu.ifto.pwebII.model.entity.Paciente;
import br.edu.ifto.pwebII.model.entity.StatusAgenda;
import br.edu.ifto.pwebII.model.entity.StatusAgendamento;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendaRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendamentoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.PacienteRepository;
import jakarta.transaction.Transactional;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class AgendamentoService {

    private final AgendaRepository agendaRep;
    private final AgendamentoRepository agendamentoRep;
    private final PacienteRepository pacienteRep;

    public AgendamentoService(AgendaRepository agendaRep, AgendamentoRepository agendamentoRep,
                              PacienteRepository pacienteRep) {
        this.agendaRep = agendaRep;
        this.agendamentoRep = agendamentoRep;
        this.pacienteRep = pacienteRep;
    }

    /**
     * Reserva uma agenda em uma única transação. A agenda é lida com bloqueio
     * pessimista para serializar tentativas simultâneas de reserva do mesmo
     * horário; a segunda tentativa só é avaliada após a primeira finalizar.
     */
    @Transactional
    public Agendamento reservar(Long agendaId, Authentication autenticacao) {
        Paciente paciente = pacienteAutenticado(autenticacao);
        Agenda agenda = agendaRep.findByIdComBloqueio(agendaId)
                .orElseThrow(() -> new RegraAgendaException("O horário selecionado não existe mais."));

        if (agenda.getStatus() != StatusAgenda.DISPONIVEL) {
            throw new RegraAgendaException("Este horário não está mais disponível para agendamento.");
        }
        if (agenda.getData().atTime(agenda.getHorario()).isBefore(LocalDateTime.now())) {
            throw new RegraAgendaException("Não é possível agendar um horário no passado.");
        }

        Agendamento agendamento = new Agendamento();
        agendamento.setAgenda(agenda);
        agendamento.setPaciente(paciente);
        agendamento.setStatus(StatusAgendamento.AGENDADO);
        agendamentoRep.save(agendamento);

        agenda.setStatus(StatusAgenda.AGENDADO);
        // A alteração da agenda e a criação da reserva são confirmadas juntas.
        agendaRep.save(agenda);
        return agendamento;
    }

    private Paciente pacienteAutenticado(Authentication autenticacao) {
        if (autenticacao == null || !autenticacao.isAuthenticated()
                || autenticacao.getAuthorities().stream()
                .noneMatch(authority -> authority.getAuthority().equals("ROLE_PACIENTE"))) {
            throw new RegraAgendaException("Você não tem permissão para realizar agendamentos.");
        }

        return pacienteRep.findByEmailIgnoreCase(autenticacao.getName())
                .orElseThrow(() -> new RegraAgendaException("Não foi possível identificar o paciente autenticado."));
    }
}
