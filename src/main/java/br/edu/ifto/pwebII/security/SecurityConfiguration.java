package br.edu.ifto.pwebII.security;

import static org.springframework.security.config.Customizer.withDefaults;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration // classe de configuração
@EnableWebSecurity // indica que serão definidas configurações personalizadas de segurança
public class SecurityConfiguration {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/css/**", "/js/**", "/imgs/**", "/h2-console/**").permitAll()
                        .requestMatchers("/pessoa/form", "/definir-senha").permitAll()
                        .requestMatchers("/confirmacao-presenca", "/confirmacao-presenca/resultado").permitAll()
                        .requestMatchers(HttpMethod.POST, "/pessoa/save").permitAll()
                        .requestMatchers(HttpMethod.POST, "/definir-senha").permitAll()
                        .requestMatchers(HttpMethod.POST, "/confirmacao-presenca/**").permitAll()
                        .requestMatchers("/pessoa/list").hasRole("ADMIN")
                        .requestMatchers("/perfil/**").authenticated()
                        .requestMatchers(HttpMethod.GET, "/secretaria/list")
                        .hasAnyRole("MEDICO", "SECRETARIA", "ADMIN")
                        .requestMatchers("/administrador/**", "/secretaria/**", "/especialidade/**").hasRole("ADMIN")
                        .requestMatchers("/paciente/form", "/paciente/save", "/paciente/edit/**", "/paciente/update",
                                "/medico/form", "/medico/save", "/medico/edit/**", "/medico/update")
                        .hasAnyRole("ADMIN", "SECRETARIA")
                        .requestMatchers("/paciente/remove/**", "/medico/remove/**").hasRole("ADMIN")
                        .requestMatchers("/consulta/form", "/consulta/save").hasAnyRole("MEDICO", "SECRETARIA", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/consulta/*/prontuario").hasRole("MEDICO")
                        .requestMatchers("/consulta/**").hasAnyRole("MEDICO", "SECRETARIA", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/consulta/cancelar").hasAnyRole("MEDICO", "SECRETARIA", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/agenda/disponiveis").authenticated()
                        .requestMatchers(HttpMethod.POST, "/agendamento/save").hasRole("PACIENTE")
                        .requestMatchers(HttpMethod.POST, "/agendamento/*/cancelar")
                        .hasAnyRole("PACIENTE", "MEDICO", "SECRETARIA", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/agendamento/*/confirmar-presenca")
                        .hasAnyRole("PACIENTE", "MEDICO", "SECRETARIA", "ADMIN")
                        .requestMatchers("/agendamento/meus").hasRole("PACIENTE")
                        .requestMatchers("/agendamento/medico").hasRole("MEDICO")
                        .requestMatchers("/agendamento/list").hasAnyRole("SECRETARIA", "ADMIN")
                        .requestMatchers("/agendamento/**").denyAll()
                        .requestMatchers("/agenda/**").hasAnyRole("MEDICO", "SECRETARIA", "ADMIN")
                        .anyRequest().authenticated() // demais requisições exigem usuário autenticado
                )
                .csrf(csrf -> csrf.ignoringRequestMatchers("/h2-console/**"))
                .headers(headers -> headers.frameOptions(frameOptions -> frameOptions.sameOrigin()))
                .formLogin(form -> form
                        .loginPage("/login") // URL da página de login que criaremos
                        .defaultSuccessUrl("/", true)
                        .permitAll() // a página de login é acessível sem autenticação
                )
                .httpBasic(withDefaults()) // autenticação básica (usuário e senha no cabeçalho HTTP)
                .logout(logout -> logout
                        .logoutSuccessUrl("/login?logout")
                        .permitAll()
                )
                .rememberMe(withDefaults()); // mantém o usuário autenticado após fechar o navegador
        return http.build();
    }

//    @Bean
//    public UserDetailsService userDetailsService(PasswordEncoder passwordEncoder) {
//        UserDetails medico = User.withUsername("medico")
//                .password(passwordEncoder.encode("123"))
//                .roles("MEDICO")
//                .build();
//        UserDetails paciente = User.withUsername("paciente")
//                .password(passwordEncoder.encode("123"))
//                .roles("PACIENTE")
//                .build();
//        UserDetails admin = User.withUsername("admin")
//                .password(passwordEncoder.encode("admin"))
//                .roles("ADMIN", "MEDICO", "PACIENTE")
//                .build();
//        return new InMemoryUserDetailsManager(medico, paciente, admin);
//    }

    /**
     * Instancia o codificador BCrypt e deixa seu controle sob responsabilidade do Spring.
     * Sempre que o Spring Security precisar codificar ou comparar uma senha, utilizará este bean.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
