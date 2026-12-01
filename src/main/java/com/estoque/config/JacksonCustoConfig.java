package com.estoque.config;

import com.estoque.dto.Custo;
import com.estoque.security.VisibilidadeCusto;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.SerializationConfig;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.BeanPropertyWriter;
import com.fasterxml.jackson.databind.ser.BeanSerializerModifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Esconde do JSON os campos {@link Custo} de quem não pode ver custo.
 * O Spring Boot registra beans {@link Module} no ObjectMapper da aplicação.
 */
@Configuration
public class JacksonCustoConfig {

    @Bean
    public Module custoRestritoModule() {
        SimpleModule module = new SimpleModule("CustoRestrito");
        module.setSerializerModifier(new BeanSerializerModifier() {
            @Override
            public List<BeanPropertyWriter> changeProperties(SerializationConfig config, BeanDescription bean,
                                                             List<BeanPropertyWriter> props) {
                props.replaceAll(w -> w.getAnnotation(Custo.class) != null ? new CustoWriter(w) : w);
                return props;
            }
        });
        return module;
    }

    static final class CustoWriter extends BeanPropertyWriter {

        CustoWriter(BeanPropertyWriter base) {
            super(base);
        }

        @Override
        public void serializeAsField(Object bean, JsonGenerator gen, SerializerProvider prov) throws Exception {
            if (VisibilidadeCusto.podeVer()) {
                super.serializeAsField(bean, gen, prov);
            }
        }

        @Override
        public void serializeAsElement(Object bean, JsonGenerator gen, SerializerProvider prov) throws Exception {
            if (VisibilidadeCusto.podeVer()) {
                super.serializeAsElement(bean, gen, prov);
            } else {
                serializeAsPlaceholder(bean, gen, prov);
            }
        }
    }
}
