package com.estoque.service;

import com.estoque.dto.AbrirCaixaRequest;
import com.estoque.dto.CaixaResponse;
import com.estoque.dto.CaixaResumo;
import com.estoque.dto.FecharCaixaRequest;
import com.estoque.dto.MovimentoCaixaRequest;
import com.estoque.exception.CampoInvalidoException;
import com.estoque.exception.ConflictException;
import com.estoque.exception.NotFoundException;
import com.estoque.model.Caixa;
import com.estoque.model.FormaPagamento;
import com.estoque.model.Perfil;
import com.estoque.model.StatusCaixa;
import com.estoque.model.Usuario;
import com.estoque.repository.CaixaRepository;
import com.estoque.repository.TotalPorForma;
import com.estoque.repository.UsuarioRepository;
import com.estoque.repository.VendaRepository;
import com.estoque.security.UsuarioLogado;
import com.estoque.util.Dinheiro;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

/**
 * Caixa do PDV. Quem pode o quê (a rota já barra o ESTOQUE no SecurityConfig):
 * <ul>
 *   <li>abrir: sempre o próprio caixa de quem está logado;</li>
 *   <li>sangria, suprimento e fechar: o dono do caixa ou o ADMIN (operador que saiu sem fechar);</li>
 *   <li>consultar: o dono, o ADMIN e o VENDAS; o CAIXA vê só os próprios.</li>
 * </ul>
 * Caixa de outro operador que o usuário não pode ver responde 404, para não revelar que existe.
 */
@Service
public class CaixaService {

    private final CaixaRepository caixas;
    private final UsuarioRepository usuarios;
    private final VendaRepository vendas;

    public CaixaService(CaixaRepository caixas, UsuarioRepository usuarios, VendaRepository vendas) {
        this.caixas = caixas;
        this.usuarios = usuarios;
        this.vendas = vendas;
    }

    /**
     * Um caixa aberto por operador. A consulta prévia dá a mensagem clara; o UNIQUE em
     * operador_aberto_id barra a corrida entre duas aberturas simultâneas.
     */
    @Transactional
    public CaixaResponse abrir(AbrirCaixaRequest req) {
        Usuario operador = usuarioLogado();
        caixas.findIdAbertoDoOperador(operador.getId()).ifPresent(id -> {
            throw jaAberto(id);
        });
        try {
            return CaixaResponse.from(caixas.saveAndFlush(Caixa.abrir(operador, req.fundoTroco())));
        } catch (DataIntegrityViolationException corrida) {
            throw jaAberto(null);
        }
    }

    @Transactional
    public CaixaResponse suprimento(Long id, MovimentoCaixaRequest req) {
        Caixa caixa = travarParaOperar(id);
        caixa.suprimento(req.valor(), req.motivo(), UsuarioLogado.login());
        return responder(caixa);
    }

    @Transactional
    public CaixaResponse sangria(Long id, MovimentoCaixaRequest req) {
        Caixa caixa = travarParaOperar(id);
        caixa.sangria(req.valor(), req.motivo(), UsuarioLogado.login(),
                recebidoPorForma(caixa.getId()).getOrDefault(FormaPagamento.DINHEIRO, Dinheiro.ZERO));
        return responder(caixa);
    }

    @Transactional
    public CaixaResponse fechar(Long id, FecharCaixaRequest req) {
        Map<FormaPagamento, BigDecimal> contado = new EnumMap<>(FormaPagamento.class);
        for (FecharCaixaRequest.Contagem c : req.contagens()) {
            if (contado.put(c.forma(), c.valorContado()) != null) {
                throw new CampoInvalidoException("contagens", "Forma de pagamento repetida: " + c.forma());
            }
        }
        Caixa caixa = travarParaOperar(id);
        caixa.fechar(contado, recebidoPorForma(caixa.getId()), UsuarioLogado.login(), req.observacao());
        return responder(caixa);
    }

    @Transactional(readOnly = true)
    public CaixaResponse buscar(Long id) {
        return CaixaResponse.from(consultavel(id));
    }

    /** O caixa, se quem está logado pode consultá-lo; senão 404. Use dentro de uma transação. */
    Caixa consultavel(Long id) {
        return caixas.findDetalheById(id).filter(this::podeConsultar).orElseThrow(() -> naoEncontrado(id));
    }

    /** O caixa aberto de quem está logado (a tela de venda começa por aqui). */
    @Transactional(readOnly = true)
    public CaixaResponse atual() {
        Long id = caixas.findIdAbertoDoOperador(usuarioLogado().getId())
                .orElseThrow(() -> new NotFoundException("Você não tem caixa aberto"));
        return buscar(id);
    }

    /** ADMIN e VENDAS veem todos (filtro opcional por operador); os demais, só os próprios. */
    @Transactional(readOnly = true)
    public Page<CaixaResumo> listar(StatusCaixa status, String operador, Pageable pageable) {
        String filtro = veTodos() ? operador : UsuarioLogado.login();
        return caixas.buscar(status, filtro, pageable).map(CaixaResumo::from);
    }

    /**
     * Recebido neste caixa por forma de pagamento: vendas (dinheiro já líquido de troco) menos os
     * reembolsos de cancelamentos e devoluções que saíram dele. É o que o fechamento compara com o contado.
     * Chame com o caixa travado: assim nenhuma venda ou devolução entra no meio da conta.
     */
    public Map<FormaPagamento, BigDecimal> recebidoPorForma(Long caixaId) {
        Map<FormaPagamento, BigDecimal> totais = new EnumMap<>(FormaPagamento.class);
        for (TotalPorForma t : vendas.totaisPorForma(caixaId)) {
            totais.merge(t.forma(), t.total(), BigDecimal::add);
        }
        for (TotalPorForma t : vendas.reembolsosPorForma(caixaId)) {
            totais.merge(t.forma(), t.total().negate(), BigDecimal::add);
        }
        return totais;
    }

    private Caixa travarParaOperar(Long id) {
        return caixas.findByIdForUpdate(id).filter(this::podeOperar).orElseThrow(() -> naoEncontrado(id));
    }

    private boolean podeOperar(Caixa caixa) {
        return ehDono(caixa) || UsuarioLogado.possui(Perfil.ADMIN);
    }

    private boolean podeConsultar(Caixa caixa) {
        return ehDono(caixa) || veTodos();
    }

    private static boolean ehDono(Caixa caixa) {
        return caixa.getOperador().getLogin().equals(UsuarioLogado.login());
    }

    private static boolean veTodos() {
        return UsuarioLogado.possui(Perfil.ADMIN) || UsuarioLogado.possui(Perfil.VENDAS);
    }

    /** Grava antes de montar a resposta, para os movimentos e conferências novos saírem com id. */
    private CaixaResponse responder(Caixa caixa) {
        caixas.flush();
        return CaixaResponse.from(caixa);
    }

    private Usuario usuarioLogado() {
        String login = UsuarioLogado.login();
        return usuarios.findByLogin(login)
                .orElseThrow(() -> new NotFoundException("Usuário %s não encontrado".formatted(login)));
    }

    private static ConflictException jaAberto(Long id) {
        return new ConflictException(id == null
                ? "Você já tem um caixa aberto. Feche-o antes de abrir outro."
                : "Você já tem um caixa aberto (caixa %d). Feche-o antes de abrir outro.".formatted(id));
    }

    private static NotFoundException naoEncontrado(Long id) {
        return new NotFoundException("Caixa %d não encontrado".formatted(id));
    }
}
