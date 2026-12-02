import type { StatusVenda } from '../../api/tipos';

/** Campos do filtro, como texto; datas no formato do input date (aaaa-mm-dd). */
export interface FiltroVendas {
  de: string;
  ate: string;
  numero: string;
  status: StatusVenda | '';
  operador: string;
  caixaId: string;
}

/** Data local (não UTC: às 22h no Brasil o toISOString já é amanhã). */
export function dataIso(d: Date): string {
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const dd = String(d.getDate()).padStart(2, '0');
  return `${d.getFullYear()}-${mm}-${dd}`;
}

/** Padrão: as vendas de hoje. */
export function filtroInicial(hoje: Date, caixaId = ''): FiltroVendas {
  const dia = dataIso(hoje);
  // vindo do caixa, o período não limita: o caixa pode ter sido aberto ontem
  return caixaId
    ? { de: '', ate: '', numero: '', status: '', operador: '', caixaId }
    : { de: dia, ate: dia, numero: '', status: '', operador: '', caixaId: '' };
}

/** Mensagem do primeiro problema do filtro, ou null. A API confere de novo (400). */
export function erroFiltro(f: FiltroVendas): string | null {
  if (f.numero.trim() && !/^\d+$/.test(f.numero.trim())) return 'O número da venda tem só dígitos.';
  if (f.de && f.ate && f.de > f.ate) return 'A data inicial deve ser anterior ou igual à final.';
  return null;
}

/** Parâmetros do GET /api/vendas; campos vazios ficam de fora. */
export function paramsVendas(f: FiltroVendas, pagina: number, tamanho = 20): URLSearchParams {
  const p = new URLSearchParams({ page: String(pagina), size: String(tamanho) });
  if (f.de) p.set('de', f.de);
  if (f.ate) p.set('ate', f.ate);
  if (f.numero.trim()) p.set('numero', f.numero.trim());
  if (f.status) p.set('status', f.status);
  if (f.operador.trim()) p.set('operador', f.operador.trim());
  if (f.caixaId.trim()) p.set('caixaId', f.caixaId.trim());
  return p;
}
