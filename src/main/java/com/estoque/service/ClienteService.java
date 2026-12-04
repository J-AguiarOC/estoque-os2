package com.estoque.service;

import com.estoque.dto.ClienteRequest;
import com.estoque.dto.ClienteResponse;
import com.estoque.exception.BusinessException;
import com.estoque.exception.CampoInvalidoException;
import com.estoque.exception.ConflictException;
import com.estoque.exception.NotFoundException;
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

/**
 * Cadastro de clientes. Quem pode o quê fica no SecurityConfig (rota e método): buscar e cadastrar
 * ADMIN, VENDAS e CAIXA; alterar ADMIN e VENDAS; inativar e reativar só ADMIN; ESTOQUE nada.
 * <p>
 * LGPD no balcão (auditoria #41): fora o ADMIN, ninguém vê o CPF/CNPJ inteiro, lista a base sem um termo
 * de busca, acha cliente pelo começo do documento nem troca ou apaga um documento já cadastrado.
 */
@Service
public class ClienteService {

    /** Mínimo do termo de busca e tamanho máximo da página para quem não é ADMIN. */
    static final int BUSCA_MINIMA = 3;
    static final int PAGINA_MAXIMA = 50;

    private final ClienteRepository clientes;

    public ClienteService(ClienteRepository clientes) {
        this.clientes = clientes;
    }

    @Transactional
    public ClienteResponse criar(ClienteRequest req) {
        String documento = Documento.normalizar(req.documento());
        if (documento != null && clientes.existsByDocumento(documento)) {
            throw documentoEmUso();
        }
        return ClienteResponse.from(clientes.save(new Cliente(req.nome(), documento, req.telefone(), req.email())), admin());
    }

    @Transactional
    public ClienteResponse atualizar(Long id, ClienteRequest req) {
        Cliente c = obter(id);
        String documento = documentoNaAlteracao(c, req.documento());
        if (documento != null && clientes.existsByDocumentoAndIdNot(documento, id)) {
            throw documentoEmUso();
        }
        c.atualizar(req.nome(), documento, req.telefone(), req.email());
        return ClienteResponse.from(c, admin());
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
        return clientes.buscar(Like.literal(texto), doc, !admin, incluirInativos, pageable)
                .map(c -> ClienteResponse.from(c, admin));
    }

    @Transactional
    public void inativar(Long id) {
        obter(id).inativar();
    }

    @Transactional
    public ClienteResponse reativar(Long id) {
        Cliente c = obter(id);
        c.reativar();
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
