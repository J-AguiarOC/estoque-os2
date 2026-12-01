package com.estoque.security;

import com.estoque.model.Usuario;
import com.estoque.repository.UsuarioRepository;
import com.estoque.service.UsuarioService;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class UsuarioDetailsService implements UserDetailsService {

    private final UsuarioRepository usuarios;

    public UsuarioDetailsService(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    @Override
    public UserDetails loadUserByUsername(String login) {
        Usuario u = usuarios.findByLogin(UsuarioService.normalizarLogin(login))
                .orElseThrow(() -> new UsernameNotFoundException("Usuário ou senha inválidos"));
        return User.withUsername(u.getLogin())
                .password(u.getSenhaHash())
                .roles(u.getPerfil().name())
                .disabled(!u.isAtivo())
                .build();
    }
}
