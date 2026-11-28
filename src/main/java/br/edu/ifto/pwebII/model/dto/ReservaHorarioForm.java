package br.edu.ifto.pwebII.model.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Dados enviados pelo paciente ao reservar um horário.
 *
 * O paciente não faz parte deste formulário: ele é sempre identificado pela
 * autenticação da requisição.
 */
public class ReservaHorarioForm {

    @NotNull(message = "Selecione um horário para agendar.")
    private Long agendaId;

    public Long getAgendaId() {
        return agendaId;
    }

    public void setAgendaId(Long agendaId) {
        this.agendaId = agendaId;
    }
}
