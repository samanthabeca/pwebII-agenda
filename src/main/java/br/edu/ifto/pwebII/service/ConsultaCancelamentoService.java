package br.edu.ifto.pwebII.service;

import br.edu.ifto.pwebII.model.dto.CancelamentoConsultaForm;
import br.edu.ifto.pwebII.model.entity.Agenda;
import br.edu.ifto.pwebII.model.entity.Consulta;
import br.edu.ifto.pwebII.model.entity.StatusAgenda;
import br.edu.ifto.pwebII.model.entity.StatusConsulta;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendaRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.ConsultaRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class ConsultaCancelamentoService {

    private final ConsultaRepository consultaRep;
    private final AgendaRepository agendaRep;

    public ConsultaCancelamentoService(ConsultaRepository consultaRep, AgendaRepository agendaRep) {
        this.consultaRep = consultaRep;
        this.agendaRep = agendaRep;
    }

    /**
     * Cancela sem apagar o histórico da consulta. Quando existe agenda
     * vinculada, a decisão de liberar o horário é revalidada dentro da mesma
     * transação e sob bloqueio pessimista da agenda.
     *
     * @return true quando o horário foi disponibilizado novamente
     */
    @Transactional
    public boolean cancelar(CancelamentoConsultaForm form, Authentication autenticacao) {
        Consulta consulta = consultaRep.findByIdComBloqueio(form.getConsultaId())
                .orElseThrow(() -> new RegraAgendaException("A consulta informada não existe mais."));
        validarPermissao(consulta, autenticacao);

        if (consulta.getStatus() == StatusConsulta.CANCELADA || consulta.getStatus() == StatusConsulta.CONCLUIDA) {
            throw new RegraAgendaException("Consultas canceladas ou concluídas não podem ser canceladas.");
        }

        boolean horarioLiberado = false;
        if (consulta.getAgendamento() != null && consulta.getAgendamento().getAgenda() != null) {
            Long agendaId = consulta.getAgendamento().getAgenda().getId_agenda();
            Agenda agenda = agendaRep.findByIdComBloqueio(agendaId)
                    .orElseThrow(() -> new RegraAgendaException("A agenda vinculada à consulta não existe mais."));
            boolean horarioFuturo = agenda.getData().atTime(agenda.getHorario()).isAfter(LocalDateTime.now());

            if (horarioFuturo && form.getDisponibilizarHorario() == null) {
                throw new RegraAgendaException("Informe se o horário deve ser disponibilizado novamente.");
            }

            if (horarioFuturo && Boolean.TRUE.equals(form.getDisponibilizarHorario())) {
                agenda.setStatus(StatusAgenda.DISPONIVEL);
                horarioLiberado = true;
            } else {
                // Horários passados, ou utilizados apesar do cancelamento, continuam ocupados.
                agenda.setStatus(StatusAgenda.AGENDADO);
            }
            agendaRep.save(agenda);
        }

        consulta.setStatus(StatusConsulta.CANCELADA);
        consulta.setMotivoCancelamento(form.getMotivoCancelamento().trim());
        consultaRep.save(consulta);
        return horarioLiberado;
    }

    private void validarPermissao(Consulta consulta, Authentication autenticacao) {
        if (possuiPerfil(autenticacao, "ROLE_ADMIN") || possuiPerfil(autenticacao, "ROLE_SECRETARIA")) {
            return;
        }
        if (possuiPerfil(autenticacao, "ROLE_MEDICO") && consulta.getMedico() != null
                && consulta.getMedico().getEmail().equalsIgnoreCase(autenticacao.getName())) {
            return;
        }
        throw new RegraAgendaException("Você não tem permissão para cancelar esta consulta.");
    }

    private boolean possuiPerfil(Authentication autenticacao, String perfil) {
        return autenticacao != null && autenticacao.isAuthenticated()
                && autenticacao.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals(perfil));
    }
}
