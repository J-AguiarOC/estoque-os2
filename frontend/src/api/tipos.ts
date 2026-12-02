/**
 * Espelho dos DTOs (records) da API. Escritos à mão: quando um record mudar, mudar aqui.
 * Dinheiro e quantidade chegam como número JSON; converter com util/dinheiro e util/quantidade.
 */

export type Perfil = 'ADMIN' | 'ESTOQUE' | 'VENDAS' | 'CAIXA';

export type UnidadeMedida = 'UN' | 'KG' | 'G' | 'M' | 'L';

/** GET /api/me (MeResponse) */
export interface Me {
  login: string;
  nome: string;
  perfil: Perfil;
}

/** Corpo de erro RFC 7807 do ApiExceptionHandler (e do 429 do BloqueioLoginFilter). */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  /** 400: mensagem por campo */
  erros?: Record<string, string>;
  /** 422 de estoque insuficiente (venda e OS) */
  faltas?: FaltaEstoque[];
}

/** EstoqueInsuficienteException.Falta */
export interface FaltaEstoque {
  produtoId: number;
  sku: string;
  nome: string;
  unidade: UnidadeMedida;
  disponivel: number;
  necessario: number;
}

/** Page do Spring Data (serializada como PagedModel: os números ficam em "page") */
export interface Pagina<T> {
  content: T[];
  page: { size: number; number: number; totalElements: number; totalPages: number };
}

/** ProdutoResponse (precoCusto só chega para ADMIN e ESTOQUE) */
export interface Produto {
  id: number;
  sku: string;
  nome: string;
  descricao: string | null;
  precoCusto?: number;
  precoVenda: number;
  unidade: UnidadeMedida;
  codigoBarras: string | null;
  quantidadeEstoque: number;
  estoqueMinimo: number;
  abaixoDoMinimo: boolean;
  ativo: boolean;
}

/** ProdutoRequest: estoque não entra (só muda por movimentação); codigoBarras "" remove o atual */
export interface ProdutoRequest {
  sku: string;
  nome: string;
  descricao: string | null;
  precoCusto: number;
  precoVenda: number;
  estoqueMinimo: number;
  unidade: UnidadeMedida;
  codigoBarras: string;
}

export type TipoMovimentacao = 'ENTRADA' | 'SAIDA';

/** MovimentacaoRequest: precoUnitario omitido usa o custo (ENTRADA) ou o preço de venda (SAIDA) */
export interface MovimentacaoRequest {
  tipo: TipoMovimentacao;
  quantidade: number;
  precoUnitario?: number;
  observacao?: string;
}

/** MovimentacaoResponse (preço e valor só chegam para ADMIN e ESTOQUE) */
export interface Movimentacao {
  id: number;
  produtoId: number;
  tipo: TipoMovimentacao;
  origem: 'MANUAL' | 'ORDEM_SERVICO' | 'VENDA';
  quantidade: number;
  precoUnitario?: number;
  valorTotal?: number;
  saldoApos: number;
  ordemServicoId: number | null;
  vendaId: number | null;
  observacao: string | null;
  dataMovimentacao: string;
}

export type FormaPagamento = 'DINHEIRO' | 'PIX' | 'DEBITO' | 'CREDITO';

export type StatusCaixa = 'ABERTO' | 'FECHADO';

/** CaixaResponse. Esperado, contado e diferença só depois do fechamento (fechamento cego). */
export interface Caixa {
  id: number;
  operador: string;
  status: StatusCaixa;
  fundoTroco: number;
  dataAbertura: string;
  dataFechamento: string | null;
  fechadoPor: string | null;
  observacaoFechamento: string | null;
  totalEsperado: number | null;
  totalContado: number | null;
  diferenca: number | null;
  movimentos: {
    id: number;
    tipo: 'SANGRIA' | 'SUPRIMENTO';
    valor: number;
    motivo: string;
    usuario: string;
    dataHora: string;
  }[];
  /** diferenca = contado - esperado (positiva: sobra; negativa: falta) */
  conferencias: { forma: FormaPagamento; valorEsperado: number; valorContado: number; diferenca: number }[];
}

/** CaixaResumo (linha da lista de caixas) */
export interface CaixaResumo {
  id: number;
  operador: string;
  status: StatusCaixa;
  fundoTroco: number;
  dataAbertura: string;
  dataFechamento: string | null;
  diferenca: number | null;
}

/** FecharCaixaRequest: forma não informada conta como 0 */
export interface FecharCaixaRequest {
  contagens: { forma: FormaPagamento; valorContado: number }[];
  observacao?: string;
}

export type StatusVenda = 'CONCLUIDA' | 'CANCELADA';

/** VendaResumo (linha do histórico) */
export interface VendaResumo {
  id: number;
  numero: number;
  caixaId: number;
  operador: string;
  status: StatusVenda;
  dataHora: string;
  total: number;
  valorDevolvido: number;
}

export interface Reembolso {
  forma: FormaPagamento;
  valor: number;
}

/** CancelamentoVendaRequest: reembolsos omitidos voltam nas formas em que a venda foi paga */
export interface CancelamentoRequest {
  motivo: string;
  reembolsos?: Reembolso[];
}

/** DevolucaoVendaRequest: reembolsos obrigatórios só se a venda foi paga em mais de uma forma */
export interface DevolucaoRequest {
  motivo: string;
  itens: { produtoId: number; quantidade: number }[];
  reembolsos?: Reembolso[];
}

/** ClienteResponse (documento sem pontuação) */
export interface Cliente {
  id: number;
  nome: string;
  documento: string | null;
  telefone: string | null;
  email: string | null;
  ativo: boolean;
  dataCadastro: string;
}

/** ClienteRequest: só o nome é obrigatório; vazios ficam sem valor */
export interface ClienteRequest {
  nome: string;
  documento: string;
  telefone: string;
  email: string;
}

/** VendaRequest: precoUnitario e descontos opcionais; dinheiro = valor entregue pelo cliente */
export interface VendaRequest {
  itens: { produtoId: number; quantidade: number; precoUnitario?: number; desconto?: number }[];
  desconto?: number;
  pagamentos: { forma: FormaPagamento; valor: number }[];
}

export interface ItemVenda {
  produtoId: number;
  sku: string;
  nome: string;
  unidade: UnidadeMedida;
  quantidade: number;
  precoTabela: number;
  precoUnitario: number;
  subtotal: number;
  desconto: number;
  total: number;
  quantidadeDevolvida: number;
  valorDevolvido: number;
}

/** VendaResponse, com o que já foi devolvido */
export interface VendaResponse {
  id: number;
  numero: number;
  caixaId: number;
  operador: string;
  status: StatusVenda;
  dataHora: string;
  subtotal: number;
  descontoItens: number;
  descontoVenda: number;
  total: number;
  troco: number;
  valorDevolvido: number;
  itens: ItemVenda[];
  pagamentos: { forma: FormaPagamento; valor: number; valorRecebido: number }[];
  devolucoes: {
    id: number;
    tipo: 'CANCELAMENTO' | 'DEVOLUCAO';
    motivo: string;
    usuario: string;
    dataHora: string;
    valor: number;
    caixaId: number;
    itens: { produtoId: number; sku: string; quantidade: number; valor: number }[];
    reembolsos: Reembolso[];
  }[];
}
