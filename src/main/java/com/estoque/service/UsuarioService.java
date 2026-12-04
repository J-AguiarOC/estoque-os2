package com.estoque.service;

import com.estoque.dto.MeResponse;
import com.estoque.dto.UsuarioAtualizacaoRequest;
import com.estoque.dto.UsuarioRequest;
import com.estoque.dto.UsuarioResponse;
import com.estoque.exception.BusinessException;
import com.estoque.exception.CampoInvalidoException;
import com.estoque.exception.ConflictException;
import com.estoque.exception.NotFoundException;
import com.estoque.model.AcaoAuditada;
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

    private static final String ENTIDADE = "USUARIO";

    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final AuditoriaService auditoria;

    public UsuarioService(UsuarioRepository usuarios, PasswordEncoder encoder, AuditoriaService auditoria) {
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.auditoria = auditoria;
    }

    @Transactional
    public UsuarioResponse criar(UsuarioRequest req) {
        String login = normalizarLogin(req.login());
        if (usuarios.existsByLogin(login)) {
            throw new ConflictException("Já existe um usuário com o login " + login);
        }
        exigirSenhaForte(req.senha(), login);
        Usuario u = usuarios.save(new Usuario(login, req.nome().trim(), encoder.encode(req.senha()), req.perfil()));
        auditoria.registrar(AcaoAuditada.CRIACAO_USUARIO, ENTIDADE, u.getId(), "perfil", null, u.getPerfil(),
                "Login " + u.getLogin());
        return UsuarioResponse.from(u);
    }

    /**
     * Nome e perfil. Tirar o perfil ADMIN do último administrador ativo, ou de si mesmo, é recusado (422):
     * o sistema não pode ficar sem ADMIN, e quem está logado não se tranca fora no meio da sessão.
     */
    @Transactional
    public UsuarioResponse atualizar(Long id, UsuarioAtualizacaoRequest req) {
        List<Usuario> adminsAtivos = usuarios.travarAtivos(Perfil.ADMIN);
        Usuario u = obter(id);
        String nome = req.nome().trim();
        Perfil perfil = req.perfil();
        boolean saiDeAdmin = u.getPerfil() == Perfil.ADMIN && perfil != Perfil.ADMIN;
        if (saiDeAdmin && ehOProprio(u)) {
            throw new BusinessException("Você não pode tirar o perfil ADMIN de si mesmo");
        }
        if (saiDeAdmin && u.isAtivo() && adminsAtivos.size() <= 1) {
            throw new BusinessException("Não é possível tirar o perfil do último administrador ativo");
        }
        String detalhe = "Login " + u.getLogin();
        if (!nome.equals(u.getNome())) {
            auditoria.registrar(AcaoAuditada.ALTERACAO_USUARIO, ENTIDADE, id, "nome", u.getNome(), nome, detalhe);
        }
        if (perfil != u.getPerfil()) {
            auditoria.registrar(AcaoAuditada.ALTERACAO_USUARIO, ENTIDADE, id, "perfil", u.getPerfil(), perfil, detalhe);
        }
        u.alterar(nome, perfil);
        return UsuarioResponse.from(u);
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

    /** Os ADMINs ativos são travados antes de contar (AUDITORIA #17). Ninguém se desativa. */
    @Transactional
    public UsuarioResponse definirAtivo(Long id, boolean ativo) {
        List<Usuario> adminsAtivos = usuarios.travarAtivos(Perfil.ADMIN);
        Usuario u = obter(id);
        if (ativo == u.isAtivo()) {
            return UsuarioResponse.from(u);
        }
        if (!ativo && ehOProprio(u)) {
            throw new BusinessException("Você não pode desativar o seu próprio usuário");
        }
        if (!ativo && u.getPerfil() == Perfil.ADMIN && adminsAtivos.size() <= 1) {
            throw new BusinessException("Não é possível desativar o último administrador ativo");
        }
        auditoria.registrar(AcaoAuditada.STATUS_USUARIO, ENTIDADE, id, "ativo", u.isAtivo(), ativo,
                "Login " + u.getLogin());
        u.definirAtivo(ativo);
        return UsuarioResponse.from(u);
    }

    @Transactional
    public void redefinirSenha(Long id, String senha) {
        Usuario u = obter(id);
        exigirSenhaForte(senha, u.getLogin());
        u.definirSenhaHash(encoder.encode(senha));
        auditoria.registrar(AcaoAuditada.REDEFINICAO_SENHA, ENTIDADE, id, "senha", null, null,
                "Login " + u.getLogin());
    }

    private static boolean ehOProprio(Usuario u) {
        return u.getLogin().equals(UsuarioLogado.login());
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

    /** Trava a linha (ver {@link UsuarioRepository#findByIdForUpdate}); depois dos ADMINs, quando eles são travados. */
    private Usuario obter(Long id) {
        return usuarios.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Usuário %d não encontrado".formatted(id)));
    }
}
