package br.edu.ifto.pwebII.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;

import java.io.Serializable;
import java.time.LocalDateTime;

@Entity
@Table(name = "tb_agendamento")
public class Agendamento implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Long id_agendamento;

    @NotNull(message = "Selecione um horário da agenda.")
    @ManyToOne(optional = false)
    @JoinColumn(name = "id_agenda", nullable = false)
    private Agenda agenda;

    @NotNull(message = "Selecione um paciente.")
    @ManyToOne(optional = false)
    @JoinColumn(name = "id_paciente", nullable = false)
    private Paciente paciente;

    @NotNull(message = "O status do agendamento é obrigatório.")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusAgendamento status = StatusAgendamento.AGENDADO;

    @Column(length = 500)
    private String motivoCancelamento;

    @Column(unique = true, length = 36)
    private String tokenConfirmacaoPresenca;

    private LocalDateTime expiracaoTokenConfirmacao;

    private LocalDateTime lembreteConfirmacaoEnviadoEm;

    // Uma reserva gera, no máximo, uma consulta.
    @OneToOne(mappedBy = "agendamento")
    private Consulta consulta;

    public Long getId_agendamento() {
        return id_agendamento;
    }

    public void setId_agendamento(Long id_agendamento) {
        this.id_agendamento = id_agendamento;
    }

    public Agenda getAgenda() {
        return agenda;
    }

    public void setAgenda(Agenda agenda) {
        this.agenda = agenda;
    }

    public Paciente getPaciente() {
        return paciente;
    }

    public void setPaciente(Paciente paciente) {
        this.paciente = paciente;
    }

    public StatusAgendamento getStatus() {
        return status;
    }

    public void setStatus(StatusAgendamento status) {
        this.status = status;
    }

    public String getMotivoCancelamento() {
        return motivoCancelamento;
    }

    public void setMotivoCancelamento(String motivoCancelamento) {
        this.motivoCancelamento = motivoCancelamento;
    }

    public String getTokenConfirmacaoPresenca() {
        return tokenConfirmacaoPresenca;
    }

    public void setTokenConfirmacaoPresenca(String tokenConfirmacaoPresenca) {
        this.tokenConfirmacaoPresenca = tokenConfirmacaoPresenca;
    }

    public LocalDateTime getExpiracaoTokenConfirmacao() {
        return expiracaoTokenConfirmacao;
    }

    public void setExpiracaoTokenConfirmacao(LocalDateTime expiracaoTokenConfirmacao) {
        this.expiracaoTokenConfirmacao = expiracaoTokenConfirmacao;
    }

    public LocalDateTime getLembreteConfirmacaoEnviadoEm() {
        return lembreteConfirmacaoEnviadoEm;
    }

    public void setLembreteConfirmacaoEnviadoEm(LocalDateTime lembreteConfirmacaoEnviadoEm) {
        this.lembreteConfirmacaoEnviadoEm = lembreteConfirmacaoEnviadoEm;
    }

    public Consulta getConsulta() {
        return consulta;
    }

    public void setConsulta(Consulta consulta) {
        this.consulta = consulta;
    }
}
