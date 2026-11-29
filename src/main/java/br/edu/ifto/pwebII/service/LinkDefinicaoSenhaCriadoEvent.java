package br.edu.ifto.pwebII.service;

/**
 * Evento publicado após a criação de uma credencial para que o e-mail seja
 * enviado somente quando a transação de cadastro tiver sido confirmada.
 */
public record LinkDefinicaoSenhaCriadoEvent(String email, String token) {
}
