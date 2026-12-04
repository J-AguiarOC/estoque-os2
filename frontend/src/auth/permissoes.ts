/**
 * Espelho do SecurityConfig, só para mostrar ou esconder telas e botões.
 * A barreira real é a API: o que aparece aqui por engano ainda recebe 403.
 */
import type { Perfil } from '../api/tipos';

export type Tela =
  | 'venda'
  | 'caixa'
  | 'vendas'
  | 'clientes'
  | 'produtos'
  | 'ordens'
  | 'relatorios'
  | 'usuarios'
  | 'auditoria';

const TELAS: Record<Tela, readonly Perfil[]> = {
  venda: ['ADMIN', 'VENDAS', 'CAIXA'],
  caixa: ['ADMIN', 'VENDAS', 'CAIXA'],
  vendas: ['ADMIN', 'VENDAS', 'CAIXA'], // o CAIXA vê só as próprias (filtro na API)
  clientes: ['ADMIN', 'VENDAS', 'CAIXA'], // LGPD: o ESTOQUE não vê clientes
  // a API deixa o CAIXA consultar produtos, mas ele busca pela tela de venda; menu enxuto no balcão
  produtos: ['ADMIN', 'ESTOQUE', 'VENDAS'],
  ordens: ['ADMIN', 'ESTOQUE', 'VENDAS'],
  // abas por perfil em paginas/relatorios: o CAIXA vê os de vendas só com os próprios dados; ESTOQUE, só os de estoque
  relatorios: ['ADMIN', 'ESTOQUE', 'VENDAS', 'CAIXA'],
  usuarios: ['ADMIN'],
  auditoria: ['ADMIN'],
};

export type Acao =
  | 'alterarPreco'
  | 'descontoAcimaDoLimite'
  | 'cancelarVenda'
  | 'verCusto'
  | 'editarProduto'
  | 'verTodosOperadores'
  | 'operarCaixaAlheio'
  | 'cadastrarCliente'
  | 'alterarCliente'
  | 'inativarCliente'
  | 'listarTodosClientes'
  | 'editarOs'
  | 'finalizarOs'
  | 'verAuditoria';

/** Tabela da seção 5 do escopo do PDV e regras de clientes (SecurityConfig). */
const ACOES: Record<Acao, readonly Perfil[]> = {
  alterarPreco: ['ADMIN'],
  descontoAcimaDoLimite: ['ADMIN'],
  cancelarVenda: ['ADMIN'], // e devolução
  verCusto: ['ADMIN', 'ESTOQUE'],
  editarProduto: ['ADMIN', 'ESTOQUE'], // cadastro, inativação e movimentação de estoque
  verTodosOperadores: ['ADMIN', 'VENDAS'], // caixas e vendas de todos; o CAIXA só os próprios
  operarCaixaAlheio: ['ADMIN'], // sangria, suprimento e fechamento do caixa de outro operador
  cadastrarCliente: ['ADMIN', 'VENDAS', 'CAIXA'],
  alterarCliente: ['ADMIN', 'VENDAS'],
  inativarCliente: ['ADMIN'], // e reativar
  listarTodosClientes: ['ADMIN'], // e ver o CPF/CNPJ inteiro; os demais buscam com termo (LGPD, ClienteService)
  editarOs: ['ADMIN', 'VENDAS'], // abrir, editar, iniciar, aguardar peças e cancelar; o preço da peça é 'alterarPreco'
  finalizarOs: ['ADMIN', 'ESTOQUE', 'VENDAS'], // baixa as peças do estoque
  verAuditoria: ['ADMIN'],
};

export function podeAcessar(perfil: Perfil, tela: Tela): boolean {
  return TELAS[tela].includes(perfil);
}

export function pode(perfil: Perfil, acao: Acao): boolean {
  return ACOES[acao].includes(perfil);
}

/** Para onde vai depois do login. */
export function telaInicial(perfil: Perfil): Tela {
  return perfil === 'ESTOQUE' ? 'produtos' : 'venda';
}
