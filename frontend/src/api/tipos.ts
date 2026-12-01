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

/** Page do Spring Data */
export interface Pagina<T> {
  content: T[];
  totalElements: number;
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

/** CaixaResponse (resumido ao que a tela de venda usa) */
export interface Caixa {
  id: number;
  operador: string;
  status: 'ABERTO' | 'FECHADO';
  fundoTroco: number;
  dataAbertura: string;
}

export type FormaPagamento = 'DINHEIRO' | 'PIX' | 'DEBITO' | 'CREDITO';

/** VendaRequest: precoUnitario e descontos opcionais; dinheiro = valor entregue pelo cliente */
export interface VendaRequest {
  itens: { produtoId: number; quantidade: number; precoUnitario?: number; desconto?: number }[];
  desconto?: number;
  pagamentos: { forma: FormaPagamento; valor: number }[];
}

/** VendaResponse (sem devoluções, que a tela de venda não usa) */
export interface VendaResponse {
  id: number;
  numero: number;
  caixaId: number;
  operador: string;
  status: 'CONCLUIDA' | 'CANCELADA';
  dataHora: string;
  subtotal: number;
  descontoItens: number;
  descontoVenda: number;
  total: number;
  troco: number;
  itens: {
    produtoId: number;
    sku: string;
    nome: string;
    unidade: UnidadeMedida;
    quantidade: number;
    precoUnitario: number;
    total: number;
  }[];
  pagamentos: { forma: FormaPagamento; valor: number; valorRecebido: number }[];
}
