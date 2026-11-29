package br.edu.ifto.pwebII.controller;

import br.edu.ifto.pwebII.model.dto.ReservaHorarioForm;
import br.edu.ifto.pwebII.model.entity.Agendamento;
import br.edu.ifto.pwebII.service.AgendamentoAlteracaoService;
import br.edu.ifto.pwebII.service.AgendamentoListagemService;
import br.edu.ifto.pwebII.service.AgendamentoService;
import br.edu.ifto.pwebII.service.RegraAgendaException;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.ui.ModelMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("agendamento")
public class AgendamentoController {

    private final AgendamentoService agendamentoService;
    private final AgendamentoListagemService agendamentoListagemService;
    private final AgendamentoAlteracaoService agendamentoAlteracaoService;

    public AgendamentoController(AgendamentoService agendamentoService,
                                 AgendamentoListagemService agendamentoListagemService,
                                 AgendamentoAlteracaoService agendamentoAlteracaoService) {
        this.agendamentoService = agendamentoService;
        this.agendamentoListagemService = agendamentoListagemService;
        this.agendamentoAlteracaoService = agendamentoAlteracaoService;
    }

    @GetMapping("/meus")
    public String meusAgendamentos(ModelMap model) {
        carregarListagem(model, agendamentoListagemService.listarDoPacienteAutenticado(autenticacao()),
                "Meus agendamentos", false, true, false);
        return "agendamento/list";
    }

    @GetMapping("/medico")
    public String agendamentosDoMedico(ModelMap model) {
        carregarListagem(model, agendamentoListagemService.listarDoMedicoAutenticado(autenticacao()),
                "Meus agendamentos médicos", true, false, true);
        return "agendamento/list";
    }

    @GetMapping("/list")
    public String agendamentosDaClinica(ModelMap model) {
        carregarListagem(model, agendamentoListagemService.listarDaClinica(autenticacao()),
                "Agendamentos da clínica", true, true, true);
        return "agendamento/list";
    }

    @PostMapping("/save")
    public String save(@Valid @ModelAttribute ReservaHorarioForm reservaHorario, BindingResult resultado,
                       RedirectAttributes redirectAttributes) {
        if (resultado.hasErrors()) {
            redirectAttributes.addFlashAttribute("mensagemErro", "Selecione um horário válido para agendar.");
            return "redirect:/agenda/disponiveis";
        }

        try {
            agendamentoService.reservar(reservaHorario.getAgendaId(),
                    SecurityContextHolder.getContext().getAuthentication());
            redirectAttributes.addFlashAttribute("mensagemSucesso", "Horário agendado com sucesso!");
        } catch (RegraAgendaException e) {
            redirectAttributes.addFlashAttribute("mensagemErro", e.getMessage());
        }
        return "redirect:/agenda/disponiveis";
    }

    @PostMapping("/{id}/cancelar")
    public String cancelar(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        try {
            agendamentoAlteracaoService.cancelar(id, autenticacao());
            redirectAttributes.addFlashAttribute("mensagemSucesso", "Agendamento cancelado e horário disponibilizado novamente.");
        } catch (RegraAgendaException e) {
            redirectAttributes.addFlashAttribute("mensagemErro", e.getMessage());
        }
        return "redirect:" + paginaDeRetorno();
    }

    @PostMapping("/{id}/confirmar-presenca")
    public String confirmarPresenca(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        try {
            agendamentoAlteracaoService.confirmarPresenca(id, autenticacao());
            redirectAttributes.addFlashAttribute("mensagemSucesso", "Presença confirmada com sucesso!");
        } catch (RegraAgendaException e) {
            redirectAttributes.addFlashAttribute("mensagemErro", e.getMessage());
        }
        return "redirect:" + paginaDeRetorno();
    }

    private void carregarListagem(ModelMap model, List<Agendamento> agendamentos, String titulo,
                                  boolean exibirPaciente, boolean podePrepararCancelamento,
                                  boolean podePrepararConfirmacao) {
        model.addAttribute("agendamento", agendamentos);
        model.addAttribute("totalAgendamentos", agendamentos.size());
        model.addAttribute("titulo", titulo);
        model.addAttribute("exibirPaciente", exibirPaciente);
        model.addAttribute("podePrepararCancelamento", podePrepararCancelamento);
        model.addAttribute("podePrepararConfirmacao", podePrepararConfirmacao);
    }

    private Authentication autenticacao() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private String paginaDeRetorno() {
        Authentication autenticacao = autenticacao();
        if (possuiPerfil(autenticacao, "ROLE_ADMIN") || possuiPerfil(autenticacao, "ROLE_SECRETARIA")) {
            return "/agendamento/list";
        }
        if (possuiPerfil(autenticacao, "ROLE_MEDICO")) {
            return "/agendamento/medico";
        }
        return "/agendamento/meus";
    }

    private boolean possuiPerfil(Authentication autenticacao, String perfil) {
        return autenticacao != null && autenticacao.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals(perfil));
    }
}
