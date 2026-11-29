package br.edu.ifto.pwebII.model.jdbc.repository;

import br.edu.ifto.pwebII.model.entity.RegistroProntuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RegistroProntuarioRepository extends JpaRepository<RegistroProntuario, Long> {

    @Query("""
            select registro from RegistroProntuario registro
            join fetch registro.medico
            where registro.consulta.id_consulta = :consultaId
            order by registro.registradoEm asc
            """)
    List<RegistroProntuario> findAllByConsultaIdOrderByRegistradoEmAsc(@Param("consultaId") Long consultaId);

    @Query("""
            select registro from RegistroProntuario registro
            join fetch registro.consulta
            join fetch registro.medico
            where registro.paciente.id = :pacienteId
            order by registro.registradoEm desc
            """)
    List<RegistroProntuario> findAllByPacienteIdOrderByRegistradoEmDesc(@Param("pacienteId") Long pacienteId);
}
