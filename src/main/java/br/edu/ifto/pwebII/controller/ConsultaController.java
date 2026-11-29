package br.edu.ifto.pwebII.controller;

import br.edu.ifto.pwebII.model.dto.CadastroConsultaForm;
import br.edu.ifto.pwebII.model.dto.CancelamentoConsultaForm;
import br.edu.ifto.pwebII.model.dto.RegistroProntuarioForm;
import br.edu.ifto.pwebII.model.entity.Agenda;
import br.edu.ifto.pwebII.model.entity.Agendamento;
import br.edu.ifto.pwebII.model.entity.Consulta;
import br.edu.ifto.pwebII.model.entity.Medico;
import br.edu.ifto.pwebII.model.entity.Paciente;
import br.edu.ifto.pwebII.model.entity.StatusAgenda;
import br.edu.ifto.pwebII.model.entity.StatusAgendamento;
import br.edu.ifto.pwebII.model.entity.StatusConsulta;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendaRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendamentoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.ConsultaRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.MedicoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.PacienteRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.RegistroProntuarioRepository;
import br.edu.ifto.pwebII.service.ConsultaCancelamentoService;
import br.edu.ifto.pwebII.service.ProntuarioService;
import br.edu.ifto.pwebII.service.RegraAgendaException;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.validation.BindingResult;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Transactional
@Controller
@RequestMapping("consulta")
public class ConsultaController {

    private final ConsultaRepository consultaRep;
    private final PacienteRepository pacienteRep;
    private final MedicoRepository medicoRep;
    private final AgendaRepository agendaRep;
    private final AgendamentoRepository agendamentoRep;
    private final ConsultaCancelamentoService consultaCancelamentoService;
    private final RegistroProntuarioRepository registroProntuarioRep;
    private final ProntuarioService prontuarioService;

    @Autowired
    public ConsultaController(ConsultaRepository consultaRep, PacienteRepository pacienteRep, MedicoRepository medicoRep,
                              AgendaRepository agendaRep, AgendamentoRepository agendamentoRep,
                              ConsultaCancelamentoService consultaCancelamentoService,
                              RegistroProntuarioRepository registroProntuarioRep,
                              ProntuarioService prontuarioService) {
        this.consultaRep = consultaRep;
        this.pacienteRep = pacienteRep;
        this.medicoRep = medicoRep;
        this.agendaRep = agendaRep;
        this.agendamentoRep = agendamentoRep;
        this.consultaCancelamentoService = consultaCancelamentoService;
        this.registroProntuarioRep = registroProntuarioRep;
        this.prontuarioService = prontuarioService;
    }

    @GetMapping("/form")
    public ModelAndView form(@ModelAttribute("cadastroConsulta") CadastroConsultaForm cadastroConsulta,
                             @RequestParam(required = false) Long agendaId, ModelMap model) {
        if (cadastroConsulta.getAgendaId() == null && agendaId != null) {
            cadastroConsulta.setAgendaId(agendaId);
        }
        carregarDadosDoCadastroManual(model);
        return new ModelAndView("consulta/cadastro-form", model);
    }

    @GetMapping("/list")
    public ModelAndView listar(@RequestParam(required = false, defaultValue = "ATIVAS") String status,
                               @RequestParam(required = false) Long medicoId,
                               @RequestParam(required = false) Long pacienteId,
                               @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(
                                       iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate data,
                               ModelMap model) {
        List<Consulta> consultas = consultaRep.findComFiltros(statusesParaFiltro(status), medicoId, pacienteId,
                data == null ? null : data.atStartOfDay(), data == null ? null : data.plusDays(1).atStartOfDay());
        model.addAttribute("consulta", consultas);
        model.addAttribute("totalConsultas", consultas.size());
        model.addAttribute("valorTotal", calcularValorTotal(consultas));
        model.addAttribute("consultasGerenciaveis", consultasGerenciaveis(consultas));
        model.addAttribute("consultasEditaveis", consultasEditaveis(consultas));
        model.addAttribute("consultasComHorarioFuturo", consultasComHorarioFuturo(consultas));
        model.addAttribute("modoListaGeral", true);
        model.addAttribute("medicosFiltro", medicoRep.findAllByOrderByNomeAsc());
        model.addAttribute("pacientesFiltro", pacienteRep.findAll());
        model.addAttribute("statusFiltro", statusNormalizado(status));
        model.addAttribute("medicoIdFiltro", medicoId);
        model.addAttribute("pacienteIdFiltro", pacienteId);
        model.addAttribute("dataFiltro", data);
        return new ModelAndView("consulta/list", model);
    }

    @PostMapping("/save")
    public String save(@Valid @ModelAttribute("cadastroConsulta") CadastroConsultaForm cadastroConsulta,
                       BindingResult resultado, ModelMap model, RedirectAttributes redirectAttribute) {
        if (!podeCriarConsultaManual()) {
            resultado.reject("consulta.permissao.negada", "Você não tem permissão para cadastrar consultas manualmente.");
        }

        Agenda agenda = buscarAgendaDisponivel(cadastroConsulta, resultado);
        Paciente paciente = buscarPaciente(cadastroConsulta, resultado);

        if (resultado.hasErrors()) {
            carregarDadosDoCadastroManual(model);
            return "consulta/cadastro-form";
        }

        Agendamento agendamento = new Agendamento();
        agendamento.setAgenda(agenda);
        agendamento.setPaciente(paciente);
        agendamento.setStatus(StatusAgendamento.REALIZADO);
        agendamentoRep.save(agendamento);

        Consulta consulta = new Consulta();
        consulta.setAgendamento(agendamento);
        agendamento.setConsulta(consulta);
        consulta.setPaciente(paciente);
        consulta.setMedico(agenda.getMedico());
        consulta.setData(agenda.getData().atTime(agenda.getHorario()));
        consulta.setValor(cadastroConsulta.getValor());
        consulta.setObservacao(cadastroConsulta.getObservacao());
        consulta.setStatus(StatusConsulta.CRIADA);
        consultaRep.save(consulta);

        agenda.setStatus(StatusAgenda.AGENDADO);
        agendaRep.save(agenda);

        redirectAttribute.addFlashAttribute("mensagemSucesso", "Consulta cadastrada com sucesso!");
        return "redirect:/consulta/list";
    }

    /**
     * @param id
     * @return
     * @PathVariable é utilizado quando o valor da variável é passada diretamente na URL
     */
    @PostMapping("/remove/{id}")
    public String remove(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("mensagemErro",
                "Consultas não podem ser excluídas. Use o cancelamento para preservar o histórico.");
        return "redirect:/consulta/list";
    }

    @PostMapping("/cancelar")
    public String cancelar(@Valid @ModelAttribute CancelamentoConsultaForm cancelamentoConsulta,
                           BindingResult resultado, RedirectAttributes redirectAttributes) {
        if (resultado.hasErrors()) {
            redirectAttributes.addFlashAttribute("mensagemErro", resultado.getAllErrors().getFirst().getDefaultMessage());
            return "redirect:/consulta/list";
        }

        try {
            boolean horarioLiberado = consultaCancelamentoService.cancelar(cancelamentoConsulta,
                    SecurityContextHolder.getContext().getAuthentication());
            redirectAttributes.addFlashAttribute("mensagemSucesso", horarioLiberado
                    ? "Consulta cancelada e horário disponibilizado novamente."
                    : "Consulta cancelada com sucesso.");
        } catch (RegraAgendaException e) {
            redirectAttributes.addFlashAttribute("mensagemErro", e.getMessage());
        }
        return "redirect:/consulta/list";
    }

    @GetMapping("/edit/{id}")
    public ModelAndView edit(@PathVariable("id") Long id, ModelMap model, RedirectAttributes redirectAttributes) {
        Consulta consulta = consultaRep.findById(id).orElse(null);

        if (consulta == null) {
            redirectAttributes.addFlashAttribute("mensagemErro", "Consulta não encontrada.");
            return new ModelAndView("redirect:/consulta/list");
        }
        if (!podeGerenciarConsulta(consulta)) {
            redirectAttributes.addFlashAttribute("mensagemErro", "Você não tem permissão para editar esta consulta.");
            return new ModelAndView("redirect:/consulta/list");
        }
        if (consulta.getStatus() == StatusConsulta.CANCELADA || consulta.getStatus() == StatusConsulta.CONCLUIDA) {
            redirectAttributes.addFlashAttribute("mensagemErro", "Consultas canceladas ou concluídas não podem ser alteradas.");
            return new ModelAndView("redirect:/consulta/list");
        }

        garantirRelacionamentos(consulta);
        model.addAttribute("consulta", consulta);
        carregarDadosDoFormulario(model, consulta.getStatus());

        return new ModelAndView("consulta/form", model);
    }

    @PostMapping("/update")
    public String update(@Valid Consulta consulta, BindingResult resultado, ModelMap model,
                         RedirectAttributes redirect) {
        Consulta consultaPersistida = consulta.getId_consulta() == null
                ? null
                : consultaRep.findById(consulta.getId_consulta()).orElse(null);

        if (consultaPersistida == null) {
            redirect.addFlashAttribute("mensagemErro", "A consulta informada não existe mais.");
            return "redirect:/consulta/list";
        }
        if (!podeGerenciarConsulta(consultaPersistida)) {
            redirect.addFlashAttribute("mensagemErro", "Você não tem permissão para editar esta consulta.");
            return "redirect:/consulta/list";
        }
        if (consultaPersistida.getStatus() == StatusConsulta.CANCELADA
                || consultaPersistida.getStatus() == StatusConsulta.CONCLUIDA) {
            redirect.addFlashAttribute("mensagemErro", "Consultas canceladas ou concluídas não podem ser alteradas.");
            return "redirect:/consulta/list";
        }
        preservarVinculoDoAgendamento(consulta, consultaPersistida, resultado);
        validarTransicaoStatus(consulta.getStatus(), consultaPersistida.getStatus(), resultado);
        validarDadosDoAtendimento(consulta, resultado);
        validarRelacionamentos(consulta, resultado);

        if (resultado.hasErrors()) {
            carregarDadosDoFormulario(model, consultaPersistida.getStatus());
            return "consulta/form";
        }

        consultaRep.save(consulta);
        redirect.addFlashAttribute("mensagemSucesso", "Consulta atualizada com sucesso!");
        return "redirect:/consulta/list";
    }

    @GetMapping("/paciente/{id}")
    public ModelAndView listByPaciente(@PathVariable("id") Long id, ModelAndView model,
                                       RedirectAttributes redirectAttributes) {
        Paciente paciente = pacienteRep.findById(id).orElse(null);
        if (paciente == null) {
            redirectAttributes.addFlashAttribute("mensagemErro", "Paciente não encontrado.");
            return new ModelAndView("redirect:/paciente/list");
        }
        List<Consulta> listaFiltrada = consultaRep.findAllByPaciente_Id(id);

        model.addObject("consulta", listaFiltrada);
        model.addObject("paciente", paciente);
        model.addObject("totalConsultas", listaFiltrada.size());
        model.addObject("valorTotal", calcularValorTotal(listaFiltrada));
        model.addObject("consultasGerenciaveis", consultasGerenciaveis(listaFiltrada));
        model.addObject("consultasEditaveis", consultasEditaveis(listaFiltrada));
        model.addObject("consultasComHorarioFuturo", consultasComHorarioFuturo(listaFiltrada));
        model.setViewName("consulta/list");

        return model;
    }

    @GetMapping("/medico/{id}")
    public ModelAndView listByMedico(@PathVariable("id") Long id, ModelAndView model,
                                     RedirectAttributes redirectAttributes) {
        Medico medico = medicoRep.findById(id).orElse(null);
        if (medico == null) {
            redirectAttributes.addFlashAttribute("mensagemErro", "Médico não encontrado.");
            return new ModelAndView("redirect:/medico/list");
        }
        List<Consulta> listaFiltrada = consultaRep.findAllByMedico_Id(id);

        model.addObject("consulta", listaFiltrada);
        model.addObject("medico", medico);
        model.addObject("totalConsultas", listaFiltrada.size());
        model.addObject("valorTotal", calcularValorTotal(listaFiltrada));
        model.addObject("consultasGerenciaveis", consultasGerenciaveis(listaFiltrada));
        model.addObject("consultasEditaveis", consultasEditaveis(listaFiltrada));
        model.addObject("consultasComHorarioFuturo", consultasComHorarioFuturo(listaFiltrada));
        model.setViewName("consulta/list");

        return model;
    }

    @GetMapping("/{id}")
    public ModelAndView show(@PathVariable("id") Long id, ModelAndView model,
                             RedirectAttributes redirectAttributes) {
        Consulta consulta = consultaRep.findById(id).orElse(null);
        if (consulta == null) {
            redirectAttributes.addFlashAttribute("mensagemErro", "Consulta não encontrada.");
            return new ModelAndView("redirect:/consulta/list");
        }

        boolean podeVisualizarProntuario = podeVisualizarProntuario(consulta);
        model.addObject("consulta", consulta);
        model.addObject("podeGerenciarConsulta", podeGerenciarConsulta(consulta));
        model.addObject("podeEditarConsulta", podeEditarConsulta(consulta));
        model.addObject("podeVisualizarProntuario", podeVisualizarProntuario);
        model.addObject("podeRegistrarProntuario", podeRegistrarProntuario(consulta));
        if (podeVisualizarProntuario) {
            model.addObject("registrosDaConsulta", registroProntuarioRep
                    .findAllByConsultaIdOrderByRegistradoEmAsc(consulta.getId_consulta()));
            model.addObject("historicoProntuario", registroProntuarioRep
                    .findAllByPacienteIdOrderByRegistradoEmDesc(consulta.getPaciente().getId()));
        }
        model.setViewName("consulta/detail");

        return model;
    }

    @PostMapping("/{id}/prontuario")
    public String registrarNoProntuario(@PathVariable("id") Long id,
                                        @Valid @ModelAttribute RegistroProntuarioForm registroProntuario,
                                        BindingResult resultado, RedirectAttributes redirectAttributes) {
        if (resultado.hasErrors()) {
            redirectAttributes.addFlashAttribute("mensagemErro", resultado.getAllErrors().getFirst().getDefaultMessage());
            return "redirect:/consulta/" + id;
        }

        try {
            prontuarioService.registrar(id, registroProntuario, SecurityContextHolder.getContext().getAuthentication());
            redirectAttributes.addFlashAttribute("mensagemSucesso", "Registro adicionado ao prontuário do paciente.");
        } catch (RegraAgendaException e) {
            redirectAttributes.addFlashAttribute("mensagemErro", e.getMessage());
        }
        return "redirect:/consulta/" + id;
    }

    private BigDecimal calcularValorTotal(List<Consulta> consultas) {
        return consultas.stream()
                .map(Consulta::getValor)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Set<Long> consultasGerenciaveis(List<Consulta> consultas) {
        return consultas.stream()
                .filter(this::podeGerenciarConsulta)
                .map(Consulta::getId_consulta)
                .collect(Collectors.toSet());
    }

    private Set<Long> consultasEditaveis(List<Consulta> consultas) {
        return consultas.stream()
                .filter(this::podeEditarConsulta)
                .map(Consulta::getId_consulta)
                .collect(Collectors.toSet());
    }

    private boolean podeEditarConsulta(Consulta consulta) {
        return consulta.getStatus() != StatusConsulta.CANCELADA
                && consulta.getStatus() != StatusConsulta.CONCLUIDA
                && podeGerenciarConsulta(consulta);
    }

    private boolean podeRegistrarProntuario(Consulta consulta) {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        return consulta.getStatus() == StatusConsulta.EM_ATENDIMENTO
                && autenticacao != null
                && possuiPerfil(autenticacao, "ROLE_MEDICO")
                && consulta.getMedico() != null
                && consulta.getMedico().getEmail().equalsIgnoreCase(autenticacao.getName());
    }

    private boolean podeVisualizarProntuario(Consulta consulta) {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacao == null || !autenticacao.isAuthenticated()) {
            return false;
        }
        return possuiPerfil(autenticacao, "ROLE_ADMIN")
                || possuiPerfil(autenticacao, "ROLE_SECRETARIA")
                || (possuiPerfil(autenticacao, "ROLE_MEDICO") && consulta.getMedico() != null
                && consulta.getMedico().getEmail().equalsIgnoreCase(autenticacao.getName()));
    }

    private Set<Long> consultasComHorarioFuturo(List<Consulta> consultas) {
        LocalDateTime agora = LocalDateTime.now();
        return consultas.stream()
                .filter(consulta -> consulta.getAgendamento() != null && consulta.getData().isAfter(agora))
                .map(Consulta::getId_consulta)
                .collect(Collectors.toSet());
    }

    private List<StatusConsulta> statusesParaFiltro(String status) {
        return switch (statusNormalizado(status)) {
            case "CRIADA" -> List.of(StatusConsulta.CRIADA);
            case "EM_ATENDIMENTO" -> List.of(StatusConsulta.EM_ATENDIMENTO);
            case "CONCLUIDA" -> List.of(StatusConsulta.CONCLUIDA);
            case "CANCELADA" -> List.of(StatusConsulta.CANCELADA);
            case "TODAS" -> List.of(StatusConsulta.values());
            default -> List.of(StatusConsulta.CRIADA, StatusConsulta.EM_ATENDIMENTO);
        };
    }

    private String statusNormalizado(String status) {
        if (status == null) {
            return "ATIVAS";
        }
        return switch (status) {
            case "CRIADA", "EM_ATENDIMENTO", "CONCLUIDA", "CANCELADA", "TODAS", "ATIVAS" -> status;
            default -> "ATIVAS";
        };
    }

    private boolean podeGerenciarConsulta(Consulta consulta) {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacao == null || !autenticacao.isAuthenticated()) {
            return false;
        }
        if (possuiPerfil(autenticacao, "ROLE_ADMIN")) {
            return true;
        }
        if (!possuiPerfil(autenticacao, "ROLE_MEDICO")
                || consulta.getMedico() == null || consulta.getMedico().getId() == null) {
            return !possuiPerfil(autenticacao, "ROLE_MEDICO");
        }

        return medicoRep.findByEmailIgnoreCase(autenticacao.getName())
                .map(medico -> medico.getId().equals(consulta.getMedico().getId()))
                .orElse(false);
    }

    private boolean possuiPerfil(Authentication autenticacao, String perfil) {
        return autenticacao.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals(perfil));
    }

    private void carregarDadosDoFormulario(ModelMap model, StatusConsulta statusAtual) {
        model.addAttribute("paciente", pacienteRep.findAll());
        model.addAttribute("medico", medicoRep.findAll());
        model.addAttribute("statusPermitidos", statusPermitidos(statusAtual));
    }

    private List<StatusConsulta> statusPermitidos(StatusConsulta statusAtual) {
        if (statusAtual == null) {
            return List.of();
        }
        return switch (statusAtual) {
            case CRIADA -> List.of(StatusConsulta.CRIADA, StatusConsulta.EM_ATENDIMENTO);
            case EM_ATENDIMENTO -> List.of(StatusConsulta.EM_ATENDIMENTO, StatusConsulta.CONCLUIDA);
            case CONCLUIDA -> List.of(StatusConsulta.CONCLUIDA);
            case CANCELADA -> List.of(StatusConsulta.CANCELADA);
        };
    }

    private void validarTransicaoStatus(StatusConsulta statusInformado, StatusConsulta statusAtual,
                                        BindingResult resultado) {
        if (statusInformado == null || statusAtual == null) {
            return;
        }
        if (!statusPermitidos(statusAtual).contains(statusInformado)) {
            resultado.rejectValue("status", "consulta.status.transicao.invalida",
                    "O status informado não é permitido para esta consulta.");
        }
    }

    private void validarDadosDoAtendimento(Consulta consulta, BindingResult resultado) {
        if (consulta.getStatus() != StatusConsulta.EM_ATENDIMENTO) {
            return;
        }
        if (consulta.getValor() == null) {
            resultado.rejectValue("valor", "consulta.valor.atendimento.obrigatorio",
                    "Informe o valor da consulta antes de iniciar o atendimento.");
        } else if (consulta.getValor().signum() <= 0) {
            resultado.rejectValue("valor", "consulta.valor.atendimento.invalido",
                    "O valor da consulta deve ser maior que zero.");
        }
        if (consulta.getObservacao() == null || consulta.getObservacao().isBlank()) {
            resultado.rejectValue("observacao", "consulta.observacao.atendimento.obrigatoria",
                    "Informe a observação sobre o paciente antes de iniciar o atendimento.");
        }
    }

    private void carregarDadosDoCadastroManual(ModelMap model) {
        model.addAttribute("paciente", pacienteRep.findAll());
        LocalDateTime agora = LocalDateTime.now();
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        Long medicoId = medicoEstaRestritoAPropriaAgenda(autenticacao)
                ? medicoRep.findByEmailIgnoreCase(autenticacao.getName()).map(Medico::getId).orElse(-1L)
                : null;
        model.addAttribute("agenda", agendaRep.findDisponiveisParaReserva(StatusAgenda.DISPONIVEL,
                agora.toLocalDate(), agora.toLocalTime(), medicoId, null, null));
    }

    private void garantirRelacionamentos(Consulta consulta) {
        if (consulta.getPaciente() == null) {
            consulta.setPaciente(new Paciente());
        }
        if (consulta.getMedico() == null) {
            consulta.setMedico(new Medico());
        }
    }

    private void validarRelacionamentos(Consulta consulta, BindingResult resultado) {
        garantirRelacionamentos(consulta);

        if (consulta.getPaciente().getId() == null) {
            resultado.rejectValue("paciente.id", "consulta.paciente.obrigatorio", "Selecione um paciente.");
        } else if (!pacienteRep.existsById(consulta.getPaciente().getId())) {
            resultado.rejectValue("paciente.id", "consulta.paciente.invalido", "O paciente selecionado não existe.");
        }

        if (consulta.getMedico().getId() == null) {
            resultado.rejectValue("medico.id", "consulta.medico.obrigatorio", "Selecione um médico.");
        } else if (!medicoRep.existsById(consulta.getMedico().getId())) {
            resultado.rejectValue("medico.id", "consulta.medico.invalido", "O médico selecionado não existe.");
        }
    }

    private Agenda buscarAgendaDisponivel(CadastroConsultaForm cadastroConsulta, BindingResult resultado) {
        if (cadastroConsulta.getAgendaId() == null) {
            return null;
        }

        Agenda agenda = agendaRep.findByIdComBloqueio(cadastroConsulta.getAgendaId()).orElse(null);
        if (agenda == null) {
            resultado.rejectValue("agendaId", "consulta.agenda.invalida", "O horário selecionado não existe.");
            return null;
        }
        if (agenda.getStatus() != StatusAgenda.DISPONIVEL) {
            resultado.rejectValue("agendaId", "consulta.agenda.indisponivel",
                    "O horário selecionado não está disponível para consulta.");
        }
        if (agenda.getData().atTime(agenda.getHorario()).isBefore(LocalDateTime.now())) {
            resultado.rejectValue("agendaId", "consulta.agenda.passada", "Não é possível criar uma consulta em horário passado.");
        }
        if (!medicoPodeUsarAgenda(agenda)) {
            resultado.rejectValue("agendaId", "consulta.agenda.medico", "O médico só pode cadastrar consulta nos próprios horários.");
        }
        return agenda;
    }

    private Paciente buscarPaciente(CadastroConsultaForm cadastroConsulta, BindingResult resultado) {
        if (cadastroConsulta.getPacienteId() == null) {
            return null;
        }

        return pacienteRep.findById(cadastroConsulta.getPacienteId()).orElseGet(() -> {
            resultado.rejectValue("pacienteId", "consulta.paciente.invalido", "O paciente selecionado não existe.");
            return null;
        });
    }

    private boolean podeCriarConsultaManual() {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        return autenticacao != null && autenticacao.isAuthenticated()
                && (possuiPerfil(autenticacao, "ROLE_MEDICO") || possuiPerfil(autenticacao, "ROLE_SECRETARIA")
                || possuiPerfil(autenticacao, "ROLE_ADMIN"));
    }

    private boolean medicoPodeUsarAgenda(Agenda agenda) {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (!medicoEstaRestritoAPropriaAgenda(autenticacao)) {
            return true;
        }

        return medicoRep.findByEmailIgnoreCase(autenticacao.getName())
                .map(medico -> medico.getId().equals(agenda.getMedico().getId()))
                .orElse(false);
    }

    private boolean medicoEstaRestritoAPropriaAgenda(Authentication autenticacao) {
        return autenticacao != null && possuiPerfil(autenticacao, "ROLE_MEDICO")
                && !possuiPerfil(autenticacao, "ROLE_ADMIN")
                && !possuiPerfil(autenticacao, "ROLE_SECRETARIA");
    }

    private void preservarVinculoDoAgendamento(Consulta consulta, Consulta consultaPersistida,
                                                BindingResult resultado) {
        Agendamento agendamento = consultaPersistida.getAgendamento();
        if (agendamento == null) {
            return;
        }

        Agenda agenda = agendamento.getAgenda();
        boolean dadosDoAgendamentoForamAlterados = consulta.getPaciente() == null
                || consulta.getPaciente().getId() == null
                || !consulta.getPaciente().getId().equals(agendamento.getPaciente().getId())
                || consulta.getMedico() == null
                || consulta.getMedico().getId() == null
                || !consulta.getMedico().getId().equals(agenda.getMedico().getId())
                || consulta.getData() == null
                || !consulta.getData().equals(agenda.getData().atTime(agenda.getHorario()));

        if (dadosDoAgendamentoForamAlterados) {
            resultado.reject("consulta.agendamento.inalteravel",
                    "Paciente, médico, data e horário são definidos pelo agendamento e não podem ser alterados.");
        }

        consulta.setAgendamento(agendamento);
        consulta.setPaciente(agendamento.getPaciente());
        consulta.setMedico(agenda.getMedico());
        consulta.setData(agenda.getData().atTime(agenda.getHorario()));
    }
}
