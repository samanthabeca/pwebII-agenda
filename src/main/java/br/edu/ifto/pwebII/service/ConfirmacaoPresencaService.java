package br.edu.ifto.pwebII.service;

import br.edu.ifto.pwebII.model.entity.Agenda;
import br.edu.ifto.pwebII.model.entity.Agendamento;
import br.edu.ifto.pwebII.model.entity.StatusAgenda;
import br.edu.ifto.pwebII.model.entity.StatusAgendamento;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendaRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendamentoRepository;
import jakarta.mail.MessagingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class ConfirmacaoPresencaService {

    private static final String MOTIVO_CANCELAMENTO_PELO_PACIENTE = "Cancelado pelo próprio paciente.";

    private final AgendamentoRepository agendamentoRep;
    private final AgendaRepository agendaRep;
    private final JavaMailSender mailSender;
    private final String urlBase;
    private final String remetente;

    public ConfirmacaoPresencaService(AgendamentoRepository agendamentoRep, AgendaRepository agendaRep,
                                      JavaMailSender mailSender,
                                      @Value("${clinica.url-base}") String urlBase,
                                      @Value("${clinica.email.remetente}") String remetente) {
        this.agendamentoRep = agendamentoRep;
        this.agendaRep = agendaRep;
        this.mailSender = mailSender;
        this.urlBase = urlBase.replaceAll("/$", "");
        this.remetente = remetente;
    }

    /** Envia uma única vez o lembrete para agendas que começam em até um minuto. */
    @Scheduled(fixedDelayString = "${clinica.confirmacao.lembrete.intervalo-ms}")
    public void enviarLembretesPendentes() {
        LocalDateTime agora = LocalDateTime.now();
        List<Agendamento> pendentes = agendamentoRep.findPendentesDeLembrete(StatusAgendamento.AGENDADO);
        pendentes.stream()
                .filter(agendamento -> {
                    LocalDateTime horario = horario(agendamento);
                    return !horario.isBefore(agora) && !horario.isAfter(agora.plusMinutes(1));
                })
                .forEach(this::enviarLembrete);
    }

    @Transactional(readOnly = true)
    public Agendamento buscarPorToken(String token) {
        return agendamentoRep.findPorTokenConfirmacaoComDados(token)
                .filter(this::tokenAindaValido)
                .orElseThrow(() -> new RegraAgendaException("O link de confirmação é inválido ou expirou."));
    }

    @Transactional
    public void confirmarPorToken(String token) {
        Agendamento agendamento = agendamentoComTokenBloqueado(token);
        if (agendamento.getStatus() != StatusAgendamento.AGENDADO) {
            throw new RegraAgendaException("Este agendamento não está mais aguardando confirmação.");
        }
        agendamento.setStatus(StatusAgendamento.CONFIRMADO);
        invalidarToken(agendamento);
        agendamentoRep.save(agendamento);
    }

    @Transactional
    public boolean cancelarPorToken(String token) {
        Agendamento agendamento = agendamentoComTokenBloqueado(token);
        if (agendamento.getStatus() != StatusAgendamento.AGENDADO) {
            throw new RegraAgendaException("Este agendamento não pode mais ser cancelado por este link.");
        }
        Agenda agenda = agendaRep.findByIdComBloqueio(agendamento.getAgenda().getId_agenda())
                .orElseThrow(() -> new RegraAgendaException("O horário deste agendamento não existe mais."));
        boolean horarioFuturo = horario(agendamento).isAfter(LocalDateTime.now());
        agendamento.setStatus(StatusAgendamento.CANCELADO);
        agendamento.setMotivoCancelamento(MOTIVO_CANCELAMENTO_PELO_PACIENTE);
        invalidarToken(agendamento);
        agenda.setStatus(horarioFuturo ? StatusAgenda.DISPONIVEL : StatusAgenda.AGENDADO);
        agendamentoRep.save(agendamento);
        agendaRep.save(agenda);
        return horarioFuturo;
    }

    @Transactional
    public void prepararLembrete(Agendamento agendamento) {
        if (agendamento.getLembreteConfirmacaoEnviadoEm() != null || agendamento.getStatus() != StatusAgendamento.AGENDADO) {
            return;
        }
        agendamento.setTokenConfirmacaoPresenca(UUID.randomUUID().toString());
        agendamento.setExpiracaoTokenConfirmacao(horario(agendamento));
        agendamentoRep.save(agendamento);
    }

    @Transactional
    public void marcarLembreteEnviado(Long agendamentoId) {
        agendamentoRep.findById(agendamentoId).ifPresent(agendamento -> {
            agendamento.setLembreteConfirmacaoEnviadoEm(LocalDateTime.now());
            agendamentoRep.save(agendamento);
        });
    }

    private void enviarLembrete(Agendamento agendamento) {
        prepararLembrete(agendamento);
        if (agendamento.getTokenConfirmacaoPresenca() == null) {
            return;
        }
        try {
            String link = urlBase + "/confirmacao-presenca?token=" + agendamento.getTokenConfirmacaoPresenca();
            MimeMessageHelper mensagem = new MimeMessageHelper(mailSender.createMimeMessage(), StandardCharsets.UTF_8.name());
            mensagem.setFrom(remetente);
            mensagem.setTo(agendamento.getPaciente().getEmail());
            mensagem.setSubject("Confirme sua presença - Clínica Simpson");
            mensagem.setText(corpoEmail(agendamento, link), true);
            mailSender.send(mensagem.getMimeMessage());
            marcarLembreteEnviado(agendamento.getId_agendamento());
        } catch (MailException | MessagingException ex) {
            // O lembrete permanece pendente para uma nova tentativa do agendador.
        }
    }

    private Agendamento agendamentoComTokenBloqueado(String token) {
        return agendamentoRep.findPorTokenConfirmacaoComBloqueio(token)
                .filter(this::tokenAindaValido)
                .orElseThrow(() -> new RegraAgendaException("O link de confirmação é inválido ou expirou."));
    }

    private boolean tokenAindaValido(Agendamento agendamento) {
        return agendamento.getStatus() == StatusAgendamento.AGENDADO
                && agendamento.getExpiracaoTokenConfirmacao() != null
                && agendamento.getExpiracaoTokenConfirmacao().isAfter(LocalDateTime.now());
    }

    private void invalidarToken(Agendamento agendamento) {
        agendamento.setTokenConfirmacaoPresenca(null);
        agendamento.setExpiracaoTokenConfirmacao(null);
    }

    private LocalDateTime horario(Agendamento agendamento) {
        return agendamento.getAgenda().getData().atTime(agendamento.getAgenda().getHorario());
    }

    private String corpoEmail(Agendamento agendamento, String link) {
        String data = agendamento.getAgenda().getData().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        String hora = agendamento.getAgenda().getHorario().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
        return "<div style=\"font-family:Arial,sans-serif;color:#212529;max-width:600px;margin:auto\">"
                + "<img src=\"" + urlBase + "/imgs/logo.png\" alt=\"Simpson Clínica\" style=\"max-width:180px\">"
                + "<h2>Confirmação de presença</h2>"
                + "<p>Olá, " + escapar(agendamento.getPaciente().getNome()) + ".</p>"
                + "<p>Seu agendamento com <strong>" + escapar(agendamento.getAgenda().getMedico().getNome())
                + "</strong> está marcado para " + data + " às " + hora + ".</p>"
                + "<p><a href=\"" + link + "\" style=\"background:#0d6efd;color:#fff;padding:12px 18px;text-decoration:none;border-radius:4px\">Confirmar ou cancelar agendamento</a></p>"
                + "</div>";
    }

    private String escapar(String texto) {
        return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
