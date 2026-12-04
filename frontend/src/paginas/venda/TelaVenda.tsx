import { useCallback, useEffect, useMemo, useReducer, useRef, useState, type KeyboardEvent as KE, type MouseEvent as ME } from 'react';
import { caixaAtual } from '../../api/caixas';
import { ErroApi } from '../../api/cliente';
import { buscarProdutos, produtoPorCodigo } from '../../api/produtos';
import type { Caixa, FaltaEstoque as Falta, Produto, VendaResponse } from '../../api/tipos';
import { comprovanteHtml, finalizarVenda } from '../../api/vendas';
import { useUsuario } from '../../auth/AuthContext';
import { pode } from '../../auth/permissoes';
import { AbrirCaixa } from '../../componentes/AbrirCaixa';
import { imprimirHtml } from '../../componentes/comprovante';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useTeclas } from '../../hooks/useTeclas';
import { formatarDataHora } from '../../util/formato';
import { lerQuantidade, unidadeInteira } from '../../util/quantidade';
import { carrinhoReducer, resumir } from './carrinho';
import { ClienteVenda, EscolherClienteVenda } from './ClienteVenda';
import { lerEntrada } from './entradaCodigo';
import { FaltaEstoque } from './FaltaEstoque';
import { ListaItens } from './ListaItens';
import { localizar } from './localizar';
import { PainelPagamento } from './PainelPagamento';
import { PainelTotais } from './PainelTotais';
import { situacao, type PagamentoTela } from './pagamento';
import { chaveDoPedido, gerarChave, montarPedido } from './pedido';
import { lerRascunho, salvarRascunho } from './rascunho';
import { ResultadosBusca } from './ResultadosBusca';
import { VendaConcluida } from './VendaConcluida';

const FONTES = { porCodigo: produtoPorCodigo, buscar: buscarProdutos };

interface Resultados {
  termo: string;
  produtos: Produto[];
  quantidade: string | null;
  indice: number;
}

/** Tela de venda do balcão (escopo 4.7): teclado e leitor USB; o campo de código fica sempre focado. */
export function TelaVenda() {
  const usuario = useUsuario();
  const [caixa, setCaixa] = useState<Caixa | null | undefined>(undefined); // undefined = carregando
  const [erroCaixa, setErroCaixa] = useState<unknown>(null);

  const [carrinho, despachar] = useReducer(carrinhoReducer, usuario.login, lerRascunho);
  const resumo = useMemo(() => resumir(carrinho), [carrinho]);
  const [codigo, setCodigo] = useState('');
  const [resultados, setResultados] = useState<Resultados | null>(null);
  const [aviso, setAviso] = useState<string | null>(null);
  const [erro, setErro] = useState<unknown>(null);
  const [faltas, setFaltas] = useState<Falta[]>([]);

  const [pagando, setPagando] = useState(false);
  const [pagamentos, setPagamentos] = useState<PagamentoTela[]>([]);
  const [enviando, setEnviando] = useState(false);
  const enviandoRef = useRef(false);
  const [ultima, setUltima] = useState<VendaResponse | null>(null);
  const [imprimindo, setImprimindo] = useState(false);
  const [escolhendoCliente, setEscolhendoCliente] = useState(false);

  const campoCodigo = useRef<HTMLInputElement>(null);
  /** leituras em fila: o leitor pode mandar o próximo código antes de a busca anterior voltar */
  const fila = useRef<Promise<void>>(Promise.resolve());

  const podeAlterarPreco = pode(usuario.perfil, 'alterarPreco');
  const emFalta = useMemo(() => new Set(faltas.map((f) => f.produtoId)), [faltas]);
  const focarCodigo = useCallback(() => campoCodigo.current?.focus(), []);

  const carregarCaixa = useCallback(async () => {
    try {
      setCaixa(await caixaAtual());
      setErroCaixa(null);
    } catch (e) {
      setErroCaixa(e);
    }
  }, []);

  useEffect(() => {
    void carregarCaixa();
  }, [carregarCaixa]);

  useEffect(() => {
    salvarRascunho(usuario.login, carrinho);
  }, [usuario.login, carrinho]);

  // Mudou a venda (itens, quantidades, preços, descontos), o pagamento recomeça: um PIX lançado
  // para o total antigo passaria do novo. Seleção e chave não mudam a lista de itens.
  useEffect(() => {
    setPagamentos([]);
  }, [carrinho.itens, carrinho.descontoVenda]);

  useEffect(() => {
    if (caixa && !pagando) focarCodigo();
  }, [caixa, pagando, focarCodigo]);

  // ---------- incluir itens ----------

  function incluir(produto: Produto, quantidadeTexto: string | null) {
    const quantidade = quantidadeTexto === null ? 1000 : lerQuantidade(quantidadeTexto, produto.unidade);
    if (quantidade === null) {
      const regra = unidadeInteira(produto.unidade) ? 'só aceita quantidade inteira' : 'aceita até 3 casas';
      setAviso(`Quantidade “${quantidadeTexto}” inválida: ${produto.sku} é vendido em ${produto.unidade} e ${regra}.`);
      return;
    }
    despachar({ tipo: 'incluir', produto, quantidade });
    setFaltas([]);
  }

  async function processar(texto: string) {
    const entrada = lerEntrada(texto);
    if (!entrada) return;
    try {
      const r = await localizar(entrada.termo, FONTES);
      if (r.tipo === 'nenhum') setAviso(`Nenhum produto ativo para “${entrada.termo}”.`);
      else if (r.tipo === 'varios') setResultados({ termo: entrada.termo, produtos: r.produtos, quantidade: entrada.quantidade, indice: 0 });
      else incluir(r.produto, entrada.quantidade);
    } catch (e) {
      setErro(e);
    }
  }

  function escolherResultado(indice: number) {
    const r = resultados;
    const produto = r?.produtos[indice];
    setResultados(null);
    if (r && produto) incluir(produto, r.quantidade);
    focarCodigo();
  }

  function aoTeclarCodigo(e: KE<HTMLInputElement>) {
    if (e.key !== 'Enter') return;
    e.preventDefault();
    if (resultados && codigo.trim() === '') {
      escolherResultado(resultados.indice);
      return;
    }
    if (codigo.trim() === '') {
      if (ultima) void imprimir();
      return;
    }
    const texto = codigo;
    setCodigo(''); // o leitor pode mandar o próximo código já
    setAviso(null);
    setErro(null);
    setUltima(null);
    setResultados(null);
    fila.current = fila.current.then(() => processar(texto));
  }

  // ---------- pagamento e finalização ----------

  function abrirPagamento() {
    if (carrinho.itens.length === 0) {
      setAviso('Inclua ao menos um item antes do pagamento.');
      return;
    }
    if (resumo.problemas.length > 0) {
      setAviso(resumo.problemas[0]!);
      return;
    }
    setErro(null);
    setAviso(null);
    setResultados(null);
    setPagando(true);
  }

  async function finalizar() {
    if (enviandoRef.current) return; // duplo Enter/clique: uma requisição só
    if (carrinho.itens.length === 0 || resumo.problemas.length > 0) return;
    if (!situacao(resumo.total, pagamentos).pronto) return;

    const pedido = montarPedido(carrinho, pagamentos);
    const controle = chaveDoPedido(carrinho.chave, pedido, gerarChave);
    despachar({ tipo: 'chave', chave: controle });
    enviandoRef.current = true;
    setEnviando(true);
    setErro(null);
    try {
      const venda = await finalizarVenda(pedido, controle.chave);
      despachar({ tipo: 'limpar' });
      setPagamentos([]);
      setPagando(false);
      setFaltas([]);
      setUltima(venda);
    } catch (e) {
      if (e instanceof ErroApi && e.faltas.length > 0) {
        setFaltas(e.faltas);
        setPagando(false);
      } else {
        setErro(e);
      }
      if (e instanceof ErroApi && e.status === 422) void carregarCaixa(); // o caixa pode ter sido fechado
    } finally {
      enviandoRef.current = false;
      setEnviando(false);
    }
  }

  async function imprimir() {
    if (!ultima || imprimindo) return;
    setImprimindo(true);
    try {
      await imprimirHtml(await comprovanteHtml(ultima.id));
    } catch (e) {
      setErro(e);
    } finally {
      setImprimindo(false);
      focarCodigo();
    }
  }

  function ajustarAoDisponivel() {
    despachar({ tipo: 'ajustarAoDisponivel', faltas });
    setFaltas([]);
    setAviso('Quantidades ajustadas ao estoque disponível. Confira e finalize de novo.');
    focarCodigo();
  }

  // ---------- atalhos ----------

  useTeclas((e) => {
    if (!caixa || escolhendoCliente) return; // o diálogo do cliente cuida das próprias teclas
    const noCodigo = document.activeElement === campoCodigo.current;
    const emOutroCampo = !noCodigo && document.activeElement instanceof HTMLInputElement;

    switch (e.key) {
      case 'F2':
        e.preventDefault();
        if (!pagando) focarCodigo();
        break;
      case 'F3':
        e.preventDefault();
        if (!pagando && carrinho.selecionado >= 0) document.getElementById(`qtd-${carrinho.selecionado}`)?.focus();
        break;
      case 'F8':
        e.preventDefault();
        if (!pagando && carrinho.itens.length > 0) document.getElementById('desconto-venda')?.focus();
        break;
      case 'F9':
        e.preventDefault();
        if (!pagando) setEscolhendoCliente(true);
        break;
      case 'F4':
        e.preventDefault();
        if (pagando) void finalizar();
        else abrirPagamento();
        break;
      case 'Escape':
        e.preventDefault();
        if (resultados) setResultados(null);
        else if (pagando) setPagando(false);
        else if (faltas.length > 0) setFaltas([]);
        else if (ultima) setUltima(null);
        else if (noCodigo && codigo !== '') setCodigo('');
        else if (carrinho.selecionado >= 0) {
          const item = carrinho.itens[carrinho.selecionado]!;
          despachar({ tipo: 'remover', indice: carrinho.selecionado });
          setAviso(`Item ${item.sku} removido. Ctrl+Z desfaz.`);
        }
        if (!pagando) focarCodigo();
        break;
      case 'ArrowUp':
      case 'ArrowDown': {
        if (pagando || emOutroCampo) return;
        e.preventDefault();
        const delta = e.key === 'ArrowUp' ? -1 : 1;
        if (resultados) {
          const indice = Math.min(Math.max(resultados.indice + delta, 0), resultados.produtos.length - 1);
          setResultados({ ...resultados, indice });
        } else {
          despachar({ tipo: 'mover', delta });
        }
        break;
      }
      case 'z':
      case 'Z':
        if (e.ctrlKey && carrinho.removido && !emOutroCampo && !(noCodigo && codigo !== '')) {
          e.preventDefault();
          despachar({ tipo: 'desfazer' });
          setAviso(null);
        }
        break;
    }
  });

  // ---------- tela ----------

  if (caixa === undefined) {
    return erroCaixa ? (
      <section>
        <MensagemErro erro={erroCaixa} />
        <button type="button" onClick={() => void carregarCaixa()}>
          Tentar de novo
        </button>
      </section>
    ) : (
      <p className="carregando">Conferindo o caixa…</p>
    );
  }
  if (caixa === null) {
    return <AbrirCaixa aoAbrir={setCaixa} />;
  }

  /** clique fora de campos e botões devolve o foco ao código (o leitor sempre "acerta" o campo) */
  function aoSoltarMouse(e: ME) {
    const alvo = e.target as HTMLElement;
    if (!alvo.closest('input, button, select, textarea, a, [role="dialog"]') && !window.getSelection()?.toString()) {
      focarCodigo();
    }
  }

  return (
    <section className="tela-venda" onMouseUp={aoSoltarMouse}>
      <div className="venda-principal">
        <div className="barra-caixa suave">
          Caixa nº {caixa.id} · aberto em {formatarDataHora(caixa.dataAbertura)} · {usuario.nome}
        </div>

        <div className="campo-codigo">
          <label htmlFor="codigo">
            Código de barras, SKU ou nome <kbd>F2</kbd>
          </label>
          <input
            id="codigo"
            ref={campoCodigo}
            value={codigo}
            onChange={(e) => setCodigo(e.target.value)}
            onKeyDown={aoTeclarCodigo}
            autoComplete="off"
            spellCheck={false}
            placeholder="Leia o código ou digite e tecle Enter (5*código para 5 unidades)"
          />
          {resultados && (
            <ResultadosBusca
              termo={resultados.termo}
              produtos={resultados.produtos}
              indice={resultados.indice}
              aoEscolher={escolherResultado}
            />
          )}
        </div>

        {ultima && (
          <VendaConcluida
            venda={ultima}
            imprimindo={imprimindo}
            aoImprimir={() => void imprimir()}
            aoFechar={() => {
              setUltima(null);
              focarCodigo();
            }}
          />
        )}
        {faltas.length > 0 && (
          <FaltaEstoque faltas={faltas} aoAjustar={ajustarAoDisponivel} aoFechar={() => setFaltas([])} />
        )}
        {aviso && <p className="mensagem aviso">{aviso}</p>}
        {!pagando && <MensagemErro erro={erro} />}

        <ClienteVenda
          cliente={carrinho.cliente}
          aoAbrir={() => setEscolhendoCliente(true)}
          aoRemover={() => {
            despachar({ tipo: 'cliente', cliente: null });
            focarCodigo();
          }}
        />
        {escolhendoCliente && (
          <EscolherClienteVenda
            podeCadastrar={pode(usuario.perfil, 'cadastrarCliente')}
            aoEscolher={(c) => {
              despachar({ tipo: 'cliente', cliente: c });
              setEscolhendoCliente(false);
              focarCodigo();
            }}
            aoFechar={() => {
              setEscolhendoCliente(false);
              focarCodigo();
            }}
          />
        )}

        <ListaItens
          carrinho={carrinho}
          resumo={resumo}
          emFalta={emFalta}
          podeAlterarPreco={podeAlterarPreco}
          despachar={despachar}
          aoTerminarEdicao={focarCodigo}
        />
      </div>

      <PainelTotais
        resumo={resumo}
        quantidadeItens={carrinho.itens.length}
        aoDescontoVenda={(d) => despachar({ tipo: 'descontoVenda', desconto: d })}
        aoPagar={abrirPagamento}
        aoTerminarEdicao={focarCodigo}
      />

      <footer className="atalhos suave">
        <span><kbd>F2</kbd> buscar</span>
        <span><kbd>F3</kbd> quantidade</span>
        <span><kbd>F8</kbd> desconto</span>
        <span><kbd>F9</kbd> cliente</span>
        <span><kbd>F4</kbd> pagamento / finalizar</span>
        <span><kbd>↑</kbd><kbd>↓</kbd> item</span>
        <span><kbd>Esc</kbd> cancelar item</span>
        <span><kbd>Ctrl</kbd>+<kbd>Z</kbd> desfazer</span>
      </footer>

      {pagando && (
        <PainelPagamento
          total={resumo.total}
          pagamentos={pagamentos}
          aoMudar={setPagamentos}
          aoFinalizar={() => void finalizar()}
          aoFechar={() => setPagando(false)}
          enviando={enviando}
          erro={erro}
        />
      )}
    </section>
  );
}
