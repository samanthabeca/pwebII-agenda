package br.edu.ifto.pwebII.controller;

import br.edu.ifto.pwebII.model.dto.ReservaHorarioForm;
import br.edu.ifto.pwebII.service.AgendamentoService;
import br.edu.ifto.pwebII.service.RegraAgendaException;
import jakarta.validation.Valid;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("agendamento")
public class AgendamentoController {

    private final AgendamentoService agendamentoService;

    public AgendamentoController(AgendamentoService agendamentoService) {
        this.agendamentoService = agendamentoService;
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
}
