import type {
  ItemOrdemServicoRequest,
  OrdemServico,
  OrdemServicoRequest,
  Perfil,
  Produto,
  StatusOrdemServico,
  UnidadeMedida,
} from '../../api/tipos';
import { pode } from '../../auth/permissoes';
import { centavosParaApi, dinheiroParaEdicao, lerDinheiro, paraCentavos } from '../../util/dinheiro';
import { lerQuantidade, milesimosParaApi, paraMilesimos, quantidadeParaEdicao, subtotal } from '../../util/quantidade';

export const SITUACOES: Record<StatusOrdemServico, string> = {
  ABERTA: 'Aberta',
  EM_ANDAMENTO: 'Em andamento',
  AGUARDANDO_PECAS: 'Aguardando peças',
  FINALIZADA: 'Finalizada',
  CANCELADA: 'Cancelada',
};

/** Classe da etiqueta (global.css). */
export function classeSituacao(s: StatusOrdemServico): string {
  switch (s) {
    case 'FINALIZADA':
      return 'ok';
    case 'CANCELADA':
      return 'cancelada';
    case 'AGUARDANDO_PECAS':
      return 'espera';
    default:
      return 'andamento';
  }
}

export type AcaoOrdem = 'editar' | 'iniciar' | 'retomar' | 'aguardar' | 'finalizar' | 'cancelar';

/**
 * Botões que fazem sentido para a OS e o perfil, na ordem da tela. Espelho de
 * StatusOrdemServico.podeIrPara e do SecurityConfig; a API confere de novo.
 */
export function acoesDa(status: StatusOrdemServico, perfil: Perfil): AcaoOrdem[] {
  const edita = pode(perfil, 'editarOs');
  const finaliza = pode(perfil, 'finalizarOs');
  const porSituacao: Record<StatusOrdemServico, AcaoOrdem[]> = {
    ABERTA: ['editar', 'iniciar', 'cancelar'],
    EM_ANDAMENTO: ['editar', 'aguardar', 'finalizar', 'cancelar'],
    AGUARDANDO_PECAS: ['editar', 'retomar', 'finalizar', 'cancelar'],
    FINALIZADA: [],
    CANCELADA: [],
  };
  return porSituacao[status].filter((a) => (a === 'finalizar' ? finaliza : edita));
}

/** Uma peça no formulário: textos como digitados; preço base em centavos para decidir se o preço mudou. */
export interface ItemForm {
  produtoId: number;
  sku: string;
  nome: string;
  unidade: UnidadeMedida;
  quantidade: string;
  preco: string;
  /** preço gravado no item (OS existente) ou o do cadastro (item novo) */
  precoBase: number;
}

export interface FormOrdem {
  /** cliente do cadastro; null = avulso, com o nome em {@code cliente} */
  clienteId: number | null;
  clienteNome: string;
  cliente: string;
  descricaoProblema: string;
  maoDeObra: string;
  itens: ItemForm[];
  /**
   * Preço gravado de cada peça da OS salva (centavos, por produtoId). Uma peça removida e incluída de
   * novo ainda existe na API até salvar: sem preço no pedido, ela manteria o gravado.
   */
  precosGravados: Record<number, number>;
}

export function formDeOrdem(os?: OrdemServico): FormOrdem {
  if (!os) {
    return { clienteId: null, clienteNome: '', cliente: '', descricaoProblema: '', maoDeObra: '', itens: [], precosGravados: {} };
  }
  return {
    precosGravados: Object.fromEntries(os.itens.map((i) => [i.produtoId, paraCentavos(i.precoUnitario)])),
    clienteId: os.clienteId,
    clienteNome: os.clienteId === null ? '' : os.cliente,
    cliente: os.clienteId === null ? os.cliente : '',
    descricaoProblema: os.descricaoProblema ?? '',
    maoDeObra: dinheiroParaEdicao(paraCentavos(os.valorMaoDeObra)),
    itens: os.itens.map((i) => ({
      produtoId: i.produtoId,
      sku: i.sku,
      nome: i.produto,
      unidade: i.unidade,
      quantidade: quantidadeParaEdicao(paraMilesimos(i.quantidade)),
      preco: dinheiroParaEdicao(paraCentavos(i.precoUnitario)),
      precoBase: paraCentavos(i.precoUnitario),
    })),
  };
}

/**
 * Peça nova com 1 unidade e o preço do cadastro. O mesmo produto não entra duas vezes (a API recusa).
 * Se a peça já estava gravada na OS, a base é o preço gravado: o do cadastro, diferente dele, vai no pedido.
 */
export function adicionarProduto(f: FormOrdem, p: Produto): FormOrdem {
  if (f.itens.some((i) => i.produtoId === p.id)) return f;
  const preco = paraCentavos(p.precoVenda);
  const item: ItemForm = {
    produtoId: p.id,
    sku: p.sku,
    nome: p.nome,
    unidade: p.unidade,
    quantidade: '1',
    preco: dinheiroParaEdicao(preco),
    precoBase: f.precosGravados[p.id] ?? preco,
  };
  return { ...f, itens: [...f.itens, item] };
}

/** Prévia em centavos (mão de obra + Σ preço × quantidade); o valor que vale é o da API. */
export function totalDaPrevia(f: FormOrdem): number {
  const mao = lerDinheiro(f.maoDeObra) ?? 0;
  return f.itens.reduce((total, i) => {
    const q = lerQuantidade(i.quantidade, i.unidade);
    const p = lerDinheiro(i.preco);
    return q === null || p === null ? total : total + subtotal(p, q);
  }, mao);
}

export const MAX_ITENS = 200;
/** @DecimalMax da quantidade no ItemOrdemServicoRequest (1.000.000), em milésimos. */
export const MAX_QUANTIDADE = 1_000_000 * 1000;

/**
 * Regras do OrdemServicoRequest; erros por campo, e nos itens como {@code quantidade.<produtoId>} e
 * {@code preco.<produtoId>}. O preço só vai no pedido quando difere do base.
 */
export function validarOrdem(f: FormOrdem): { req: OrdemServicoRequest | null; erros: Record<string, string> } {
  const erros: Record<string, string> = {};
  const req: OrdemServicoRequest = { itens: [] };

  if (f.clienteId !== null) req.clienteId = f.clienteId;
  else if (!f.cliente.trim()) erros.cliente = 'Informe o cliente ou escolha um do cadastro';
  else if (f.cliente.trim().length > 150) erros.cliente = 'Até 150 caracteres';
  else req.cliente = f.cliente.trim();

  const problema = f.descricaoProblema.trim();
  if (problema.length > 500) erros.descricaoProblema = 'Até 500 caracteres';
  else if (problema) req.descricaoProblema = problema;

  if (f.maoDeObra.trim()) {
    const mao = lerDinheiro(f.maoDeObra);
    if (mao === null) erros.maoDeObra = 'Valor inválido';
    else req.valorMaoDeObra = centavosParaApi(mao);
  }

  if (f.itens.length > MAX_ITENS) erros.itens = `No máximo ${MAX_ITENS} peças por OS`;
  for (const i of f.itens) {
    const q = lerQuantidade(i.quantidade, i.unidade);
    const p = lerDinheiro(i.preco);
    if (q === null) erros[`quantidade.${i.produtoId}`] = `Quantidade inválida para ${i.unidade}`;
    else if (q > MAX_QUANTIDADE) erros[`quantidade.${i.produtoId}`] = 'No máximo 1.000.000';
    if (p === null) erros[`preco.${i.produtoId}`] = 'Preço inválido';
    if (q === null || p === null || q > MAX_QUANTIDADE) continue;
    const item: ItemOrdemServicoRequest = { produtoId: i.produtoId, quantidade: milesimosParaApi(q) };
    if (p !== i.precoBase) item.precoUnitario = centavosParaApi(p);
    req.itens.push(item);
  }

  return Object.keys(erros).length > 0 ? { req: null, erros } : { req, erros };
}

/**
 * O 400 da API nomeia os itens pela posição no pedido ({@code itens[0].quantidade}); a tela, pelo produto
 * ({@code quantidade.<produtoId>}). O pedido sai na ordem do formulário. O que não for de um campo da tela
 * fica em {@code itens}.
 */
export function errosDaApiNaOrdem(erros: Record<string, string>, f: FormOrdem): Record<string, string> {
  const saida: Record<string, string> = {};
  for (const [chave, texto] of Object.entries(erros)) {
    const m = /^itens\[(\d+)\]\.(quantidade|precoUnitario)$/.exec(chave);
    const item = m ? f.itens[Number(m[1])] : undefined;
    if (m && item) saida[`${m[2] === 'quantidade' ? 'quantidade' : 'preco'}.${item.produtoId}`] = texto;
    else if (chave.startsWith('itens')) saida.itens = saida.itens ? `${saida.itens}; ${texto}` : texto;
    else saida[chave] = texto;
  }
  return saida;
}

/** Filtro da lista; datas no formato do input date. */
export interface FiltroOrdens {
  q: string;
  status: StatusOrdemServico | '';
  de: string;
  ate: string;
}

export const FILTRO_VAZIO: FiltroOrdens = { q: '', status: '', de: '', ate: '' };

export function erroFiltroOrdens(f: FiltroOrdens): string | null {
  return f.de && f.ate && f.de > f.ate ? 'A data inicial deve ser anterior ou igual à final.' : null;
}

/** Parâmetros do GET /api/ordens-servico; campos vazios ficam de fora (ordem padrão: abertura, recentes primeiro). */
export function paramsOrdens(f: FiltroOrdens, pagina: number, tamanho = 20): URLSearchParams {
  const p = new URLSearchParams({ page: String(pagina), size: String(tamanho) });
  if (f.q.trim()) p.set('q', f.q.trim());
  if (f.status) p.set('status', f.status);
  if (f.de) p.set('de', f.de);
  if (f.ate) p.set('ate', f.ate);
  return p;
}
