package com.estoque.web;

import com.estoque.dto.MeResponse;
import com.estoque.service.UsuarioService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Qualquer usuário logado (cai no anyRequest().authenticated() do SecurityConfig). */
@RestController
@RequestMapping("/api/me")
@Tag(name = "Usuário logado")
public class MeController {

    private final UsuarioService usuarios;

    public MeController(UsuarioService usuarios) {
        this.usuarios = usuarios;
    }

    @GetMapping
    public MeResponse me() {
        return usuarios.logado();
    }
}
