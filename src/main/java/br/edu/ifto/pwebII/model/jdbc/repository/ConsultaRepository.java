package br.edu.ifto.pwebII.model.jdbc.repository;

import br.edu.ifto.pwebII.model.entity.Consulta;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.time.LocalDateTime;

public interface ConsultaRepository extends JpaRepository<Consulta, Long> {

    List<Consulta> findAllByPaciente_Id(Long id);
    List<Consulta> findAllByMedico_Id(Long id);

    @Query("select consulta from Consulta consulta where consulta.agendamento.id_agendamento = :agendamentoId")
    java.util.Optional<Consulta> findByAgendamentoId(@Param("agendamentoId") Long agendamentoId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select consulta from Consulta consulta where consulta.id_consulta = :id")
    java.util.Optional<Consulta> findByIdComBloqueio(@Param("id") Long id);

    @Query("""
            select consulta
            from Consulta consulta
            join fetch consulta.medico medico
            join fetch consulta.paciente paciente
            where consulta.status in :status
              and (:medicoId is null or medico.id = :medicoId)
              and (:pacienteId is null or paciente.id = :pacienteId)
              and (:inicioDia is null or (consulta.data >= :inicioDia and consulta.data < :fimDia))
            order by consulta.data asc
            """)
    List<Consulta> findComFiltros(@Param("status") List<br.edu.ifto.pwebII.model.entity.StatusConsulta> status,
                                  @Param("medicoId") Long medicoId,
                                  @Param("pacienteId") Long pacienteId,
                                  @Param("inicioDia") LocalDateTime inicioDia,
                                  @Param("fimDia") LocalDateTime fimDia);

}
