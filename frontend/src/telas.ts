import { podeAcessar, type Tela } from './auth/permissoes';
import type { Perfil } from './api/tipos';

/** Ordem do menu. */
export const TELAS: readonly { tela: Tela; caminho: string; titulo: string }[] = [
  { tela: 'venda', caminho: '/venda', titulo: 'Venda' },
  { tela: 'caixa', caminho: '/caixa', titulo: 'Caixa' },
  { tela: 'vendas', caminho: '/vendas', titulo: 'Vendas' },
  { tela: 'clientes', caminho: '/clientes', titulo: 'Clientes' },
  { tela: 'produtos', caminho: '/produtos', titulo: 'Produtos' },
  { tela: 'ordens', caminho: '/ordens-servico', titulo: 'Ordens de serviço' },
  { tela: 'relatorios', caminho: '/relatorios', titulo: 'Relatórios' },
  { tela: 'usuarios', caminho: '/usuarios', titulo: 'Usuários' },
  { tela: 'auditoria', caminho: '/auditoria', titulo: 'Auditoria' },
];

export function caminhoDe(tela: Tela): string {
  return TELAS.find((t) => t.tela === tela)?.caminho ?? '/';
}

/** O caminho pedido antes do login, se o perfil acessa; senão null. */
export function caminhoPermitido(caminho: string | undefined, perfil: Perfil): string | null {
  const alvo = TELAS.find((t) => t.caminho === caminho);
  return alvo && podeAcessar(perfil, alvo.tela) ? alvo.caminho : null;
}
