package com.estoque.service;

import com.estoque.dto.VendaRequest;
import com.estoque.dto.VendaResponse;
import com.estoque.dto.VendaResumo;
import com.estoque.model.StatusVenda;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import com.estoque.exception.BusinessException;
import com.estoque.exception.EstoqueInsuficienteException;
import com.estoque.exception.CampoInvalidoException;
import com.estoque.exception.ConflictException;
import com.estoque.exception.NotFoundException;
import com.estoque.model.AcaoAuditada;
import com.estoque.model.Caixa;
import com.estoque.model.Cliente;
import com.estoque.model.FormaPagamento;
import com.estoque.model.ItemVenda;
import com.estoque.model.OrigemMovimentacao;
import com.estoque.model.Perfil;
import com.estoque.model.Produto;
import com.estoque.model.TipoMovimentacao;
import com.estoque.model.Usuario;
import com.estoque.model.Venda;
import com.estoque.repository.CaixaRepository;
import com.estoque.repository.ClienteRepository;
import com.estoque.repository.NumeracaoRepository;
import com.estoque.repository.ProdutoRepository;
import com.estoque.repository.UsuarioRepository;
import com.estoque.repository.VendaRepository;
import com.estoque.security.UsuarioLogado;
import com.estoque.util.Dinheiro;
import com.estoque.util.Formato;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Venda de balcão, tudo ou nada numa transação. Ordem das travas (igual em toda venda, sem deadlock):
 * caixa do operador → produtos em ordem de id → contador de números.
 */
@Service
public class VendaService {

    /** Resultado do POST: {@code nova = false} quando é o reenvio de uma venda já gravada. */
    public record Resultado(VendaResponse venda, boolean nova) {
    }

    private static final String ENTIDADE = "VENDA";
    private static final Pattern CHAVE_VALIDA = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    private final VendaRepository vendas;
    private final CaixaRepository caixas;
    private final ProdutoRepository produtos;
    private final UsuarioRepository usuarios;
    private final NumeracaoRepository numeracao;
    private final EstoqueService estoque;
    private final AuditoriaService auditoria;
    private final LimiteDesconto limites;
    private final ClienteRepository clientes;

    public VendaService(VendaRepository vendas, CaixaRepository caixas, ProdutoRepository produtos,
                        UsuarioRepository usuarios, NumeracaoRepository numeracao, EstoqueService estoque,
                        AuditoriaService auditoria, LimiteDesconto limites, ClienteRepository clientes) {
        this.vendas = vendas;
        this.caixas = caixas;
        this.produtos = produtos;
        this.usuarios = usuarios;
        this.numeracao = numeracao;
        this.estoque = estoque;
        this.auditoria = auditoria;
        this.limites = limites;
        this.clientes = clientes;
    }

    /**
     * 1) chave de idempotência já usada por esta mesma venda → devolve a venda gravada, sem baixar de novo;
     * 2) trava o caixa aberto do operador (vendas do mesmo caixa passam uma de cada vez: o duplo clique
     *    chega aqui em fila e cai no passo 1 na segunda vez);
     * 3) trava os produtos em ordem de id ANTES de lê-los, confere estoque de todos e lista o que falta;
     * 4) preço manual só do ADMIN; desconto acima do limite do perfil só do ADMIN;
     * 5) valores e pagamentos (no domínio, {@link Venda}) e o cliente, se informado (ativo; só lido, sem
     *    trava); 6) número sequencial; 7) grava e baixa o estoque.
     * Qualquer exceção desfaz tudo, inclusive o número.
     */
    @Transactional
    public Resultado finalizar(String chave, VendaRequest req) {
        validarChave(chave);
        validarFormato(req);
        String hash = hash(req);
        Usuario operador = usuarioLogado();

        Optional<Venda> anterior = reenvio(chave, hash, operador);
        if (anterior.isPresent()) {
            return new Resultado(VendaResponse.from(anterior.get()), false);
        }

        Long caixaId = caixas.findIdAbertoDoOperador(operador.getId())
                .orElseThrow(() -> new BusinessException("Abra o caixa antes de vender"));
        Caixa caixa = caixas.findByIdForUpdate(caixaId)
                .orElseThrow(() -> new BusinessException("Abra o caixa antes de vender"));
        anterior = reenvio(chave, hash, operador); // a requisição gêmea pode ter terminado enquanto esperávamos
        if (anterior.isPresent()) {
            return new Resultado(VendaResponse.from(anterior.get()), false);
        }

        Map<Long, Produto> porId = travarProdutos(req);
        conferirEstoque(req, porId);
        List<Venda.NovoItem> itens = resolverItens(req, porId, operador.getPerfil());
        List<Venda.NovoPagamento> pagamentos = req.pagamentos().stream()
                .map(p -> new Venda.NovoPagamento(p.forma(), p.valor())).toList();

        Venda venda = Venda.registrar(caixa, operador, itens, req.desconto(), pagamentos, chave, hash);
        Cliente cliente = clienteDaVenda(req.clienteId());
        if (cliente != null) {
            venda.identificarCliente(cliente.getId(), cliente.getNome());
        }
        Optional<BigDecimal> limite = limites.de(operador.getPerfil());
        if (limite.isPresent() && venda.descontoExcede(limite.get())) {
            throw new BusinessException("Desconto de %s acima do limite de %s do perfil %s: só o ADMIN autoriza"
                    .formatted(Formato.percentual(venda.percentualDesconto()), Formato.percentual(limite.get()),
                            operador.getPerfil()));
        }

        venda.numerar(numeracao.proximo(NumeracaoRepository.VENDA));
        vendas.save(venda);
        for (ItemVenda item : venda.getItens()) {
            estoque.aplicar(item.getProduto(), TipoMovimentacao.SAIDA, item.getQuantidade(), item.getPrecoUnitario(),
                    OrigemMovimentacao.VENDA, venda.getId(), "Venda #" + venda.getNumero());
        }
        auditar(venda);
        vendas.flush();
        return new Resultado(VendaResponse.from(venda), true);
    }

    /** Opcional; inexistente 404, inativo 422. */
    private Cliente clienteDaVenda(Long clienteId) {
        if (clienteId == null) {
            return null;
        }
        Cliente c = clientes.findById(clienteId)
                .orElseThrow(() -> new NotFoundException("Cliente %d não encontrado".formatted(clienteId)));
        if (!c.isAtivo()) {
            throw new BusinessException("Cliente %s está inativo".formatted(c.getNome()));
        }
        return c;
    }

    /** O dono da venda, o ADMIN e o VENDAS consultam; o CAIXA vê só as próprias (as alheias dão 404). */
    @Transactional(readOnly = true)
    public VendaResponse buscar(Long id) {
        Venda venda = vendas.findDetalheById(id)
                .filter(v -> v.getOperador().getLogin().equals(UsuarioLogado.login())
                        || UsuarioLogado.possui(Perfil.ADMIN) || UsuarioLogado.possui(Perfil.VENDAS))
                .orElseThrow(() -> new NotFoundException("Venda %d não encontrada".formatted(id)));
        return VendaResponse.from(venda);
    }

    /** Filtros do histórico de vendas; todos opcionais. {@code de} e {@code ate} são dias inteiros. */
    public record Filtro(LocalDate de, LocalDate ate, StatusVenda status, Long numero, Long caixaId,
                         String operador, Long clienteId) {
    }

    private static final LocalDateTime SEM_INICIO = LocalDateTime.of(1970, 1, 1, 0, 0);
    private static final LocalDateTime SEM_FIM = LocalDateTime.of(9999, 1, 1, 0, 0);

    /**
     * Histórico, mais recentes primeiro. ADMIN e VENDAS veem todas (filtro opcional por operador); os
     * demais, só as próprias, qualquer que seja o operador pedido.
     */
    @Transactional(readOnly = true)
    public Page<VendaResumo> listar(Filtro f, Pageable pageable) {
        if (f.de() != null && f.ate() != null && f.de().isAfter(f.ate())) {
            throw new CampoInvalidoException("de", "A data inicial deve ser anterior ou igual à final");
        }
        boolean veTodas = UsuarioLogado.possui(Perfil.ADMIN) || UsuarioLogado.possui(Perfil.VENDAS);
        String operador = veTodas ? vazioParaNulo(f.operador()) : UsuarioLogado.login();
        LocalDateTime inicio = f.de() == null ? SEM_INICIO : f.de().atStartOfDay();
        LocalDateTime fim = f.ate() == null ? SEM_FIM : f.ate().plusDays(1).atStartOfDay();
        return vendas.buscar(inicio, fim, f.status(), f.numero(), f.caixaId(), operador, f.clienteId(), pageable)
                .map(VendaResumo::from);
    }

    private static String vazioParaNulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }

    /**
     * Mesma chave e mesmo conteúdo, do mesmo operador: é reenvio. Qualquer outra coisa com a chave usada
     * é erro do cliente (409), para não engolir em silêncio uma venda diferente.
     */
    private Optional<Venda> reenvio(String chave, String hash, Usuario operador) {
        Optional<Venda> existente = vendas.findByChaveIdempotencia(chave);
        existente.ifPresent(v -> {
            if (!v.getOperador().getId().equals(operador.getId())) {
                throw new ConflictException("Chave de idempotência já usada em outra venda");
            }
            if (!v.getHashRequisicao().equals(hash)) {
                throw new ConflictException("Chave de idempotência já usada na venda #%d com outro conteúdo. "
                        .formatted(v.getNumero()) + "Gere uma nova chave para uma nova venda.");
            }
        });
        return existente;
    }

    /** Uma consulta, travando em ordem de id (o mesmo que a OS e as outras vendas fazem). */
    private Map<Long, Produto> travarProdutos(VendaRequest req) {
        Set<Long> ids = req.itens().stream().map(VendaRequest.Item::produtoId).collect(Collectors.toSet());
        Map<Long, Produto> porId = produtos.findAllByIdForUpdate(ids).stream()
                .collect(Collectors.toMap(Produto::getId, Function.identity()));
        for (Long id : ids) {
            if (!porId.containsKey(id)) {
                throw new NotFoundException("Produto %d não encontrado".formatted(id));
            }
        }
        return porId;
    }

    private static void conferirEstoque(VendaRequest req, Map<Long, Produto> porId) {
        List<EstoqueInsuficienteException.Falta> faltas = new ArrayList<>();
        for (VendaRequest.Item i : req.itens()) {
            Produto p = porId.get(i.produtoId());
            if (!p.isAtivo()) {
                throw new BusinessException("Produto %s está inativo".formatted(p.getSku()));
            }
            BigDecimal q = p.validarQuantidade(i.quantidade());
            if (q.compareTo(p.getQuantidadeEstoque()) > 0) {
                faltas.add(EstoqueInsuficienteException.Falta.de(p, q));
            }
        }
        if (!faltas.isEmpty()) {
            throw new EstoqueInsuficienteException("Estoque insuficiente: ", faltas);
        }
    }

    private static List<Venda.NovoItem> resolverItens(VendaRequest req, Map<Long, Produto> porId, Perfil perfil) {
        List<Venda.NovoItem> itens = new ArrayList<>(req.itens().size());
        for (VendaRequest.Item i : req.itens()) {
            Produto p = porId.get(i.produtoId());
            boolean precoManual = i.precoUnitario() != null
                    && Dinheiro.de(i.precoUnitario()).compareTo(p.getPrecoVenda()) != 0;
            if (precoManual && perfil != Perfil.ADMIN) {
                throw new BusinessException("Só o ADMIN altera o preço de venda (produto %s)".formatted(p.getSku()));
            }
            itens.add(new Venda.NovoItem(p, i.quantidade(), i.precoUnitario(), i.desconto()));
        }
        return itens;
    }

    /** Preço manual e desconto acima do limite geral (o que só o ADMIN pode dar) ficam na auditoria. */
    private void auditar(Venda venda) {
        for (ItemVenda item : venda.getItens()) {
            if (item.precoAlterado()) {
                auditoria.registrar(AcaoAuditada.PRECO_MANUAL_VENDA, ENTIDADE, venda.getId(), "precoUnitario",
                        item.getPrecoTabela(), item.getPrecoUnitario(),
                        "Venda #%d - produto %s".formatted(venda.getNumero(), item.getSku()));
            }
        }
        BigDecimal limiteGeral = limites.maiorLimite();
        if (venda.descontoExcede(limiteGeral)) {
            auditoria.registrar(AcaoAuditada.DESCONTO_ACIMA_LIMITE, ENTIDADE, venda.getId(), "desconto",
                    limiteGeral.toPlainString() + "%", venda.percentualDesconto().toPlainString() + "%",
                    "Venda #%d - desconto %s sobre %s".formatted(venda.getNumero(),
                            Formato.reais(venda.getDescontoTotal()), Formato.reais(venda.getSubtotal())));
        }
    }

    /** Formato do pedido que não depende do banco: sai como 400 por campo. */
    private static void validarFormato(VendaRequest req) {
        Set<Long> vistos = new LinkedHashSet<>();
        for (VendaRequest.Item i : req.itens()) {
            if (!vistos.add(i.produtoId())) {
                throw new CampoInvalidoException("itens",
                        "Produto %d repetido na venda: informe a quantidade total num único item".formatted(i.produtoId()));
            }
        }
        long emDinheiro = req.pagamentos().stream().filter(p -> p.forma() == FormaPagamento.DINHEIRO).count();
        if (emDinheiro > 1) {
            throw new CampoInvalidoException("pagamentos", "Informe o dinheiro recebido em um único pagamento");
        }
    }

    private static void validarChave(String chave) {
        if (chave == null || !CHAVE_VALIDA.matcher(chave).matches()) {
            throw new CampoInvalidoException("Idempotency-Key",
                    "Envie no cabeçalho Idempotency-Key uma chave de 8 a 64 caracteres (letras, números, - ou _), "
                            + "a mesma em cada reenvio da mesma venda");
        }
    }

    /**
     * SHA-256 do pedido normalizado (2.50 e 2.5 dão o mesmo hash; desconto ausente = 0). O cliente só entra
     * quando informado: o hash das vendas sem cliente é o mesmo de antes dele existir.
     */
    static String hash(VendaRequest req) {
        StringBuilder sb = new StringBuilder();
        for (VendaRequest.Item i : req.itens()) {
            sb.append("I|").append(i.produtoId()).append('|').append(numero(i.quantidade()))
                    .append('|').append(i.precoUnitario() == null ? "tabela" : numero(i.precoUnitario()))
                    .append('|').append(numeroOuZero(i.desconto())).append(';');
        }
        sb.append("D|").append(numeroOuZero(req.desconto())).append(';');
        for (VendaRequest.Pagamento p : req.pagamentos()) {
            sb.append("P|").append(p.forma()).append('|').append(numero(p.valor())).append(';');
        }
        if (req.clienteId() != null) {
            sb.append("C|").append(req.clienteId()).append(';');
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String numero(BigDecimal valor) {
        return valor.stripTrailingZeros().toPlainString();
    }

    private static String numeroOuZero(BigDecimal valor) {
        return valor == null ? "0" : numero(valor);
    }

    private Usuario usuarioLogado() {
        String login = UsuarioLogado.login();
        return usuarios.findByLogin(login)
                .orElseThrow(() -> new NotFoundException("Usuário %s não encontrado".formatted(login)));
    }
}
