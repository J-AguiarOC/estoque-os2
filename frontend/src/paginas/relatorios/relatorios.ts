/**
 * Regras da tela de relatórios, sem React: abas por perfil, período, parâmetros e nome do CSV.
 * Quem vê o quê espelha o SecurityConfig (só conforto: a API barra e filtra por perfil).
 */
import type { Perfil } from '../../api/tipos';
import { dataIso } from '../vendas/filtro';

export type Aba = 'vendas' | 'produtos' | 'devolucoes' | 'caixas' | 'estoque' | 'curva';

export const ABAS: readonly { aba: Aba; titulo: string; perfis: readonly Perfil[] }[] = [
  // relatórios de vendas: o CAIXA recebe só os próprios dados (escopo, seção 5)
  { aba: 'vendas', titulo: 'Vendas', perfis: ['ADMIN', 'VENDAS', 'CAIXA'] },
  { aba: 'produtos', titulo: 'Mais vendidos', perfis: ['ADMIN', 'VENDAS', 'CAIXA'] },
  { aba: 'devolucoes', titulo: 'Cancelamentos e devoluções', perfis: ['ADMIN', 'VENDAS', 'CAIXA'] },
  { aba: 'caixas', titulo: 'Fechamentos de caixa', perfis: ['ADMIN', 'VENDAS', 'CAIXA'] },
  // relatórios de estoque: baixo estoque também para VENDAS; valor e Curva ABC, ADMIN e ESTOQUE
  { aba: 'estoque', titulo: 'Estoque', perfis: ['ADMIN', 'ESTOQUE', 'VENDAS'] },
  { aba: 'curva', titulo: 'Curva ABC', perfis: ['ADMIN', 'ESTOQUE'] },
];

export function abasDo(perfil: Perfil): Aba[] {
  return ABAS.filter((a) => a.perfis.includes(perfil)).map((a) => a.aba);
}

/** O valor do estoque mostra custo: só ADMIN e ESTOQUE (o VENDAS vê só o baixo estoque). */
export function veValorDoEstoque(perfil: Perfil): boolean {
  return perfil === 'ADMIN' || perfil === 'ESTOQUE';
}

/** A aba de estoque é uma foto de agora: não usa período. */
export function usaPeriodo(aba: Aba): boolean {
  return aba !== 'estoque';
}

/** Só os relatórios de vendas filtram por operador (e só para quem vê todos). */
export function usaOperador(aba: Aba): boolean {
  return aba === 'vendas' || aba === 'produtos' || aba === 'devolucoes' || aba === 'caixas';
}

/** Datas no formato do input date (aaaa-mm-dd); operador vazio = todos. */
export interface FiltroRelatorio {
  de: string;
  ate: string;
  operador: string;
}

export type Atalho = 'hoje' | 'ontem' | 'semana' | 'mes' | 'mesPassado';

export const ATALHOS: readonly { atalho: Atalho; titulo: string }[] = [
  { atalho: 'hoje', titulo: 'Hoje' },
  { atalho: 'ontem', titulo: 'Ontem' },
  { atalho: 'semana', titulo: '7 dias' },
  { atalho: 'mes', titulo: 'Este mês' },
  { atalho: 'mesPassado', titulo: 'Mês passado' },
];

/** Período de um atalho, em dias inteiros e na data local. "7 dias" inclui hoje. */
export function periodo(atalho: Atalho, hoje: Date): { de: string; ate: string } {
  const a = hoje.getFullYear();
  const m = hoje.getMonth();
  const d = hoje.getDate();
  switch (atalho) {
    case 'hoje':
      return { de: dataIso(hoje), ate: dataIso(hoje) };
    case 'ontem': {
      const ontem = dataIso(new Date(a, m, d - 1));
      return { de: ontem, ate: ontem };
    }
    case 'semana':
      return { de: dataIso(new Date(a, m, d - 6)), ate: dataIso(hoje) };
    case 'mes':
      return { de: dataIso(new Date(a, m, 1)), ate: dataIso(hoje) };
    case 'mesPassado':
      // dia 0 do mês atual = último dia do mês anterior
      return { de: dataIso(new Date(a, m - 1, 1)), ate: dataIso(new Date(a, m, 0)) };
  }
}

export function filtroInicial(hoje: Date): FiltroRelatorio {
  return { ...periodo('hoje', hoje), operador: '' };
}

/** Qual atalho corresponde ao período (para marcar o botão), ou null. */
export function atalhoAtivo(f: FiltroRelatorio, hoje: Date): Atalho | null {
  return ATALHOS.find(({ atalho }) => {
    const p = periodo(atalho, hoje);
    return p.de === f.de && p.ate === f.ate;
  })?.atalho ?? null;
}

/** Mensagem do problema do período, ou null. A API confere de novo (400). */
export function erroPeriodo(f: FiltroRelatorio): string | null {
  if (!f.de || !f.ate) return 'Informe as duas datas do período.';
  if (f.de > f.ate) return 'A data inicial deve ser anterior ou igual à final.';
  return null;
}

/** Parâmetros dos relatórios de vendas; o operador só vai se quem pede vê todos. */
export function paramsRelatorio(f: FiltroRelatorio, veTodos: boolean): URLSearchParams {
  const p = new URLSearchParams({ de: f.de, ate: f.ate });
  if (veTodos && f.operador.trim()) p.set('operador', f.operador.trim());
  return p;
}

/** Mesmo nome que a API sugere: vendas-por-forma_2026-12-01_2026-12-31.csv (com o operador, se houver). */
export function nomeCsv(base: string, f: FiltroRelatorio, veTodos: boolean): string {
  const operador = veTodos && f.operador.trim() ? `_${f.operador.trim().replace(/[^\w.-]/g, '')}` : '';
  return `${base}${operador}_${f.de}_${f.ate}.csv`;
}

/** "2026-12-02" → "02/12/2026" sem passar por Date (new Date('2026-12-02') é UTC e vira o dia anterior). */
export function formatarDia(iso: string): string {
  const [a, m, d] = iso.split('-');
  return `${d}/${m}/${a}`;
}

/** "02/12/2026 a 08/12/2026", ou um dia só. */
export function descreverPeriodo(de: string, ate: string): string {
  return de === ate ? formatarDia(de) : `${formatarDia(de)} a ${formatarDia(ate)}`;
}
