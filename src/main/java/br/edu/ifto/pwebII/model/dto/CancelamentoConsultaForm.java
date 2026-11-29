package br.edu.ifto.pwebII.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class CancelamentoConsultaForm {

    @NotNull(message = "A consulta a cancelar é obrigatória.")
    private Long consultaId;

    @NotBlank(message = "Informe o motivo do cancelamento.")
    @Size(max = 500, message = "O motivo do cancelamento deve ter no máximo 500 caracteres.")
    private String motivoCancelamento;

    // Obrigatório apenas quando o horário da consulta ainda é futuro.
    private Boolean disponibilizarHorario;

    public Long getConsultaId() {
        return consultaId;
    }

    public void setConsultaId(Long consultaId) {
        this.consultaId = consultaId;
    }

    public String getMotivoCancelamento() {
        return motivoCancelamento;
    }

    public void setMotivoCancelamento(String motivoCancelamento) {
        this.motivoCancelamento = motivoCancelamento;
    }

    public Boolean getDisponibilizarHorario() {
        return disponibilizarHorario;
    }

    public void setDisponibilizarHorario(Boolean disponibilizarHorario) {
        this.disponibilizarHorario = disponibilizarHorario;
    }
}
