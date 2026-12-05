package com.estoque.service;

import com.estoque.dto.ClienteRequest;
import com.estoque.dto.ClienteResponse;
import com.estoque.exception.BusinessException;
import com.estoque.exception.CampoInvalidoException;
import com.estoque.exception.ConflictException;
import com.estoque.exception.NotFoundException;
import com.estoque.model.AcaoAuditada;
import com.estoque.model.Cliente;
import com.estoque.model.Documento;
import com.estoque.model.Perfil;
import com.estoque.repository.ClienteRepository;
import com.estoque.security.UsuarioLogado;
import com.estoque.util.Like;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * Cadastro de clientes. Quem pode o quê fica no SecurityConfig (rota e método): buscar e cadastrar
 * ADMIN, VENDAS e CAIXA; alterar ADMIN e VENDAS; inativar e reativar só ADMIN; ESTOQUE nada.
 * <p>
 * LGPD no balcão (auditoria #41): fora o ADMIN, ninguém vê o CPF/CNPJ inteiro, lista a base sem um termo
 * de busca, acha cliente pelo começo do documento nem troca ou apaga um documento já cadastrado.
 * Alteração, inativação e reativação vão para a auditoria (entidade {@value #ENTIDADE}), com o documento
 * mascarado.
 */
@Service
public class ClienteService {

    /** Mínimo do termo de busca e tamanho máximo da página para quem não é ADMIN. */
    static final int BUSCA_MINIMA = 3;
    static final int PAGINA_MAXIMA = 50;

    static final String ENTIDADE = "CLIENTE";

    private final ClienteRepository clientes;
    private final AuditoriaService auditoria;

    public ClienteService(ClienteRepository clientes, AuditoriaService auditoria) {
        this.clientes = clientes;
        this.auditoria = auditoria;
    }

    /** Documento já cadastrado: 409. Dois cadastros ao mesmo tempo param no UNIQUE, com a mesma mensagem (#19). */
    @Transactional
    public ClienteResponse criar(ClienteRequest req) {
        String documento = Documento.normalizar(req.documento());
        conferirDocumentoLivre(documento, null);
        return ClienteResponse.from(clientes.save(new Cliente(req.nome(), documento, req.telefone(), req.email())), admin());
    }

    /** Cada campo alterado vai para a auditoria (AUDITORIA #57). */
    @Transactional
    public ClienteResponse atualizar(Long id, ClienteRequest req) {
        Cliente c = obter(id);
        String documento = documentoNaAlteracao(c, req.documento());
        conferirDocumentoLivre(documento, id);
        String nome = c.getNome();
        String documentoAntes = c.getDocumento();
        String telefone = c.getTelefone();
        String email = c.getEmail();
        c.atualizar(req.nome(), documento, req.telefone(), req.email());
        auditarSeMudou(c, "nome", nome, c.getNome());
        auditarSeMudou(c, "documento", Documento.mascarar(documentoAntes), Documento.mascarar(c.getDocumento()));
        auditarSeMudou(c, "telefone", telefone, c.getTelefone());
        auditarSeMudou(c, "email", email, c.getEmail());
        return ClienteResponse.from(c, admin());
    }

    private void auditarSeMudou(Cliente c, String campo, String antes, String depois) {
        if (!Objects.equals(antes, depois)) {
            auditoria.registrar(AcaoAuditada.ALTERACAO_CLIENTE, ENTIDADE, c.getId(), campo, antes, depois, null);
        }
    }

    /** O documento de um cliente inativo continua ocupado: a mensagem diz isso e como resolver. */
    private void conferirDocumentoLivre(String documento, Long idAtual) {
        if (documento == null) {
            return;
        }
        clientes.findByDocumento(documento).filter(outro -> !outro.getId().equals(idAtual)).ifPresent(outro -> {
            if (!outro.isAtivo()) {
                throw new ConflictException("Já existe um cliente inativo com este CPF/CNPJ: "
                        + "peça ao ADMIN para reativá-lo em vez de cadastrar de novo");
            }
            throw documentoEmUso();
        });
    }

    @Transactional(readOnly = true)
    public ClienteResponse buscar(Long id) {
        return ClienteResponse.from(obter(id), admin());
    }

    /**
     * Parte do nome ou CPF/CNPJ (com ou sem pontuação). ADMIN: termo opcional e começo do documento.
     * Demais perfis: termo com {@value #BUSCA_MINIMA}+ caracteres (400 em {@code erros.q}), só o documento
     * inteiro e no máximo {@value #PAGINA_MAXIMA} por página.
     */
    @Transactional(readOnly = true)
    public Page<ClienteResponse> listar(String q, boolean incluirInativos, Pageable pageable) {
        String texto = q == null ? "" : q.trim();
        String doc = Documento.semPontuacao(texto);
        boolean admin = admin();
        if (!admin) {
            if (texto.length() < BUSCA_MINIMA) {
                throw new CampoInvalidoException("q",
                        "Digite ao menos %d letras do nome ou o CPF/CNPJ completo".formatted(BUSCA_MINIMA));
            }
            if (pageable.isPaged() && pageable.getPageSize() > PAGINA_MAXIMA) {
                pageable = PageRequest.of(pageable.getPageNumber(), PAGINA_MAXIMA, pageable.getSort());
            }
        }
        return clientes.buscar(Like.literal(texto), Like.literal(doc), !admin, incluirInativos, pageable)
                .map(c -> ClienteResponse.from(c, admin));
    }

    @Transactional
    public void inativar(Long id) {
        Cliente c = obter(id);
        if (c.isAtivo()) {
            c.inativar();
            auditoria.registrar(AcaoAuditada.STATUS_CLIENTE, ENTIDADE, id, "ativo", true, false, null);
        }
    }

    @Transactional
    public ClienteResponse reativar(Long id) {
        Cliente c = obter(id);
        if (!c.isAtivo()) {
            c.reativar();
            auditoria.registrar(AcaoAuditada.STATUS_CLIENTE, ENTIDADE, id, "ativo", false, true, null);
        }
        return ClienteResponse.from(c, admin());
    }

    /**
     * O documento que fica depois do PUT. Quem não é ADMIN recebe o documento mascarado: se o cliente já tem
     * um, o formulário devolve a máscara (ou nada, ou o mesmo documento) e ele fica como está; outro valor é
     * 422. Sem documento
     * cadastrado, qualquer perfil que altera pode informar o primeiro.
     */
    private static String documentoNaAlteracao(Cliente c, String informado) {
        if (admin() || c.getDocumento() == null) {
            return Documento.normalizar(informado);
        }
        if (informado == null || informado.isBlank() || Documento.mascarado(informado)
                || c.getDocumento().equals(Documento.normalizar(informado))) {
            return c.getDocumento();
        }
        throw new BusinessException("Só o ADMIN altera o CPF/CNPJ de um cliente.");
    }

    private static boolean admin() {
        return UsuarioLogado.possui(Perfil.ADMIN);
    }

    private Cliente obter(Long id) {
        return clientes.findById(id)
                .orElseThrow(() -> new NotFoundException("Cliente %d não encontrado".formatted(id)));
    }

    private static ConflictException documentoEmUso() {
        return new ConflictException("Já existe um cliente com este CPF/CNPJ");
    }
}
