package br.edu.ifto.pwebII.service;

import br.edu.ifto.pwebII.model.entity.Agendamento;
import br.edu.ifto.pwebII.model.entity.Medico;
import br.edu.ifto.pwebII.model.entity.Paciente;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendamentoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.MedicoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.PacienteRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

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
        Medico medico = medicoAutenticado(autenticacao);
        return agendamentoRep.findTodosDoMedicoComDados(medico.getId());
    }

    @Transactional(readOnly = true)
    public List<Agendamento> listarDaClinica(Authentication autenticacao) {
        if (!possuiPerfil(autenticacao, "ROLE_SECRETARIA") && !possuiPerfil(autenticacao, "ROLE_ADMIN")) {
            throw new RegraAgendaException("Você não tem permissão para visualizar os agendamentos da clínica.");
        }
        return agendamentoRep.findTodosComDados();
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
