package br.edu.ifto.pwebII.model.jdbc.repository;

import br.edu.ifto.pwebII.model.entity.Agenda;
import br.edu.ifto.pwebII.model.entity.StatusAgenda;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;
import java.util.Optional;
import java.time.LocalDate;
import java.time.LocalTime;

public interface AgendaRepository extends JpaRepository<Agenda, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select agenda from Agenda agenda where agenda.id_agenda = :id")
    Optional<Agenda> findByIdComBloqueio(@Param("id") Long id);

    @Query("select agenda from Agenda agenda where agenda.medico.id = :medicoId")
    List<Agenda> findAllByMedicoId(@Param("medicoId") Long medicoId);

    List<Agenda> findAllByStatusOrderByDataAscHorarioAsc(StatusAgenda status);

    @Query("""
            select agenda
            from Agenda agenda
            join fetch agenda.medico medico
            join fetch medico.especialidade
            where agenda.status = :status
              and (agenda.data > :dataAtual
                   or (agenda.data = :dataAtual and agenda.horario >= :horarioAtual))
              and (:medicoId is null or medico.id = :medicoId)
              and (:especialidadeId is null or medico.especialidade.id = :especialidadeId)
              and (:data is null or agenda.data = :data)
            order by agenda.data asc, agenda.horario asc
            """)
    List<Agenda> findDisponiveisParaReserva(@Param("status") StatusAgenda status,
                                             @Param("dataAtual") LocalDate dataAtual,
                                             @Param("horarioAtual") LocalTime horarioAtual,
                                             @Param("medicoId") Long medicoId,
                                             @Param("especialidadeId") Long especialidadeId,
                                             @Param("data") LocalDate data);

    @Query("""
            select agenda
            from Agenda agenda
            join fetch agenda.medico medico
            join fetch medico.especialidade
            where agenda.status in :status
              and (agenda.data > :dataAtual
                   or (agenda.data = :dataAtual and agenda.horario >= :horarioAtual))
              and (:medicoId is null or medico.id = :medicoId)
            order by agenda.data asc, agenda.horario asc
            """)
    List<Agenda> findDisponiveisParaConsultaEncaixe(@Param("status") List<StatusAgenda> status,
                                                     @Param("dataAtual") LocalDate dataAtual,
                                                     @Param("horarioAtual") LocalTime horarioAtual,
                                                     @Param("medicoId") Long medicoId);

    @Query("""
            select case when count(agenda) > 0 then true else false end
            from Agenda agenda
            where agenda.medico.id = :medicoId
              and agenda.data = :data
              and agenda.horario = :horario
            """)
    boolean existeHorarioDoMedico(@Param("medicoId") Long medicoId,
                                  @Param("data") LocalDate data,
                                  @Param("horario") LocalTime horario);
}
