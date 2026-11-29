package br.edu.ifto.pwebII.model.jdbc.repository;

import br.edu.ifto.pwebII.model.entity.Agendamento;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AgendamentoRepository extends JpaRepository<Agendamento, Long> {

    @Query("select agendamento from Agendamento agendamento where agendamento.agenda.id_agenda = :idAgenda")
    List<Agendamento> findAllByAgendaId(@Param("idAgenda") Long idAgenda);

    List<Agendamento> findAllByPaciente_Id(Long idPaciente);

    @Query("select agendamento.agenda.id_agenda from Agendamento agendamento where agendamento.id_agendamento = :id")
    java.util.Optional<Long> findAgendaIdById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select agendamento
            from Agendamento agendamento
            join fetch agendamento.agenda agenda
            join fetch agenda.medico
            join fetch agendamento.paciente
            where agendamento.id_agendamento = :id
            """)
    java.util.Optional<Agendamento> findByIdComBloqueio(@Param("id") Long id);

    @Query("""
            select agendamento
            from Agendamento agendamento
            join fetch agendamento.agenda agenda
            join fetch agenda.medico medico
            join fetch medico.especialidade
            join fetch agendamento.paciente
            where agendamento.tokenConfirmacaoPresenca = :token
            """)
    java.util.Optional<Agendamento> findPorTokenConfirmacaoComDados(@Param("token") String token);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select agendamento
            from Agendamento agendamento
            join fetch agendamento.agenda agenda
            join fetch agenda.medico
            join fetch agendamento.paciente
            where agendamento.tokenConfirmacaoPresenca = :token
            """)
    java.util.Optional<Agendamento> findPorTokenConfirmacaoComBloqueio(@Param("token") String token);

    @Query("""
            select agendamento
            from Agendamento agendamento
            join fetch agendamento.agenda agenda
            join fetch agenda.medico medico
            join fetch medico.especialidade
            join fetch agendamento.paciente
            where agendamento.status = :status
              and agendamento.lembreteConfirmacaoEnviadoEm is null
            """)
    List<Agendamento> findPendentesDeLembrete(@Param("status") br.edu.ifto.pwebII.model.entity.StatusAgendamento status);

    @Query("""
            select agendamento
            from Agendamento agendamento
            join fetch agendamento.agenda agenda
            join fetch agenda.medico medico
            join fetch medico.especialidade
            join fetch agendamento.paciente paciente
            left join fetch agendamento.consulta
            where paciente.id = :pacienteId
            order by agenda.data asc, agenda.horario asc
            """)
    List<Agendamento> findTodosDoPacienteComDados(@Param("pacienteId") Long pacienteId);

    @Query("""
            select agendamento
            from Agendamento agendamento
            join fetch agendamento.agenda agenda
            join fetch agenda.medico medico
            join fetch medico.especialidade
            join fetch agendamento.paciente paciente
            left join fetch agendamento.consulta
            where medico.id = :medicoId
            order by agenda.data asc, agenda.horario asc
            """)
    List<Agendamento> findTodosDoMedicoComDados(@Param("medicoId") Long medicoId);

    @Query("""
            select agendamento
            from Agendamento agendamento
            join fetch agendamento.agenda agenda
            join fetch agenda.medico medico
            join fetch medico.especialidade
            join fetch agendamento.paciente
            left join fetch agendamento.consulta
            order by agenda.data asc, agenda.horario asc
            """)
    List<Agendamento> findTodosComDados();
}
