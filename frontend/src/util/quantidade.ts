/**
 * Quantidade no navegador é inteiro em milésimos (3 casas, como Quantidade.de na API).
 * UN, CX, PCT e G só aceitam inteiros (UnidadeMedida no backend).
 */
import type { UnidadeMedida } from '../api/tipos';

const UNIDADES_INTEIRAS: ReadonlySet<UnidadeMedida> = new Set(['UN', 'CX', 'PCT', 'G']);

export function unidadeInteira(unidade: UnidadeMedida): boolean {
  return UNIDADES_INTEIRAS.has(unidade);
}

/** Número vindo da API para milésimos. */
export function paraMilesimos(quantidade: number): number {
  return Math.round(quantidade * 1000);
}

export function milesimosParaApi(milesimos: number): number {
  return milesimos / 1000;
}

/**
 * Lê a quantidade digitada ("2", "1,5", "0.250"), em milésimos; null se inválida para a unidade.
 * Recusa zero, negativo, mais de 3 casas e fração em unidade inteira.
 */
export function lerQuantidade(texto: string, unidade: UnidadeMedida): number | null {
  const t = texto.trim().replace(',', '.');
  if (!/^\d+(\.\d{1,3})?$/.test(t)) return null;
  const [inteiros = '0', decimais = ''] = t.split('.');
  const milesimos = Number(inteiros) * 1000 + Number(decimais.padEnd(3, '0'));
  if (milesimos <= 0 || !Number.isSafeInteger(milesimos)) return null;
  if (unidadeInteira(unidade) && milesimos % 1000 !== 0) return null;
  return milesimos;
}

/** preço × quantidade em centavos, arredondado meio para cima (HALF_UP de Dinheiro.de). */
export function subtotal(precoCentavos: number, milesimos: number): number {
  const produto = BigInt(precoCentavos) * BigInt(milesimos);
  return Number((produto + 500n) / 1000n);
}

const FORMATO = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 3 });
const EDICAO = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 3, useGrouping: false });

/** Texto para editar num campo: 1500 → "1,5"; 12000 → "12". */
export function quantidadeParaEdicao(milesimos: number): string {
  return EDICAO.format(milesimos / 1000);
}

/** "1,5 KG", "3 UN" */
export function formatarQuantidade(milesimos: number, unidade: UnidadeMedida): string {
  return `${FORMATO.format(milesimos / 1000)} ${unidade}`;
}
