/** O que o operador digita (ou o leitor manda) no campo de código, e os campos de desconto. */
import { lerDinheiro } from '../../util/dinheiro';

export interface Entrada {
  termo: string;
  /** texto antes do "*" (multiplicador), se houver */
  quantidade: string | null;
}

/** "5*7891234567895" → quantidade "5" e termo; "parafuso" → só termo. null se não houver termo. */
export function lerEntrada(texto: string): Entrada | null {
  const t = texto.trim();
  const estrela = t.indexOf('*');
  if (estrela < 0) return t ? { termo: t, quantidade: null } : null;
  const quantidade = t.slice(0, estrela).trim();
  const termo = t.slice(estrela + 1).trim();
  return termo ? { termo, quantidade: quantidade || null } : null;
}

/** O leitor manda só dígitos: de 8 a 14 é código de barras (EAN-8 a GTIN-14). */
export function ehCodigoBarras(termo: string): boolean {
  return /^\d{8,14}$/.test(termo);
}

/**
 * Desconto em reais ("5", "5,50") ou em % do valor ("10%", "2,5%"), em centavos.
 * O % é arredondado meio para cima. Vazio = 0. null se inválido ou acima de 100%.
 */
export function lerDesconto(texto: string, baseCentavos: number): number | null {
  const t = texto.trim();
  if (t === '') return 0;
  if (!t.endsWith('%')) return lerDinheiro(t);

  const m = /^(\d{1,3})(?:[,.](\d{1,2}))?\s*%$/.exec(t);
  if (!m) return null;
  const centesimos = Number(m[1]) * 100 + Number((m[2] ?? '').padEnd(2, '0')); // 10,5% → 1050
  if (centesimos > 10_000) return null;
  return Number((BigInt(baseCentavos) * BigInt(centesimos) + 5_000n) / 10_000n);
}
