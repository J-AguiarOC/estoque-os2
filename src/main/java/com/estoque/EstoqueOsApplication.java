package com.estoque;

import com.estoque.config.FusoHorario;
import com.estoque.config.PerfilObrigatorio;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.data.web.config.EnableSpringDataWebSupport.PageSerializationMode;

@SpringBootApplication
// Páginas viram um JSON estável: { content: [...], page: { size, number, totalElements, totalPages } }
@EnableSpringDataWebSupport(pageSerializationMode = PageSerializationMode.VIA_DTO)
public class EstoqueOsApplication {

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(EstoqueOsApplication.class);
        app.addListeners(new PerfilObrigatorio(), new FusoHorario());
        app.run(args);
    }
}
