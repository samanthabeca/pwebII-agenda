package br.edu.ifto.pwebII.controller;

import br.edu.ifto.pwebII.model.entity.Agendamento;
import br.edu.ifto.pwebII.service.ConfirmacaoPresencaService;
import br.edu.ifto.pwebII.service.RegraAgendaException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ConfirmacaoPresencaController {

    private final ConfirmacaoPresencaService confirmacaoPresencaService;

    public ConfirmacaoPresencaController(ConfirmacaoPresencaService confirmacaoPresencaService) {
        this.confirmacaoPresencaService = confirmacaoPresencaService;
    }

    @GetMapping("/confirmacao-presenca")
    public String abrir(@RequestParam String token, ModelMap model) {
        try {
            Agendamento agendamento = confirmacaoPresencaService.buscarPorToken(token);
            model.addAttribute("agendamento", agendamento);
            model.addAttribute("token", token);
        } catch (RegraAgendaException ex) {
            model.addAttribute("mensagemErro", ex.getMessage());
        }
        return "confirmacao-presenca/form";
    }

    @PostMapping("/confirmacao-presenca/confirmar")
    public String confirmar(@RequestParam String token, RedirectAttributes redirectAttributes) {
        try {
            confirmacaoPresencaService.confirmarPorToken(token);
            redirectAttributes.addFlashAttribute("mensagemSucesso", "Presença confirmada com sucesso.");
        } catch (RegraAgendaException ex) {
            redirectAttributes.addFlashAttribute("mensagemErro", ex.getMessage());
        }
        return "redirect:/confirmacao-presenca/resultado";
    }

    @PostMapping("/confirmacao-presenca/cancelar")
    public String cancelar(@RequestParam String token, RedirectAttributes redirectAttributes) {
        try {
            boolean horarioLiberado = confirmacaoPresencaService.cancelarPorToken(token);
            redirectAttributes.addFlashAttribute("mensagemSucesso", horarioLiberado
                    ? "Agendamento cancelado e horário disponibilizado novamente."
                    : "Agendamento cancelado com sucesso.");
        } catch (RegraAgendaException ex) {
            redirectAttributes.addFlashAttribute("mensagemErro", ex.getMessage());
        }
        return "redirect:/confirmacao-presenca/resultado";
    }

    @GetMapping("/confirmacao-presenca/resultado")
    public String resultado() {
        return "confirmacao-presenca/resultado";
    }
}
