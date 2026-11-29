package br.edu.ifto.pwebII.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class RegistroProntuarioForm {

    @NotBlank(message = "Informe o registro para o prontuário.")
    @Size(max = 4000, message = "O registro do prontuário deve ter no máximo 4000 caracteres.")
    private String conteudo;

    public String getConteudo() {
        return conteudo;
    }

    public void setConteudo(String conteudo) {
        this.conteudo = conteudo;
    }
}
