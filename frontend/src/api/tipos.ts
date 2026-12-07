/**
 * Espelho dos DTOs (records) da API. Escritos à mão: quando um record mudar, mudar aqui.
 * Dinheiro e quantidade chegam como número JSON; converter com util/dinheiro e util/quantidade.
 */

export type Perfil = 'ADMIN' | 'ESTOQUE' | 'VENDAS' | 'CAIXA';

export type UnidadeMedida = 'UN' | 'CX' | 'PCT' | 'KG' | 'G' | 'M' | 'L';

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

/** ImportacaoProdutosResponse: com erros nada é gravado; importados > 0 só sem simulação e sem erros */
export interface ImportacaoProdutos {
  simulacao: boolean;
  linhas: number;
  validas: number;
  importados: number;
  colunasIgnoradas: string[];
  totalErros: number;
  /** linha do arquivo, contando o cabeçalho como 1 */
  erros: { linha: number; mensagem: string }[];
  previa: {
    linha: number;
    sku: string;
    nome: string;
    codigoBarras: string | null;
    precoVenda: number;
    unidade: UnidadeMedida;
    estoqueInicial: number;
  }[];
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
  /** login de quem fez (nulo nas antigas) */
  usuario: string | null;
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
  /** cliente do cadastro e o nome dele na hora da venda */
  clienteId: number | null;
  clienteNome: string | null;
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

/**
 * RelatorioVendas<L, T>: o filtro aplicado (o CAIXA recebe sempre o próprio login em operador), as linhas e a
 * linha de total. Cada valor entra no dia em que aconteceu: devolução conta no dia em que foi feita.
 */
export interface Relatorio<L, T = L> {
  de: string;
  ate: string;
  operador: string | null;
  linhas: L[];
  total: T;
}

/** Um dia (no total, dia = null). vendido já sem descontos; liquido = vendido − devolvido */
export interface LinhaDia {
  dia: string | null;
  vendas: number;
  bruto: number;
  descontos: number;
  vendido: number;
  devolucoes: number;
  devolvido: number;
  liquido: number;
  ticketMedio: number;
}

/** Uma forma (no total, forma = null). recebido = aplicado às vendas (dinheiro sem o troco) */
export interface LinhaForma {
  forma: FormaPagamento | null;
  vendas: number;
  recebido: number;
  devolucoes: number;
  reembolsado: number;
  liquido: number;
}

export interface LinhaOperador {
  operador: string | null;
  nome: string | null;
  vendas: number;
  vendido: number;
  devolucoes: number;
  devolvido: number;
  liquido: number;
  ticketMedio: number;
}

/** Mais vendidos (valor com o rateio do desconto da venda). No total, as quantidades são null. */
export interface LinhaProduto {
  produtoId: number | null;
  sku: string | null;
  nome: string | null;
  unidade: UnidadeMedida | null;
  quantidadeVendida: number | null;
  valorVendido: number;
  quantidadeDevolvida: number | null;
  valorDevolvido: number;
  quantidadeLiquida: number | null;
  valorLiquido: number;
}

/** operador: quem fez a venda; usuario: quem cancelou ou devolveu */
export interface LinhaDevolucao {
  id: number;
  dataHora: string;
  tipo: 'CANCELAMENTO' | 'DEVOLUCAO';
  vendaId: number;
  vendaNumero: number;
  operador: string;
  usuario: string;
  motivo: string;
  caixaId: number;
  valor: number;
  itens: { sku: string; nome: string; unidade: UnidadeMedida; quantidade: number; valor: number }[];
  reembolsos: Reembolso[];
}

export interface TotalDevolucoes {
  cancelamentos: number;
  devolucoes: number;
  valor: number;
  porForma: Reembolso[];
}

/** esperado = vendas − reembolsos (+ fundo + suprimentos − sangrias no dinheiro); diferenca = contado − esperado */
export interface FormaCaixa {
  forma: FormaPagamento;
  vendas: number;
  reembolsos: number;
  esperado: number;
  contado: number;
  diferenca: number;
}

export interface LinhaCaixa {
  caixaId: number;
  operador: string;
  dataAbertura: string;
  dataFechamento: string;
  fechadoPor: string;
  observacao: string | null;
  vendas: number;
  devolucoes: number;
  fundoTroco: number;
  suprimentos: number;
  sangrias: number;
  formas: FormaCaixa[];
  totalEsperado: number;
  totalContado: number;
  diferenca: number;
}

export interface TotalCaixas {
  caixas: number;
  formas: FormaCaixa[];
  esperado: number;
  contado: number;
  diferenca: number;
}

/** CurvaAbcResponse (consumo = saídas menos devoluções de venda) */
export interface CurvaAbc {
  inicio: string;
  fim: string;
  total: number;
  itens: { sku: string; nome: string; valor: number; percentual: number; percentualAcumulado: number; classe: 'A' | 'B' | 'C' }[];
}

/** EstoqueValorResponse (custo e margem só para ADMIN e ESTOQUE) */
export interface ValorEstoque {
  totalCusto?: number;
  totalVenda: number;
  margemPotencial?: number;
  itens: {
    produtoId: number;
    sku: string;
    nome: string;
    unidade: UnidadeMedida;
    quantidade: number;
    precoCusto?: number;
    precoVenda: number;
    valorCusto?: number;
    valorVenda: number;
  }[];
}

/** VendaRequest: precoUnitario, descontos e cliente opcionais; dinheiro = valor entregue pelo cliente */
export interface VendaRequest {
  itens: { produtoId: number; quantidade: number; precoUnitario?: number; desconto?: number }[];
  desconto?: number;
  pagamentos: { forma: FormaPagamento; valor: number }[];
  clienteId?: number;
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
  clienteId: number | null;
  clienteNome: string | null;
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

/** StatusOrdemServico: ABERTA → EM_ANDAMENTO ⇄ AGUARDANDO_PECAS → FINALIZADA; não encerrada → CANCELADA */
export type StatusOrdemServico = 'ABERTA' | 'EM_ANDAMENTO' | 'AGUARDANDO_PECAS' | 'FINALIZADA' | 'CANCELADA';

/** OrdemServicoResumo (linha da lista) */
export interface OrdemServicoResumo {
  id: number;
  cliente: string;
  clienteId: number | null;
  status: StatusOrdemServico;
  valorTotal: number;
  dataAbertura: string;
  dataFechamento: string | null;
}

/** ItemOrdemServicoResponse */
export interface ItemOrdemServico {
  produtoId: number;
  sku: string;
  produto: string;
  unidade: UnidadeMedida;
  quantidade: number;
  precoUnitario: number;
  subtotal: number;
}

/** OrdemServicoResponse (detalhe com itens) */
export interface OrdemServico extends OrdemServicoResumo {
  descricaoProblema: string | null;
  solucao: string | null;
  valorMaoDeObra: number;
  valorPecas: number;
  itens: ItemOrdemServico[];
}

/** ItemOrdemServicoRequest: sem precoUnitario, o item existente mantém o preço e o novo usa o do cadastro */
export interface ItemOrdemServicoRequest {
  produtoId: number;
  quantidade: number;
  precoUnitario?: number;
}

/** OrdemServicoRequest: com clienteId o nome vem do cadastro; sem ele, cliente é obrigatório */
export interface OrdemServicoRequest {
  cliente?: string;
  clienteId?: number;
  descricaoProblema?: string;
  valorMaoDeObra?: number;
  itens: ItemOrdemServicoRequest[];
}

/** UsuarioResponse (sem senha nem hash) */
export interface Usuario {
  id: number;
  login: string;
  nome: string;
  perfil: Perfil;
  ativo: boolean;
  dataCriacao: string;
}

/** UsuarioRequest */
export interface UsuarioRequest {
  login: string;
  nome: string;
  senha: string;
  perfil: Perfil;
}

/** UsuarioAtualizacaoRequest (o login não muda) */
export interface UsuarioAtualizacaoRequest {
  nome: string;
  perfil: Perfil;
}

/** AcaoAuditada */
export type AcaoAuditada =
  | 'CANCELAMENTO_OS'
  | 'ALTERACAO_PRECO_PRODUTO'
  | 'PRECO_MANUAL_ITEM_OS'
  | 'PRECO_MANUAL_VENDA'
  | 'DESCONTO_ACIMA_LIMITE'
  | 'CANCELAMENTO_VENDA'
  | 'DEVOLUCAO_VENDA'
  | 'CRIACAO_USUARIO'
  | 'ALTERACAO_USUARIO'
  | 'STATUS_USUARIO'
  | 'REDEFINICAO_SENHA'
  | 'ALTERACAO_CLIENTE'
  | 'STATUS_CLIENTE';

/** AuditoriaResponse */
export interface RegistroAuditoria {
  id: number;
  dataHora: string;
  usuario: string;
  acao: AcaoAuditada;
  entidade: string;
  entidadeId: number;
  campo: string | null;
  valorAnterior: string | null;
  valorNovo: string | null;
  detalhe: string | null;
}
