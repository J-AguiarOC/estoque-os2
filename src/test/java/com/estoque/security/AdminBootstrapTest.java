package com.estoque.security;

import com.estoque.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.password.NoOpPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** AUDITORIA #30: ADMIN_PASSWORD só serve na primeira subida; se continuar no ambiente, o log avisa. */
@ExtendWith(OutputCaptureExtension.class)
class AdminBootstrapTest {

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);

    private AdminBootstrap bootstrap(String senha) {
        return new AdminBootstrap(usuarios, NoOpPasswordEncoder.getInstance(), "admin", senha);
    }

    @Test
    void senhaQueFicouNoAmbienteDepoisDaPrimeiraSubidaGeraAviso(CapturedOutput saida) {
        when(usuarios.count()).thenReturn(3L);
        bootstrap("Senha-Inicial-123").run(null);
        assertThat(saida.getOut()).contains("ADMIN_PASSWORD").contains("apague");
        assertThat(saida.getOut()).doesNotContain("Senha-Inicial-123");
        verify(usuarios, never()).save(any());
    }

    @Test
    void semSenhaNoAmbienteNaoAvisa(CapturedOutput saida) {
        when(usuarios.count()).thenReturn(3L);
        bootstrap("").run(null);
        assertThat(saida.getOut()).doesNotContain("ADMIN_PASSWORD");
    }
}
