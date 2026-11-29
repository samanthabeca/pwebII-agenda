package br.edu.ifto.pwebII.service;

import br.edu.ifto.pwebII.model.entity.Agendamento;
import br.edu.ifto.pwebII.model.entity.Medico;
import br.edu.ifto.pwebII.model.entity.Paciente;
import br.edu.ifto.pwebII.model.entity.StatusAgendamento;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendamentoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.MedicoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.PacienteRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

@Service
public class AgendamentoListagemService {

    private final AgendamentoRepository agendamentoRep;
    private final PacienteRepository pacienteRep;
    private final MedicoRepository medicoRep;

    public AgendamentoListagemService(AgendamentoRepository agendamentoRep, PacienteRepository pacienteRep,
                                      MedicoRepository medicoRep) {
        this.agendamentoRep = agendamentoRep;
        this.pacienteRep = pacienteRep;
        this.medicoRep = medicoRep;
    }

    @Transactional(readOnly = true)
    public List<Agendamento> listarDoPacienteAutenticado(Authentication autenticacao) {
        Paciente paciente = pacienteAutenticado(autenticacao);
        return agendamentoRep.findTodosDoPacienteComDados(paciente.getId());
    }

    @Transactional(readOnly = true)
    public List<Agendamento> listarDoMedicoAutenticado(Authentication autenticacao) {
        Medico medico = obterMedicoAutenticado(autenticacao);
        return agendamentoRep.findTodosDoMedicoComDados(medico.getId());
    }

    @Transactional(readOnly = true)
    public Medico obterMedicoAutenticado(Authentication autenticacao) {
        return medicoAutenticado(autenticacao);
    }

    @Transactional(readOnly = true)
    public List<Agendamento> listarDaClinica(Authentication autenticacao) {
        if (!possuiPerfil(autenticacao, "ROLE_SECRETARIA") && !possuiPerfil(autenticacao, "ROLE_ADMIN")) {
            throw new RegraAgendaException("Você não tem permissão para visualizar os agendamentos da clínica.");
        }
        return agendamentoRep.findTodosComDados();
    }

    /**
     * Aplica filtros somente sobre uma lista que já foi limitada ao perfil autenticado.
     * Isso mantém a mesma regra de acesso mesmo quando os parâmetros são informados
     * diretamente na URL.
     */
    public List<Agendamento> filtrar(List<Agendamento> agendamentos, Long especialidadeId, Long medicoId,
                                     Long pacienteId, String status, LocalDate data) {
        StatusAgendamento statusSelecionado = statusSelecionado(status);
        if (statusSelecionado == null && status != null && !status.isBlank()
                && !"TODOS".equalsIgnoreCase(status)) {
            return List.of();
        }

        return agendamentos.stream()
                .filter(agendamento -> especialidadeId == null || especialidadeId.equals(
                        agendamento.getAgenda().getMedico().getEspecialidade().getId_especialidade()))
                .filter(agendamento -> medicoId == null || medicoId.equals(agendamento.getAgenda().getMedico().getId()))
                .filter(agendamento -> pacienteId == null || pacienteId.equals(agendamento.getPaciente().getId()))
                .filter(agendamento -> statusSelecionado == null || agendamento.getStatus() == statusSelecionado)
                .filter(agendamento -> data == null || data.equals(agendamento.getAgenda().getData()))
                .toList();
    }

    private StatusAgendamento statusSelecionado(String status) {
        if (status == null || status.isBlank() || "TODOS".equalsIgnoreCase(status)) {
            return null;
        }
        try {
            return StatusAgendamento.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private Paciente pacienteAutenticado(Authentication autenticacao) {
        exigirPerfil(autenticacao, "ROLE_PACIENTE", "visualizar os próprios agendamentos");
        return pacienteRep.findByEmailIgnoreCase(autenticacao.getName())
                .orElseThrow(() -> new RegraAgendaException("Não foi possível identificar o paciente autenticado."));
    }

    private Medico medicoAutenticado(Authentication autenticacao) {
        exigirPerfil(autenticacao, "ROLE_MEDICO", "visualizar os próprios agendamentos");
        return medicoRep.findByEmailIgnoreCase(autenticacao.getName())
                .orElseThrow(() -> new RegraAgendaException("Não foi possível identificar o médico autenticado."));
    }

    private void exigirPerfil(Authentication autenticacao, String perfil, String acao) {
        if (!possuiPerfil(autenticacao, perfil)) {
            throw new RegraAgendaException("Você não tem permissão para " + acao + ".");
        }
    }

    private boolean possuiPerfil(Authentication autenticacao, String perfil) {
        return autenticacao != null && autenticacao.isAuthenticated()
                && autenticacao.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals(perfil));
    }
}
