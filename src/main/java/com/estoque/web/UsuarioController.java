package com.estoque.web;

import com.estoque.dto.UsuarioAtivoRequest;
import com.estoque.dto.UsuarioAtualizacaoRequest;
import com.estoque.dto.UsuarioRequest;
import com.estoque.dto.UsuarioResponse;
import com.estoque.dto.UsuarioSenhaRequest;
import com.estoque.service.UsuarioService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/** Somente ADMIN (regra definida em SecurityConfig). */
@RestController
@RequestMapping("/api/usuarios")
@Tag(name = "Usuários (somente ADMIN)")
public class UsuarioController {

    private final UsuarioService usuarios;

    public UsuarioController(UsuarioService usuarios) {
        this.usuarios = usuarios;
    }

    @PostMapping
    public ResponseEntity<UsuarioResponse> criar(@Valid @RequestBody UsuarioRequest req) {
        UsuarioResponse criado = usuarios.criar(req);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(criado.id()).toUri();
        return ResponseEntity.created(location).body(criado);
    }

    @GetMapping
    public List<UsuarioResponse> listar() {
        return usuarios.listar();
    }

    /** Nome e perfil (o login não muda). */
    @PutMapping("/{id}")
    public UsuarioResponse atualizar(@PathVariable Long id, @Valid @RequestBody UsuarioAtualizacaoRequest req) {
        return usuarios.atualizar(id, req);
    }

    @PatchMapping("/{id}/status")
    public UsuarioResponse definirStatus(@PathVariable Long id, @Valid @RequestBody UsuarioAtivoRequest req) {
        return usuarios.definirAtivo(id, req.ativo());
    }

    @PutMapping("/{id}/senha")
    public ResponseEntity<Void> redefinirSenha(@PathVariable Long id, @Valid @RequestBody UsuarioSenhaRequest req) {
        usuarios.redefinirSenha(id, req.senha());
        return ResponseEntity.noContent().build();
    }
}
