import type { MovimentacaoRequest, Produto, ProdutoRequest, TipoMovimentacao, UnidadeMedida } from '../../api/tipos';
import { centavosParaApi, dinheiroParaEdicao, lerDinheiro, paraCentavos } from '../../util/dinheiro';
import { lerQuantidade, milesimosParaApi, paraMilesimos, quantidadeParaEdicao, unidadeInteira } from '../../util/quantidade';

/** O que está nos campos, como texto (o operador digita "12,50", "1,5"). */
export interface FormProduto {
  sku: string;
  nome: string;
  descricao: string;
  precoCusto: string;
  precoVenda: string;
  estoqueMinimo: string;
  unidade: UnidadeMedida;
  codigoBarras: string;
}

export const UNIDADES: readonly { valor: UnidadeMedida; rotulo: string }[] = [
  { valor: 'UN', rotulo: 'UN – unidade' },
  { valor: 'CX', rotulo: 'CX – caixa' },
  { valor: 'PCT', rotulo: 'PCT – pacote' },
  { valor: 'KG', rotulo: 'KG – quilo' },
  { valor: 'G', rotulo: 'G – grama' },
  { valor: 'M', rotulo: 'M – metro' },
  { valor: 'L', rotulo: 'L – litro' },
];

export function formDeProduto(p?: Produto): FormProduto {
  if (!p) {
    return { sku: '', nome: '', descricao: '', precoCusto: '', precoVenda: '', estoqueMinimo: '0', unidade: 'UN', codigoBarras: '' };
  }
  return {
    sku: p.sku,
    nome: p.nome,
    descricao: p.descricao ?? '',
    precoCusto: p.precoCusto === undefined ? '' : dinheiroParaEdicao(paraCentavos(p.precoCusto)),
    precoVenda: dinheiroParaEdicao(paraCentavos(p.precoVenda)),
    estoqueMinimo: quantidadeParaEdicao(paraMilesimos(p.estoqueMinimo)),
    unidade: p.unidade,
    codigoBarras: p.codigoBarras ?? '',
  };
}

export type ErrosForm = Partial<Record<string, string>>;

/** Quantidade que aceita zero (o estoque mínimo pode ser 0); null se inválida para a unidade. */
function lerMinimo(texto: string, unidade: UnidadeMedida): number | null {
  const t = texto.trim();
  if (t === '' || /^0+([.,]0*)?$/.test(t)) return 0;
  return lerQuantidade(t, unidade);
}

/**
 * Confere os campos com as mesmas regras da API (ProdutoRequest e Produto) e monta o pedido.
 * Sem erros: {@code req} pronto; com erros: mensagem por campo, nada é enviado.
 */
export function validarProduto(f: FormProduto): { req: ProdutoRequest | null; erros: ErrosForm } {
  const erros: ErrosForm = {};
  const sku = f.sku.trim();
  const nome = f.nome.trim();
  const descricao = f.descricao.trim();
  const codigo = f.codigoBarras.trim();

  if (!sku) erros.sku = 'Informe o SKU';
  else if (sku.length > 50) erros.sku = 'Até 50 caracteres';
  if (!nome) erros.nome = 'Informe o nome';
  else if (nome.length > 120) erros.nome = 'Até 120 caracteres';
  if (descricao.length > 255) erros.descricao = 'Até 255 caracteres';

  const custo = lerDinheiro(f.precoCusto);
  if (custo === null) erros.precoCusto = 'Valor em reais, por exemplo 12,50';
  const venda = lerDinheiro(f.precoVenda);
  if (venda === null) erros.precoVenda = 'Valor em reais, por exemplo 25,90';

  const minimo = lerMinimo(f.estoqueMinimo, f.unidade);
  if (minimo === null) {
    erros.estoqueMinimo = unidadeInteira(f.unidade) ? `Em ${f.unidade}, só número inteiro` : 'Até 3 casas decimais';
  }
  if (codigo && !/^\d{8,14}$/.test(codigo)) erros.codigoBarras = 'De 8 a 14 dígitos, sem letras';

  if (Object.keys(erros).length > 0 || custo === null || venda === null || minimo === null) {
    return { req: null, erros };
  }
  return {
    req: {
      sku,
      nome,
      descricao: descricao || null,
      precoCusto: centavosParaApi(custo),
      precoVenda: centavosParaApi(venda),
      estoqueMinimo: milesimosParaApi(minimo),
      unidade: f.unidade,
      codigoBarras: codigo, // "" remove o código atual
    },
    erros,
  };
}

export interface FormMovimento {
  tipo: TipoMovimentacao;
  quantidade: string;
  preco: string;
  observacao: string;
}

/** Entrada ou saída manual; preço vazio usa o custo (entrada) ou o preço de venda (saída). */
export function validarMovimento(f: FormMovimento, unidade: UnidadeMedida): { req: MovimentacaoRequest | null; erros: ErrosForm } {
  const erros: ErrosForm = {};
  const quantidade = lerQuantidade(f.quantidade, unidade);
  if (quantidade === null) {
    erros.quantidade = unidadeInteira(unidade) ? `Quantidade inteira maior que zero (${unidade})` : 'Maior que zero, até 3 casas';
  }
  const preco = f.preco.trim() === '' ? undefined : lerDinheiro(f.preco);
  if (preco === null) erros.preco = 'Valor em reais, ou deixe vazio';
  const observacao = f.observacao.trim();
  if (observacao.length > 255) erros.observacao = 'Até 255 caracteres';

  if (quantidade === null || preco === null || erros.observacao) return { req: null, erros };
  return {
    req: {
      tipo: f.tipo,
      quantidade: milesimosParaApi(quantidade),
      ...(preco !== undefined && { precoUnitario: centavosParaApi(preco) }),
      ...(observacao && { observacao }),
    },
    erros,
  };
}
