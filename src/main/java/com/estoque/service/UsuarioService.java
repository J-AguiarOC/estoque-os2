package com.estoque.service;

import com.estoque.dto.MeResponse;
import com.estoque.dto.UsuarioRequest;
import com.estoque.dto.UsuarioResponse;
import com.estoque.exception.BusinessException;
import com.estoque.exception.CampoInvalidoException;
import com.estoque.exception.ConflictException;
import com.estoque.exception.NotFoundException;
import com.estoque.model.Perfil;
import com.estoque.model.Usuario;
import com.estoque.repository.UsuarioRepository;
import com.estoque.security.PoliticaSenha;
import com.estoque.security.UsuarioLogado;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;

    public UsuarioService(UsuarioRepository usuarios, PasswordEncoder encoder) {
        this.usuarios = usuarios;
        this.encoder = encoder;
    }

    @Transactional
    public UsuarioResponse criar(UsuarioRequest req) {
        String login = normalizarLogin(req.login());
        if (usuarios.existsByLogin(login)) {
            throw new ConflictException("Já existe um usuário com o login " + login);
        }
        exigirSenhaForte(req.senha(), login);
        Usuario u = new Usuario(login, req.nome().trim(), encoder.encode(req.senha()), req.perfil());
        return UsuarioResponse.from(usuarios.save(u));
    }

    @Transactional(readOnly = true)
    public List<UsuarioResponse> listar() {
        return usuarios.findAll(Sort.by("login")).stream().map(UsuarioResponse::from).toList();
    }

    /** O usuário da requisição; já autenticado, então existe e está ativo. */
    @Transactional(readOnly = true)
    public MeResponse logado() {
        String login = UsuarioLogado.login();
        return usuarios.findByLogin(login).map(MeResponse::from)
                .orElseThrow(() -> new NotFoundException("Usuário não encontrado: " + login));
    }

    @Transactional
    public UsuarioResponse definirAtivo(Long id, boolean ativo) {
        Usuario u = obter(id);
        boolean desativandoUltimoAdmin = !ativo && u.isAtivo() && u.getPerfil() == Perfil.ADMIN
                && usuarios.countByPerfilAndAtivoTrue(Perfil.ADMIN) <= 1;
        if (desativandoUltimoAdmin) {
            throw new BusinessException("Não é possível desativar o último administrador ativo");
        }
        u.definirAtivo(ativo);
        return UsuarioResponse.from(u);
    }

    @Transactional
    public void redefinirSenha(Long id, String senha) {
        Usuario u = obter(id);
        exigirSenhaForte(senha, u.getLogin());
        u.definirSenhaHash(encoder.encode(senha));
    }

    /** O formato já foi validado no DTO (@SenhaForte); aqui entra a regra que depende do login. */
    private static void exigirSenhaForte(String senha, String login) {
        List<String> erros = PoliticaSenha.violacoes(senha, login);
        if (!erros.isEmpty()) {
            throw new CampoInvalidoException("senha", PoliticaSenha.mensagem(erros));
        }
    }

    public static String normalizarLogin(String login) {
        return login.trim().toLowerCase(Locale.ROOT);
    }

    private Usuario obter(Long id) {
        return usuarios.findById(id)
                .orElseThrow(() -> new NotFoundException("Usuário %d não encontrado".formatted(id)));
    }
}
