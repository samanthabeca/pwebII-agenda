package br.edu.ifto.pwebII.model.jdbc.repository;

import br.edu.ifto.pwebII.model.entity.Consulta;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ConsultaRepository extends JpaRepository<Consulta, Long> {

    List<Consulta> findAllByPaciente_Id(Long id);
    List<Consulta> findAllByMedico_Id(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select consulta from Consulta consulta where consulta.id_consulta = :id")
    java.util.Optional<Consulta> findByIdComBloqueio(@Param("id") Long id);

}
