package com.estoque.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Configuração que precisa valer em produção (auditoria #10 e #26), conferida sem subir o Spring. */
class ConfiguracaoProducaoTest {

    private static List<PropertySource<?>> documentos() throws IOException {
        return new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"));
    }

    private static PropertySource<?> documentoDoPerfil(String perfil) throws IOException {
        return documentos().stream()
                .filter(d -> perfil.equals(d.getProperty("spring.config.activate.on-profile")))
                .findFirst().orElseThrow(() -> new AssertionError("Sem documento do perfil " + perfil));
    }

    @Test
    void naoHaPerfilPadrao() throws IOException {
        assertThat(documentos()).allSatisfy(d -> assertThat(d.getProperty("spring.profiles.default")).isNull());
    }

    @Test
    void swaggerDesligadoEmProducao() throws IOException {
        PropertySource<?> prod = documentoDoPerfil("prod");
        assertThat(String.valueOf(prod.getProperty("springdoc.api-docs.enabled"))).isEqualTo("false");
        assertThat(String.valueOf(prod.getProperty("springdoc.swagger-ui.enabled"))).isEqualTo("false");
    }

    @Test
    void semPerfilAtivoFalhaComMensagemClara() {
        assertThatThrownBy(() -> PerfilObrigatorio.exigir(new String[0]))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SPRING_PROFILES_ACTIVE");
        assertThatCode(() -> PerfilObrigatorio.exigir(new String[] {"prod"})).doesNotThrowAnyException();
    }

    @Test
    void perfilDigitadoErradoTambemFalha() {
        // "producao" não ativa nem o dev nem o prod: sem datasource, o Spring subiria um H2 em memória
        for (String[] perfis : new String[][] {{"producao"}, {"Prod"}, {"dev", "prod"}}) {
            assertThatThrownBy(() -> PerfilObrigatorio.exigir(perfis))
                    .as(String.join(",", perfis))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("dev ou prod");
        }
        assertThatCode(() -> PerfilObrigatorio.exigir(new String[] {"dev"})).doesNotThrowAnyException();
        assertThatCode(() -> PerfilObrigatorio.exigir(new String[] {"prod", "extra"})).doesNotThrowAnyException();
    }
}
