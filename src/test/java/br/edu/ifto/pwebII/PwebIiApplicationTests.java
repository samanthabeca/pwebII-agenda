package br.edu.ifto.pwebII;

import br.edu.ifto.pwebII.model.entity.Agenda;
import br.edu.ifto.pwebII.model.entity.Agendamento;
import br.edu.ifto.pwebII.model.entity.Consulta;
import br.edu.ifto.pwebII.model.entity.StatusAgenda;
import br.edu.ifto.pwebII.model.entity.StatusAgendamento;
import br.edu.ifto.pwebII.model.entity.StatusConsulta;
import br.edu.ifto.pwebII.model.dto.CancelamentoConsultaForm;
import br.edu.ifto.pwebII.model.dto.RegistroProntuarioForm;
import br.edu.ifto.pwebII.model.entity.RegistroProntuario;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendaRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendamentoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.AdministradorRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.ConsultaRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.EspecialidadeRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.MedicoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.PacienteRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.RegistroProntuarioRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.SecretariaRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.UsuarioRepository;
import br.edu.ifto.pwebII.service.AgendamentoAlteracaoService;
import br.edu.ifto.pwebII.service.AgendamentoService;
import br.edu.ifto.pwebII.service.ConsultaCancelamentoService;
import br.edu.ifto.pwebII.service.RegraAgendaException;
import br.edu.ifto.pwebII.service.ProntuarioService;
import br.edu.ifto.pwebII.service.UsuarioDetailsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@AutoConfigureMockMvc
class PwebIiApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AgendaRepository agendaRepository;

	@Autowired
	private AdministradorRepository administradorRepository;

	@Autowired
	private MedicoRepository medicoRepository;

	@Autowired
	private EspecialidadeRepository especialidadeRepository;

	@Autowired
	private AgendamentoRepository agendamentoRepository;

	@Autowired
	private ConsultaRepository consultaRepository;

	@Autowired
	private AgendamentoService agendamentoService;

	@Autowired
	private AgendamentoAlteracaoService agendamentoAlteracaoService;

	@Autowired
	private ConsultaCancelamentoService consultaCancelamentoService;

	@Autowired
	private PacienteRepository pacienteRepository;

	@Autowired
	private RegistroProntuarioRepository registroProntuarioRepository;

	@Autowired
	private SecretariaRepository secretariaRepository;

	@Autowired
	private UsuarioRepository usuarioRepository;

	@Autowired
	private ProntuarioService prontuarioService;

	@Autowired
	private UsuarioDetailsService usuarioDetailsService;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Test
	void deveNegarCancelamentoDeAgendamentoDeOutroPaciente() throws Exception {
		Agenda agenda = agendaRepository.save(criarAgenda(6L, LocalDate.now().plusDays(300),
				LocalTime.of(8, 0), StatusAgenda.AGENDADO));
		Agendamento agendamento = criarAgendamento(agenda);

		mockMvc.perform(post("/agendamento/{id}/cancelar", agendamento.getId_agendamento())
				.with(user(usuarioDetailsService.loadUserByUsername("ana@mail.com")))
				.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/agendamento/meus"))
				.andExpect(flash().attribute("mensagemErro", "Você só pode cancelar os próprios agendamentos."));

		assertEquals(StatusAgendamento.AGENDADO,
				agendamentoRepository.findById(agendamento.getId_agendamento()).orElseThrow().getStatus());
		assertEquals(StatusAgenda.AGENDADO,
				agendaRepository.findById(agenda.getId_agenda()).orElseThrow().getStatus());
	}

	@Test
	void deveEfetivarApenasUmaTransicaoEntreCancelamentoEConfirmacaoSimultaneos() throws Exception {
		Agenda agenda = agendaRepository.save(criarAgenda(6L, LocalDate.now().plusDays(301),
				LocalTime.of(9, 0), StatusAgenda.AGENDADO));
		Agendamento agendamento = criarAgendamento(agenda);
		CountDownLatch prontas = new CountDownLatch(2);
		CountDownLatch iniciar = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(2);

		Callable<Boolean> cancelar = () -> {
			prontas.countDown();
			iniciar.await(5, TimeUnit.SECONDS);
			try {
				agendamentoAlteracaoService.cancelar(agendamento.getId_agendamento(), true,
						"Teste de concorrência", autenticacaoSecretaria());
				return true;
			} catch (RegraAgendaException e) {
				return false;
			}
		};
		Callable<Boolean> confirmar = () -> {
			prontas.countDown();
			iniciar.await(5, TimeUnit.SECONDS);
			try {
				agendamentoAlteracaoService.confirmarPresenca(agendamento.getId_agendamento(), autenticacaoSecretaria());
				return true;
			} catch (RegraAgendaException e) {
				return false;
			}
		};

		try {
			Future<Boolean> cancelamento = executor.submit(cancelar);
			Future<Boolean> confirmacao = executor.submit(confirmar);
			assertTrue(prontas.await(5, TimeUnit.SECONDS));
			iniciar.countDown();
			assertEquals(1, (cancelamento.get(10, TimeUnit.SECONDS) ? 1 : 0)
					+ (confirmacao.get(10, TimeUnit.SECONDS) ? 1 : 0));
		} finally {
			executor.shutdownNow();
		}

		Agendamento resultado = agendamentoRepository.findById(agendamento.getId_agendamento()).orElseThrow();
		if (resultado.getStatus() == StatusAgendamento.CANCELADO) {
			assertEquals(StatusAgenda.DISPONIVEL,
					agendaRepository.findById(agenda.getId_agenda()).orElseThrow().getStatus());
			assertFalse(consultaRepository.findByAgendamentoId(agendamento.getId_agendamento()).isPresent());
		} else {
			assertEquals(StatusAgendamento.REALIZADO, resultado.getStatus());
			assertEquals(StatusAgenda.AGENDADO,
					agendaRepository.findById(agenda.getId_agenda()).orElseThrow().getStatus());
			assertTrue(consultaRepository.findByAgendamentoId(agendamento.getId_agendamento()).isPresent());
		}
	}

	@Test
	void deveReverterReservaEConfirmacaoQuandoATransacaoFalha() {
		TransactionTemplate transacao = new TransactionTemplate(transactionManager);
		Agenda horarioDisponivel = agendaRepository.save(criarAgenda(6L, LocalDate.now().plusDays(302),
				LocalTime.of(10, 0), StatusAgenda.DISPONIVEL));

		assertThrows(IllegalStateException.class, () -> transacao.executeWithoutResult(status -> {
			agendamentoService.reservar(horarioDisponivel.getId_agenda(), autenticacaoPaciente("rui@mail.com"));
			throw new IllegalStateException("Falha simulada após a reserva.");
		}));
		assertEquals(StatusAgenda.DISPONIVEL,
				agendaRepository.findById(horarioDisponivel.getId_agenda()).orElseThrow().getStatus());
		assertTrue(agendamentoRepository.findAllByAgendaId(horarioDisponivel.getId_agenda()).isEmpty());

		Agenda horarioAgendado = agendaRepository.save(criarAgenda(6L, LocalDate.now().plusDays(303),
				LocalTime.of(11, 0), StatusAgenda.AGENDADO));
		Agendamento agendamento = criarAgendamento(horarioAgendado);
		assertThrows(IllegalStateException.class, () -> transacao.executeWithoutResult(status -> {
			agendamentoAlteracaoService.confirmarPresenca(agendamento.getId_agendamento(), autenticacaoSecretaria());
			throw new IllegalStateException("Falha simulada após a confirmação.");
		}));
		assertEquals(StatusAgendamento.AGENDADO,
				agendamentoRepository.findById(agendamento.getId_agendamento()).orElseThrow().getStatus());
		assertEquals(StatusAgenda.AGENDADO,
				agendaRepository.findById(horarioAgendado.getId_agenda()).orElseThrow().getStatus());
		assertFalse(consultaRepository.findByAgendamentoId(agendamento.getId_agendamento()).isPresent());
	}

	@Test
	void contextLoads() {
	}

	@Test
	void deveExecutarConsultaDeDuplicidadeDaAgenda() {
		assertFalse(agendaRepository.existeHorarioDoMedico(6L,
				java.time.LocalDate.of(2027, 1, 5), java.time.LocalTime.of(8, 0)));
	}

	@Test
	void deveCarregarEspecialidadesDosMedicosIniciais() {
		assertEquals("Dermatologista", medicoRepository.findById(6L).orElseThrow().getEspecialidade().getNome());
		assertEquals("Cardiologista", medicoRepository.findById(7L).orElseThrow().getEspecialidade().getNome());
		assertEquals("Clínico Geral", medicoRepository.findById(8L).orElseThrow().getEspecialidade().getNome());
	}

	@Test
	void deveListarApenasEspecialidadesComMedicos() {
		List<String> especialidades = especialidadeRepository.findComMedicosOrderByNomeAsc().stream()
				.map(especialidade -> especialidade.getNome())
				.toList();

		assertEquals(List.of("Cardiologista", "Clínico Geral", "Dermatologista"), especialidades);
	}

	@Test
	@Transactional
	void deveFiltrarHorariosDisponiveisPorMedicoEspecialidadeEDia() {
		LocalDate amanha = LocalDate.now().plusDays(1);
		Agenda horarioDisponivel = agendaRepository.save(
				criarAgenda(6L, amanha, LocalTime.of(8, 0), StatusAgenda.DISPONIVEL));
		agendaRepository.save(criarAgenda(7L, amanha, LocalTime.of(8, 0), StatusAgenda.DISPONIVEL));
		agendaRepository.save(criarAgenda(6L, amanha, LocalTime.of(9, 0), StatusAgenda.AGENDADO));
		agendaRepository.flush();

		List<Agenda> horarios = agendaRepository.findDisponiveisParaReserva(
				StatusAgenda.DISPONIVEL, LocalDate.now(), LocalTime.now(), 6L,
				medicoRepository.findById(6L).orElseThrow().getEspecialidade().getId_especialidade(), amanha);

		assertEquals(1, horarios.size());
		assertEquals(horarioDisponivel.getMedico().getId(), horarios.getFirst().getMedico().getId());
		assertEquals(LocalTime.of(8, 0), horarios.getFirst().getHorario());

		List<Agenda> horariosDoMedico = agendaRepository.findDisponiveisParaReserva(
				StatusAgenda.DISPONIVEL, LocalDate.now(), LocalTime.now(), 6L, null, null);
		assertTrue(horariosDoMedico.stream()
				.anyMatch(agenda -> agenda.getId_agenda().equals(horarioDisponivel.getId_agenda())));
	}

	@Test
	void deveReservarHorarioParaOPacienteAutenticadoERevalidarDisponibilidade() {
		Agenda agenda = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().plusDays(10), LocalTime.of(12, 0), StatusAgenda.DISPONIVEL));
		long consultasAntes = consultaRepository.count();

		Agendamento reserva = agendamentoService.reservar(agenda.getId_agenda(),
				new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
						"rui@mail.com", null,
						org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_PACIENTE")));

		assertEquals(3L, reserva.getPaciente().getId());
		assertEquals(StatusAgendamento.AGENDADO, reserva.getStatus());
		assertEquals(StatusAgenda.AGENDADO,
				agendaRepository.findById(agenda.getId_agenda()).orElseThrow().getStatus());
		assertEquals(1, agendamentoRepository.findAllByAgendaId(agenda.getId_agenda()).size());
		assertEquals(consultasAntes, consultaRepository.count());

		assertThrows(RegraAgendaException.class, () -> agendamentoService.reservar(agenda.getId_agenda(),
				new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
						"ana@mail.com", null,
						org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_PACIENTE"))));
	}

	@Test
	void deveCancelarPreservandoHistoricoESemLiberarReservaPosterior() {
		Agenda agenda = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().plusDays(11), LocalTime.of(13, 0), StatusAgenda.DISPONIVEL));
		var autenticacaoRui = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
				"rui@mail.com", null,
				org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_PACIENTE"));
		Agendamento reservaCancelada = agendamentoService.reservar(agenda.getId_agenda(), autenticacaoRui);

		agendamentoAlteracaoService.cancelar(reservaCancelada.getId_agendamento(), autenticacaoRui);

		assertEquals(StatusAgendamento.CANCELADO,
				agendamentoRepository.findById(reservaCancelada.getId_agendamento()).orElseThrow().getStatus());
		assertEquals("Cancelado pelo próprio paciente.", agendamentoRepository
				.findById(reservaCancelada.getId_agendamento()).orElseThrow().getMotivoCancelamento());
		assertEquals(StatusAgenda.DISPONIVEL,
				agendaRepository.findById(agenda.getId_agenda()).orElseThrow().getStatus());

		Agenda agendaReservadaNovamente = agendaRepository.findById(agenda.getId_agenda()).orElseThrow();
		agendaReservadaNovamente.setStatus(StatusAgenda.AGENDADO);
		agendaRepository.save(agendaReservadaNovamente);
		Agendamento novaReserva = new Agendamento();
		novaReserva.setAgenda(agendaReservadaNovamente);
		novaReserva.setPaciente(pacienteRepository.findByEmailIgnoreCase("ana@mail.com").orElseThrow());
		novaReserva.setStatus(StatusAgendamento.REALIZADO);
		agendamentoRepository.save(novaReserva);

		assertThrows(RegraAgendaException.class,
				() -> agendamentoAlteracaoService.cancelar(reservaCancelada.getId_agendamento(), autenticacaoRui));
		assertEquals(StatusAgenda.AGENDADO,
				agendaRepository.findById(agenda.getId_agenda()).orElseThrow().getStatus());
		assertEquals(2, agendamentoRepository.findAllByAgendaId(agenda.getId_agenda()).size());
	}

	@Test
	@Transactional
	void deveCancelarAgendamentoPassadoDoPacienteSemLiberarHorario() throws Exception {
		Agenda agendaPassada = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().minusDays(1), LocalTime.of(8, 0), StatusAgenda.AGENDADO));
		Agendamento agendamento = criarAgendamento(agendaPassada);

		mockMvc.perform(post("/agendamento/{id}/cancelar", agendamento.getId_agendamento())
				.with(user(usuarioDetailsService.loadUserByUsername("rui@mail.com")))
				.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/agendamento/meus"))
				.andExpect(flash().attribute("mensagemSucesso", "Agendamento cancelado com sucesso"));

		assertEquals(StatusAgendamento.CANCELADO,
				agendamentoRepository.findById(agendamento.getId_agendamento()).orElseThrow().getStatus());
		assertEquals(StatusAgenda.AGENDADO,
				agendaRepository.findById(agendaPassada.getId_agenda()).orElseThrow().getStatus());
	}

	@Test
	@Transactional
	void devePermitirConfirmacaoECancelamentoPeloPacienteSemCriarConsulta() throws Exception {
		Agenda agendaConfirmacao = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().plusDays(60), LocalTime.of(8, 0), StatusAgenda.AGENDADO));
		Agendamento agendamentoConfirmacao = criarAgendamento(agendaConfirmacao);
		agendamentoConfirmacao.setTokenConfirmacaoPresenca(java.util.UUID.randomUUID().toString());
		agendamentoConfirmacao.setExpiracaoTokenConfirmacao(java.time.LocalDateTime.now().plusMinutes(10));
		agendamentoRepository.save(agendamentoConfirmacao);
		long consultasAntes = consultaRepository.count();

		mockMvc.perform(get("/confirmacao-presenca")
				.param("token", agendamentoConfirmacao.getTokenConfirmacaoPresenca()))
				.andExpect(status().isOk())
				.andExpect(view().name("confirmacao-presenca/form"))
				.andExpect(content().string(containsString("Confirmar presença")))
				.andExpect(content().string(containsString("logo.png")));

		mockMvc.perform(post("/confirmacao-presenca/confirmar")
				.with(csrf())
				.param("token", agendamentoConfirmacao.getTokenConfirmacaoPresenca()))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/confirmacao-presenca/resultado"));
		assertEquals(StatusAgendamento.CONFIRMADO, agendamentoRepository
				.findById(agendamentoConfirmacao.getId_agendamento()).orElseThrow().getStatus());
		assertEquals(consultasAntes, consultaRepository.count());

		Agenda agendaCancelamento = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().plusDays(61), LocalTime.of(8, 0), StatusAgenda.AGENDADO));
		Agendamento agendamentoCancelamento = criarAgendamento(agendaCancelamento);
		agendamentoCancelamento.setTokenConfirmacaoPresenca(java.util.UUID.randomUUID().toString());
		agendamentoCancelamento.setExpiracaoTokenConfirmacao(java.time.LocalDateTime.now().plusMinutes(10));
		agendamentoRepository.save(agendamentoCancelamento);

		mockMvc.perform(post("/confirmacao-presenca/cancelar")
				.with(csrf())
				.param("token", agendamentoCancelamento.getTokenConfirmacaoPresenca()))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/confirmacao-presenca/resultado"));
		assertEquals(StatusAgendamento.CANCELADO, agendamentoRepository
				.findById(agendamentoCancelamento.getId_agendamento()).orElseThrow().getStatus());
		assertEquals(StatusAgenda.DISPONIVEL, agendaRepository
				.findById(agendaCancelamento.getId_agenda()).orElseThrow().getStatus());
		assertEquals("Cancelado pelo próprio paciente.", agendamentoRepository
				.findById(agendamentoCancelamento.getId_agendamento()).orElseThrow().getMotivoCancelamento());

		Agenda agendaPerfil = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().plusDays(62), LocalTime.of(8, 0), StatusAgenda.AGENDADO));
		Agendamento agendamentoPerfil = criarAgendamento(agendaPerfil);
		mockMvc.perform(post("/agendamento/{id}/confirmar-presenca", agendamentoPerfil.getId_agendamento())
				.with(user(usuarioDetailsService.loadUserByUsername("rui@mail.com")))
				.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/agendamento/meus"));
		assertEquals(StatusAgendamento.CONFIRMADO,
				agendamentoRepository.findById(agendamentoPerfil.getId_agendamento()).orElseThrow().getStatus());
	}

	@Test
	@Transactional
	void deveCancelarAgendamentoDaClinicaConformeDecisaoSobreHorario() throws Exception {
		Agenda futuroMantido = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().plusDays(50), LocalTime.of(8, 0), StatusAgenda.AGENDADO));
		Agendamento agendamentoMantido = criarAgendamento(futuroMantido);
		assertFalse(agendamentoAlteracaoService.cancelar(agendamentoMantido.getId_agendamento(), false,
				"Horário utilizado para outra consulta.", autenticacaoSecretaria()));
		assertEquals(StatusAgendamento.CANCELADO,
				agendamentoRepository.findById(agendamentoMantido.getId_agendamento()).orElseThrow().getStatus());
		assertEquals(StatusAgenda.AGENDADO,
				agendaRepository.findById(futuroMantido.getId_agenda()).orElseThrow().getStatus());
		assertEquals("Horário utilizado para outra consulta.", agendamentoRepository
				.findById(agendamentoMantido.getId_agendamento()).orElseThrow().getMotivoCancelamento());

		Agenda futuroLiberado = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().plusDays(51), LocalTime.of(8, 0), StatusAgenda.AGENDADO));
		Agendamento agendamentoLiberado = criarAgendamento(futuroLiberado);
		assertTrue(agendamentoAlteracaoService.cancelar(agendamentoLiberado.getId_agendamento(), true,
				"Paciente solicitou cancelamento.", autenticacaoSecretaria()));
		assertEquals(StatusAgenda.DISPONIVEL,
				agendaRepository.findById(futuroLiberado.getId_agenda()).orElseThrow().getStatus());

		Agenda passado = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().minusDays(1), LocalTime.of(8, 0), StatusAgenda.AGENDADO));
		Agendamento agendamentoPassado = criarAgendamento(passado);
		assertFalse(agendamentoAlteracaoService.cancelar(agendamentoPassado.getId_agendamento(), null,
				"Paciente não compareceu.", autenticacaoSecretaria()));
		assertEquals(StatusAgenda.AGENDADO,
				agendaRepository.findById(passado.getId_agenda()).orElseThrow().getStatus());

		Agenda agendaDaMedica = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().plusDays(52), LocalTime.of(8, 0), StatusAgenda.AGENDADO));
		Agendamento agendamentoDaMedica = criarAgendamento(agendaDaMedica);
		mockMvc.perform(post("/agendamento/{id}/cancelar", agendamentoDaMedica.getId_agendamento())
				.with(user(usuarioDetailsService.loadUserByUsername("maria@mail.com")))
				.with(csrf())
				.param("disponibilizarHorario", "true")
				.param("motivoCancelamento", "Paciente desistiu do atendimento."))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/agendamento/medico"));
		assertEquals(StatusAgenda.DISPONIVEL,
				agendaRepository.findById(agendaDaMedica.getId_agenda()).orElseThrow().getStatus());
		assertEquals("Paciente desistiu do atendimento.", agendamentoRepository
				.findById(agendamentoDaMedica.getId_agendamento()).orElseThrow().getMotivoCancelamento());

		Agenda agendaDeOutroMedico = agendaRepository.save(
				criarAgenda(7L, LocalDate.now().plusDays(53), LocalTime.of(8, 0), StatusAgenda.AGENDADO));
		Agendamento agendamentoDeOutroMedico = criarAgendamento(agendaDeOutroMedico);
		assertThrows(RegraAgendaException.class, () -> agendamentoAlteracaoService.cancelar(
				agendamentoDeOutroMedico.getId_agendamento(), true, "Sem permissão", autenticacaoMedicoMaria()));

		mockMvc.perform(get("/agendamento/list")
				.with(user(usuarioDetailsService.loadUserByUsername("analima@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("modalCancelarAgendamento")))
				.andExpect(content().string(containsString("motivoCancelamento")))
				.andExpect(content().string(containsString("name=\"_csrf\"")));
		mockMvc.perform(get("/agendamento/medico")
				.with(user(usuarioDetailsService.loadUserByUsername("maria@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("modalCancelarAgendamento")));
	}

	@Test
	void deveCancelarConsultaComMotivoELiberarSomenteHorarioFuturoEscolhido() throws Exception {
		Agenda agendaFutura = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().plusDays(12), LocalTime.of(14, 0), StatusAgenda.AGENDADO));
		Consulta consultaFutura = consultaRepository.save(criarConsultaAgendada(agendaFutura, "Consulta futura"));
		CancelamentoConsultaForm cancelamentoFuturo = cancelamento(consultaFutura.getId_consulta(), "Paciente desistiu", true);

		boolean horarioLiberado = consultaCancelamentoService.cancelar(cancelamentoFuturo, autenticacaoSecretaria());

		assertEquals(true, horarioLiberado);
		assertEquals(StatusConsulta.CANCELADA,
				consultaRepository.findById(consultaFutura.getId_consulta()).orElseThrow().getStatus());
		assertEquals("Paciente desistiu", consultaRepository.findById(consultaFutura.getId_consulta())
				.orElseThrow().getMotivoCancelamento());
		assertEquals(StatusAgenda.DISPONIVEL,
				agendaRepository.findById(agendaFutura.getId_agenda()).orElseThrow().getStatus());
		mockMvc.perform(get("/consulta/edit/{id}", consultaFutura.getId_consulta())
				.with(user(usuarioDetailsService.loadUserByUsername("analima@mail.com"))))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/consulta/list"));

		Agenda agendaPassada = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().minusDays(1), LocalTime.of(14, 0), StatusAgenda.AGENDADO));
		Consulta consultaPassada = consultaRepository.save(criarConsultaAgendada(agendaPassada, "Consulta passada"));

		boolean horarioPassadoLiberado = consultaCancelamentoService.cancelar(
				cancelamento(consultaPassada.getId_consulta(), "Atendimento não ocorreu", true), autenticacaoSecretaria());

		assertEquals(false, horarioPassadoLiberado);
		assertEquals(StatusAgenda.AGENDADO,
				agendaRepository.findById(agendaPassada.getId_agenda()).orElseThrow().getStatus());
	}

	@Test
	void devePermitirTransicaoDeConsultaParaEmAtendimentoEConcluida() throws Exception {
		Agenda agenda = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().plusDays(13), LocalTime.of(15, 0), StatusAgenda.AGENDADO));
		Consulta consulta = consultaRepository.save(criarConsultaAgendada(agenda, "Consulta para atendimento"));
		mockMvc.perform(get("/consulta/edit/{id}", consulta.getId_consulta())
				.with(user(usuarioDetailsService.loadUserByUsername("maria@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("value=\"EM_ATENDIMENTO\"")));

		atualizarStatusDaConsulta(consulta, StatusConsulta.EM_ATENDIMENTO);
		assertEquals(StatusConsulta.EM_ATENDIMENTO,
				consultaRepository.findById(consulta.getId_consulta()).orElseThrow().getStatus());

		consulta = consultaRepository.findById(consulta.getId_consulta()).orElseThrow();
		atualizarStatusDaConsulta(consulta, StatusConsulta.CONCLUIDA);
		assertEquals(StatusConsulta.CONCLUIDA,
				consultaRepository.findById(consulta.getId_consulta()).orElseThrow().getStatus());
		Long consultaConcluidaId = consulta.getId_consulta();
		mockMvc.perform(get("/consulta/edit/{id}", consultaConcluidaId)
				.with(user(usuarioDetailsService.loadUserByUsername("maria@mail.com"))))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/consulta/list"));
		assertThrows(RegraAgendaException.class, () -> consultaCancelamentoService.cancelar(
				cancelamento(consultaConcluidaId, "Não deve cancelar", true), autenticacaoSecretaria()));
	}

	@Test
	void deveListarInicialmenteConsultasAtivasEFiltrarPorStatusEData() throws Exception {
		LocalDate dataCriada = LocalDate.now().plusDays(14);
		Consulta criada = consultaRepository.save(criarConsultaAgendada(
				agendaRepository.save(criarAgenda(6L, dataCriada, LocalTime.of(8, 0), StatusAgenda.AGENDADO)), "Criada"));

		Consulta emAtendimento = consultaRepository.save(criarConsultaAgendada(
				agendaRepository.save(criarAgenda(6L, dataCriada.plusDays(1), LocalTime.of(8, 0), StatusAgenda.AGENDADO)),
				"Em atendimento"));
		emAtendimento.setStatus(StatusConsulta.EM_ATENDIMENTO);
		consultaRepository.save(emAtendimento);

		Consulta concluida = consultaRepository.save(criarConsultaAgendada(
				agendaRepository.save(criarAgenda(6L, dataCriada.plusDays(2), LocalTime.of(8, 0), StatusAgenda.AGENDADO)),
				"Concluída"));
		concluida.setStatus(StatusConsulta.CONCLUIDA);
		consultaRepository.save(concluida);

		mockMvc.perform(get("/consulta/list")
				.with(user(usuarioDetailsService.loadUserByUsername("sam@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(view().name("consulta/list"))
				.andExpect(model().attribute("totalConsultas", 2));

		mockMvc.perform(get("/consulta/list")
				.param("status", "CONCLUIDA")
				.param("data", dataCriada.plusDays(2).toString())
				.with(user(usuarioDetailsService.loadUserByUsername("sam@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(model().attribute("totalConsultas", 1));
	}

	@Test
	@Transactional
	void deveRegistrarProntuarioDuranteAtendimentoEExibirHistoricoNaConsulta() throws Exception {
		Agenda agenda = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().plusDays(15), LocalTime.of(9, 0), StatusAgenda.AGENDADO));
		Consulta consulta = consultaRepository.save(criarConsultaAgendada(agenda, "Observação da recepção"));
		consulta.setStatus(StatusConsulta.EM_ATENDIMENTO);
		consultaRepository.save(consulta);

		RegistroProntuarioForm form = new RegistroProntuarioForm();
		form.setConteudo("Paciente relata melhora dos sintomas.");
		mockMvc.perform(post("/consulta/{id}/prontuario", consulta.getId_consulta())
				.with(user(usuarioDetailsService.loadUserByUsername("maria@mail.com")))
				.with(csrf())
				.param("conteudo", form.getConteudo()))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/consulta/" + consulta.getId_consulta()));

		List<RegistroProntuario> registrosDaConsulta = registroProntuarioRepository
				.findAllByConsultaIdOrderByRegistradoEmAsc(consulta.getId_consulta());
		assertEquals(1, registrosDaConsulta.size());
		assertEquals("Paciente relata melhora dos sintomas.", registrosDaConsulta.getFirst().getConteudo());
		assertEquals(consulta.getPaciente().getId(), registrosDaConsulta.getFirst().getPaciente().getId());
		assertEquals(consulta.getMedico().getId(), registrosDaConsulta.getFirst().getMedico().getId());
		assertEquals("Observação da recepção", consultaRepository.findById(consulta.getId_consulta())
				.orElseThrow().getObservacao());

		mockMvc.perform(get("/consulta/{id}", consulta.getId_consulta())
				.with(user(usuarioDetailsService.loadUserByUsername("maria@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Prontuário do paciente")))
				.andExpect(content().string(containsString("Paciente relata melhora dos sintomas.")))
				.andExpect(content().string(containsString("Observação administrativa")));

		assertThrows(RegraAgendaException.class, () -> prontuarioService.registrar(consulta.getId_consulta(), form,
				new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("derick@mail.com", null,
						org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_MEDICO", "ROLE_ADMIN"))));
	}

	private void atualizarStatusDaConsulta(Consulta consulta, StatusConsulta statusConsulta) throws Exception {
		mockMvc.perform(post("/consulta/update")
				.with(user(usuarioDetailsService.loadUserByUsername("maria@mail.com")))
				.with(csrf())
				.param("id_consulta", consulta.getId_consulta().toString())
				.param("data", consulta.getData().toString())
				.param("paciente.id", consulta.getPaciente().getId().toString())
				.param("medico.id", consulta.getMedico().getId().toString())
				.param("valor", consulta.getValor().toPlainString())
				.param("observacao", consulta.getObservacao())
				.param("status", statusConsulta.name()))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/consulta/list"));
	}

	private Consulta criarConsultaAgendada(Agenda agenda, String observacao) {
		Agendamento agendamento = new Agendamento();
		agendamento.setAgenda(agenda);
		agendamento.setPaciente(pacienteRepository.findByEmailIgnoreCase("rui@mail.com").orElseThrow());
		agendamento.setStatus(StatusAgendamento.REALIZADO);
		agendamento = agendamentoRepository.save(agendamento);

		Consulta consulta = new Consulta();
		consulta.setAgendamento(agendamento);
		consulta.setPaciente(agendamento.getPaciente());
		consulta.setMedico(agenda.getMedico());
		consulta.setData(agenda.getData().atTime(agenda.getHorario()));
		consulta.setValor(new BigDecimal("100.00"));
		consulta.setObservacao(observacao);
		consulta.setStatus(StatusConsulta.CRIADA);
		return consulta;
	}

	private Agendamento criarAgendamento(Agenda agenda) {
		Agendamento agendamento = new Agendamento();
		agendamento.setAgenda(agenda);
		agendamento.setPaciente(pacienteRepository.findByEmailIgnoreCase("rui@mail.com").orElseThrow());
		agendamento.setStatus(StatusAgendamento.AGENDADO);
		return agendamentoRepository.save(agendamento);
	}

	private CancelamentoConsultaForm cancelamento(Long consultaId, String motivo, boolean disponibilizarHorario) {
		CancelamentoConsultaForm form = new CancelamentoConsultaForm();
		form.setConsultaId(consultaId);
		form.setMotivoCancelamento(motivo);
		form.setDisponibilizarHorario(disponibilizarHorario);
		return form;
	}

	private org.springframework.security.core.Authentication autenticacaoSecretaria() {
		return new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
				"analima@mail.com", null,
				org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_SECRETARIA"));
	}

	private org.springframework.security.core.Authentication autenticacaoPaciente(String email) {
		return new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
				email, null,
				org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_PACIENTE"));
	}

	private org.springframework.security.core.Authentication autenticacaoMedicoMaria() {
		return new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
				"maria@mail.com", null,
				org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_MEDICO"));
	}

	private Agenda criarAgenda(Long medicoId, LocalDate data, LocalTime horario, StatusAgenda status) {
		Agenda agenda = new Agenda();
		agenda.setMedico(medicoRepository.findById(medicoId).orElseThrow());
		agenda.setData(data);
		agenda.setHorario(horario);
		agenda.setStatus(status);
		return agenda;
	}

	@Test
	@Transactional
	void devePermitirFiltroPorEspecialidadeSemExigirMedico() throws Exception {
		LocalDate data = LocalDate.now().plusDays(90);
		agendaRepository.save(criarAgenda(6L, data, LocalTime.of(8, 0), StatusAgenda.DISPONIVEL));
		mockMvc.perform(get("/agenda/disponiveis")
				.param("especialidadeId", "3")
				.param("data", data.toString())
				.with(user(usuarioDetailsService.loadUserByUsername("sam@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(view().name("agenda/disponiveis"))
				.andExpect(model().attribute("medicoId", org.hamcrest.Matchers.nullValue()))
				.andExpect(model().attribute("totalHorarios", 1));
	}

	@Test
	void deveBloquearConsultaDeAgendamentosPorIdentificadorNaUrl() throws Exception {
		mockMvc.perform(get("/agendamento/paciente/4")
				.with(user(usuarioDetailsService.loadUserByUsername("rui@mail.com"))))
				.andExpect(status().isForbidden());
	}

	@Test
	void deveListarHorariosDisponiveisERestringirMedicoAPropriaAgenda() throws Exception {
		LocalDate data = LocalDate.now().plusDays(30);
		agendaRepository.save(criarAgenda(6L, data, LocalTime.of(14, 0), StatusAgenda.DISPONIVEL));
		agendaRepository.save(criarAgenda(7L, data, LocalTime.of(14, 0), StatusAgenda.DISPONIVEL));

		mockMvc.perform(get("/agenda/disponiveis")
				.param("medicoId", "7")
				.param("data", data.toString())
				.with(user(usuarioDetailsService.loadUserByUsername("maria@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(view().name("agenda/disponiveis"))
				.andExpect(model().attribute("medicoId", 6L))
				.andExpect(model().attribute("totalHorarios", 1));

		mockMvc.perform(get("/agenda/disponiveis")
				.param("medicoId", "7")
				.param("data", data.toString())
				.with(user(usuarioDetailsService.loadUserByUsername("analima@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(model().attribute("medicoId", 7L))
				.andExpect(model().attribute("totalHorarios", 1));
	}

	@Test
	@Transactional
	void deveCriarConsultaSomenteAoConfirmarComparecimentoPelaEquipe() throws Exception {
		Agenda agenda = agendaRepository.save(criarAgenda(6L, LocalDate.now().plusDays(31),
				LocalTime.of(15, 0), StatusAgenda.AGENDADO));
		Agendamento agendamento = criarAgendamento(agenda);
		agendamento.setStatus(StatusAgendamento.CONFIRMADO);
		agendamento.setTokenConfirmacaoPresenca(java.util.UUID.randomUUID().toString());
		agendamento.setExpiracaoTokenConfirmacao(java.time.LocalDateTime.now().plusMinutes(10));
		String tokenConfirmacao = agendamento.getTokenConfirmacaoPresenca();
		agendamentoRepository.save(agendamento);
		long consultasAntes = consultaRepository.count();

		mockMvc.perform(post("/agendamento/{id}/confirmar-presenca", agendamento.getId_agendamento())
				.with(user(usuarioDetailsService.loadUserByUsername("analima@mail.com")))
				.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/agendamento/list"));

		Agendamento realizado = agendamentoRepository.findById(agendamento.getId_agendamento()).orElseThrow();
		assertEquals(StatusAgendamento.REALIZADO, realizado.getStatus());
		assertEquals(StatusAgenda.AGENDADO, agendaRepository.findById(agenda.getId_agenda()).orElseThrow().getStatus());
		assertEquals(consultasAntes + 1, consultaRepository.count());
		Consulta consulta = consultaRepository.findByAgendamentoId(agendamento.getId_agendamento()).orElseThrow();
		assertEquals(agendamento.getPaciente().getId(), consulta.getPaciente().getId());
		assertEquals(agenda.getMedico().getId(), consulta.getMedico().getId());
		assertEquals(agenda.getData().atTime(agenda.getHorario()), consulta.getData());
		assertEquals(StatusConsulta.CRIADA, consulta.getStatus());
		assertEquals(null, consulta.getValor());
		assertEquals(null, consulta.getObservacao());
		mockMvc.perform(post("/consulta/update")
				.with(user(usuarioDetailsService.loadUserByUsername("analima@mail.com")))
				.with(csrf())
				.param("id_consulta", consulta.getId_consulta().toString())
				.param("data", consulta.getData().toString())
				.param("paciente.id", consulta.getPaciente().getId().toString())
				.param("medico.id", consulta.getMedico().getId().toString())
				.param("status", StatusConsulta.EM_ATENDIMENTO.name()))
				.andExpect(status().isOk())
				.andExpect(view().name("consulta/form"))
				.andExpect(model().attributeHasFieldErrors("consulta", "valor", "observacao"));

		assertThrows(RegraAgendaException.class,
				() -> agendamentoAlteracaoService.confirmarPresenca(agendamento.getId_agendamento(), autenticacaoSecretaria()));
		mockMvc.perform(get("/confirmacao-presenca").param("token", tokenConfirmacao))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("O link de confirmação é inválido ou expirou.")));
		mockMvc.perform(get("/agendamento/list")
				.with(user(usuarioDetailsService.loadUserByUsername("analima@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Ver consulta")));
		mockMvc.perform(get("/consulta/list")
				.with(user(usuarioDetailsService.loadUserByUsername("analima@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("-")));
	}

	@Test
	@Transactional
	void devePermitirCriacaoManualDaConsultaComComparecimentoDeclarado() throws Exception {
		Agenda agenda = agendaRepository.save(criarAgenda(6L, LocalDate.now().plusDays(70),
				LocalTime.of(9, 0), StatusAgenda.DISPONIVEL));

		mockMvc.perform(get("/consulta/form")
				.param("agendaId", agenda.getId_agenda().toString())
				.with(user(usuarioDetailsService.loadUserByUsername("analima@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(view().name("consulta/cadastro-form"))
				.andExpect(model().attribute("cadastroConsulta",
						hasProperty("agendaId", is(agenda.getId_agenda()))));

		mockMvc.perform(post("/consulta/save")
				.with(user(usuarioDetailsService.loadUserByUsername("analima@mail.com")))
				.with(csrf())
				.param("agendaId", agenda.getId_agenda().toString())
				.param("pacienteId", "3")
				.param("presencaConfirmada", "true"))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/consulta/list"));

		Agendamento agendamento = agendamentoRepository.findAllByAgendaId(agenda.getId_agenda()).getFirst();
		assertEquals(StatusAgendamento.REALIZADO, agendamento.getStatus());
		Consulta consulta = consultaRepository.findByAgendamentoId(agendamento.getId_agendamento()).orElseThrow();
		assertEquals(null, consulta.getValor());
		assertEquals(null, consulta.getObservacao());
	}


	@Test
	@Transactional
	void deveExcluirPacienteEDesvincularSuaCredencialDeAcesso() throws Exception {
		mockMvc.perform(post("/paciente/remove/{id}", 5L)
				.with(user(usuarioDetailsService.loadUserByUsername("sam@mail.com")))
				.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/paciente/list"));

		assertFalse(pacienteRepository.existsById(5L));
		assertFalse(usuarioRepository.findByLogin("bia@mail.com").isPresent());
	}

	@Test
	@Transactional
	void deveExcluirMedicoEDesvincularSuaCredencialDeAcesso() throws Exception {
		mockMvc.perform(post("/medico/remove/{id}", 8L)
				.with(user(usuarioDetailsService.loadUserByUsername("sam@mail.com")))
				.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/medico/list"));

		assertFalse(medicoRepository.existsById(8L));
		assertFalse(usuarioRepository.findByLogin("antonio@mail.com").isPresent());
	}

	@Test
	@Transactional
	void deveExcluirAdministradorEDesvincularSuaCredencialDeAcesso() throws Exception {
		mockMvc.perform(post("/administrador/remove/{id}", 2L)
				.with(user(usuarioDetailsService.loadUserByUsername("sam@mail.com")))
				.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/administrador/list"));

		assertFalse(administradorRepository.existsById(2L));
		assertFalse(usuarioRepository.findByLogin("paulo@mail.com").isPresent());
	}

	@Test
	@Transactional
	void deveExcluirSecretariaEDesvincularSuaCredencialDeAcesso() throws Exception {
		mockMvc.perform(post("/secretaria/remove/{id}", 9L)
				.with(user(usuarioDetailsService.loadUserByUsername("sam@mail.com")))
				.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(view().name("redirect:/secretaria/list"));

		assertFalse(secretariaRepository.existsById(9L));
		assertFalse(usuarioRepository.findByLogin("analima@mail.com").isPresent());
	}

	@Test
	void devePermitirSomenteListagemDeSecretariasParaMedicoESecretaria() throws Exception {
		mockMvc.perform(get("/secretaria/list")
				.with(user(usuarioDetailsService.loadUserByUsername("maria@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Lista de Secretárias")))
				.andExpect(content().string(not(containsString("Cadastrar</a>"))))
				.andExpect(content().string(not(containsString("12345678909"))));

		mockMvc.perform(get("/secretaria/list")
				.with(user(usuarioDetailsService.loadUserByUsername("analima@mail.com"))))
				.andExpect(status().isOk());

		mockMvc.perform(get("/secretaria/form")
				.with(user(usuarioDetailsService.loadUserByUsername("maria@mail.com"))))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/secretaria/remove/{id}", 9L)
				.with(user(usuarioDetailsService.loadUserByUsername("analima@mail.com")))
				.with(csrf()))
				.andExpect(status().isForbidden());
	}

	@Test
	void deveExibirErrosAoCadastrarPacienteInvalido() throws Exception {
		mockMvc.perform(post("/paciente/save")
				.with(user(usuarioDetailsService.loadUserByUsername("sam@mail.com")))
				.with(csrf())
				.param("nome", "A")
				.param("cpf", "123")
				.param("email", "email-invalido")
				.param("telefone", "12"))
				.andExpect(status().isOk())
				.andExpect(view().name("paciente/form"))
				.andExpect(model().attributeHasFieldErrors("paciente", "nome", "cpf", "email", "telefone"))
				.andExpect(content().string(containsString("O CPF deve conter exatamente 11 dígitos numéricos.")));
	}

}
