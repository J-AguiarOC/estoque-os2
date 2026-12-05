package com.estoque.security;

import com.estoque.model.Perfil;
import com.estoque.model.Usuario;
import com.estoque.repository.UsuarioRepository;
import com.estoque.service.UsuarioService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

/**
 * Cria o administrador inicial quando não existe nenhum usuário.
 * Se não houver senha configurada (ADMIN_PASSWORD), o sistema NÃO sobe: falha fechada.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final String login;
    private final String senha;

    public AdminBootstrap(UsuarioRepository usuarios, PasswordEncoder encoder,
                          @Value("${app.bootstrap.admin.login}") String login,
                          @Value("${app.bootstrap.admin.password}") String senha) {
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.login = login;
        this.senha = senha;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (usuarios.count() > 0) {
            if (senha != null && !senha.isBlank()) {
                // AUDITORIA #30: a senha inicial não serve mais e fica visível no ambiente do container
                log.warn("ADMIN_PASSWORD continua definido, mas só vale na primeira subida: apague o valor no "
                        + ".env e rode \"docker compose up -d\" para tirá-lo do ambiente do container.");
            }
            return;
        }
        if (senha == null || senha.length() < 8) {
            throw new IllegalStateException("Nenhum usuário cadastrado. Defina ADMIN_PASSWORD "
                    + "(mínimo 8 caracteres) no arquivo .env para criar o administrador inicial.");
        }
        // limite do BCrypt; a política completa (PoliticaSenha) vale para os usuários criados pela API
        if (senha.getBytes(StandardCharsets.UTF_8).length > PoliticaSenha.MAX_BYTES) {
            throw new IllegalStateException("ADMIN_PASSWORD passa de %d bytes (acentos contam 2); use uma senha menor."
                    .formatted(PoliticaSenha.MAX_BYTES));
        }
        usuarios.save(new Usuario(UsuarioService.normalizarLogin(login), "Administrador",
                encoder.encode(senha), Perfil.ADMIN));
        log.warn("Administrador inicial '{}' criado. Troque a senha após o primeiro acesso.", login);
    }
}
