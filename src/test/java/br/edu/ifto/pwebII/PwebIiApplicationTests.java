package br.edu.ifto.pwebII;

import br.edu.ifto.pwebII.model.entity.Agenda;
import br.edu.ifto.pwebII.model.entity.Agendamento;
import br.edu.ifto.pwebII.model.entity.Consulta;
import br.edu.ifto.pwebII.model.entity.StatusAgenda;
import br.edu.ifto.pwebII.model.entity.StatusAgendamento;
import br.edu.ifto.pwebII.model.entity.StatusConsulta;
import br.edu.ifto.pwebII.model.dto.CancelamentoConsultaForm;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendaRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.AgendamentoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.ConsultaRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.EspecialidadeRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.MedicoRepository;
import br.edu.ifto.pwebII.model.jdbc.repository.PacienteRepository;
import br.edu.ifto.pwebII.service.AgendamentoAlteracaoService;
import br.edu.ifto.pwebII.service.AgendamentoService;
import br.edu.ifto.pwebII.service.ConsultaCancelamentoService;
import br.edu.ifto.pwebII.service.RegraAgendaException;
import br.edu.ifto.pwebII.service.UsuarioDetailsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@AutoConfigureMockMvc
class PwebIiApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AgendaRepository agendaRepository;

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
	private UsuarioDetailsService usuarioDetailsService;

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
		assertEquals(1, horariosDoMedico.size());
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
		assertEquals(StatusAgenda.DISPONIVEL_ENCAIXE,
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
	void deveCancelarConsultaComMotivoELiberarSomenteHorarioFuturoEscolhido() {
		Agenda agendaFutura = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().plusDays(12), LocalTime.of(14, 0), StatusAgenda.AGENDADO));
		Consulta consultaFutura = consultaRepository.save(criarConsultaDeEncaixe(agendaFutura, "Encaixe futuro"));
		CancelamentoConsultaForm cancelamentoFuturo = cancelamento(consultaFutura.getId_consulta(), "Paciente desistiu", true);

		boolean horarioLiberado = consultaCancelamentoService.cancelar(cancelamentoFuturo, autenticacaoSecretaria());

		assertEquals(true, horarioLiberado);
		assertEquals(StatusConsulta.CANCELADA,
				consultaRepository.findById(consultaFutura.getId_consulta()).orElseThrow().getStatus());
		assertEquals("Paciente desistiu", consultaRepository.findById(consultaFutura.getId_consulta())
				.orElseThrow().getMotivoCancelamento());
		assertEquals(StatusAgenda.DISPONIVEL_ENCAIXE,
				agendaRepository.findById(agendaFutura.getId_agenda()).orElseThrow().getStatus());

		Agenda agendaPassada = agendaRepository.save(
				criarAgenda(6L, LocalDate.now().minusDays(1), LocalTime.of(14, 0), StatusAgenda.AGENDADO));
		Consulta consultaPassada = consultaRepository.save(criarConsultaDeEncaixe(agendaPassada, "Encaixe passado"));

		boolean horarioPassadoLiberado = consultaCancelamentoService.cancelar(
				cancelamento(consultaPassada.getId_consulta(), "Atendimento não ocorreu", true), autenticacaoSecretaria());

		assertEquals(false, horarioPassadoLiberado);
		assertEquals(StatusAgenda.AGENDADO,
				agendaRepository.findById(agendaPassada.getId_agenda()).orElseThrow().getStatus());
	}

	private Consulta criarConsultaDeEncaixe(Agenda agenda, String observacao) {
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

	private Agenda criarAgenda(Long medicoId, LocalDate data, LocalTime horario, StatusAgenda status) {
		Agenda agenda = new Agenda();
		agenda.setMedico(medicoRepository.findById(medicoId).orElseThrow());
		agenda.setData(data);
		agenda.setHorario(horario);
		agenda.setStatus(status);
		return agenda;
	}

	@Test
	void deveSelecionarAutomaticamenteOMedicoQuandoEspecialidadePossuirApenasUm() throws Exception {
		mockMvc.perform(get("/agenda/disponiveis")
				.param("especialidadeId", "3")
				.with(user(usuarioDetailsService.loadUserByUsername("sam@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(view().name("agenda/disponiveis"))
				.andExpect(model().attribute("medicoId", 6L))
				.andExpect(model().attribute("selecaoMedicoObrigatoria", false))
				.andExpect(model().attribute("totalHorarios", 0));
	}

	@Test
	void deveBloquearConsultaDeAgendamentosPorIdentificadorNaUrl() throws Exception {
		mockMvc.perform(get("/agendamento/paciente/4")
				.with(user(usuarioDetailsService.loadUserByUsername("rui@mail.com"))))
				.andExpect(status().isForbidden());
	}

	@Test
	void deveListarEncaixesFuturosERestringirMedicoAPropriaAgenda() throws Exception {
		LocalDate data = LocalDate.now().plusDays(30);
		agendaRepository.save(criarAgenda(6L, data, LocalTime.of(14, 0), StatusAgenda.DISPONIVEL_ENCAIXE));
		agendaRepository.save(criarAgenda(7L, data, LocalTime.of(14, 0), StatusAgenda.DISPONIVEL_ENCAIXE));

		mockMvc.perform(get("/agenda/encaixes")
				.param("medicoId", "7")
				.with(user(usuarioDetailsService.loadUserByUsername("maria@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(view().name("agenda/encaixes"))
				.andExpect(model().attribute("medicoId", 6L))
				.andExpect(model().attribute("totalHorarios", 1));

		mockMvc.perform(get("/agenda/encaixes")
				.param("medicoId", "7")
				.with(user(usuarioDetailsService.loadUserByUsername("analima@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(model().attribute("medicoId", 7L))
				.andExpect(model().attribute("totalHorarios", 1));
	}

	@Test
	void devePermitirQueMedicoAdminAgendeEncaixeDeOutroMedico() throws Exception {
		Agenda encaixeDaMaria = agendaRepository.save(criarAgenda(6L, LocalDate.now().plusDays(31),
				LocalTime.of(15, 0), StatusAgenda.DISPONIVEL));

		mockMvc.perform(get("/consulta/form")
				.param("agendaId", encaixeDaMaria.getId_agenda().toString())
				.with(user(usuarioDetailsService.loadUserByUsername("derick@mail.com"))))
				.andExpect(status().isOk())
				.andExpect(view().name("consulta/cadastro-form"))
				.andExpect(model().attribute("cadastroConsulta",
						hasProperty("agendaId", is(encaixeDaMaria.getId_agenda()))))
				.andExpect(content().string(containsString("Maria Souza")));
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
