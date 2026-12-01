/**
 * Pagamento misto, com as regras de Venda.receber na API (centavos):
 * - a soma cobre o total; troco só sai do dinheiro;
 * - PIX e cartões não passam do total; se já o cobrem, não cabe dinheiro;
 * - um pagamento só em dinheiro (aqui, a mesma forma sempre soma na mesma linha).
 */
import type { FormaPagamento } from '../../api/tipos';

export interface PagamentoTela {
  forma: FormaPagamento;
  /** em dinheiro, o que o cliente entregou */
  valor: number;
}

export const FORMAS: readonly { forma: FormaPagamento; tecla: string; nome: string }[] = [
  { forma: 'DINHEIRO', tecla: '1', nome: 'Dinheiro' },
  { forma: 'PIX', tecla: '2', nome: 'PIX' },
  { forma: 'DEBITO', tecla: '3', nome: 'Débito' },
  { forma: 'CREDITO', tecla: '4', nome: 'Crédito' },
];

export function nomeDaForma(forma: FormaPagamento): string {
  return FORMAS.find((f) => f.forma === forma)?.nome ?? forma;
}

/** Inclui o pagamento; a mesma forma soma na linha existente. Valor ≤ 0 é ignorado. */
export function adicionarPagamento(pagamentos: PagamentoTela[], forma: FormaPagamento, valor: number): PagamentoTela[] {
  if (valor <= 0) return pagamentos;
  const i = pagamentos.findIndex((p) => p.forma === forma);
  if (i < 0) return [...pagamentos, { forma, valor }];
  return pagamentos.map((p, j) => (j === i ? { ...p, valor: p.valor + valor } : p));
}

export interface SituacaoPagamento {
  pago: number;
  /** quanto ainda falta pagar */
  falta: number;
  troco: number;
  /** o que a API recusaria */
  problemas: string[];
  /** pode finalizar */
  pronto: boolean;
}

export function situacao(total: number, pagamentos: PagamentoTela[]): SituacaoPagamento {
  const dinheiro = pagamentos.filter((p) => p.forma === 'DINHEIRO').reduce((s, p) => s + p.valor, 0);
  const naoDinheiro = pagamentos.filter((p) => p.forma !== 'DINHEIRO').reduce((s, p) => s + p.valor, 0);
  const pago = dinheiro + naoDinheiro;
  const falta = Math.max(0, total - pago);
  const problemas: string[] = [];

  if (naoDinheiro > total) {
    problemas.push('PIX e cartão passam do total: troco só em dinheiro.');
  } else if (dinheiro > 0 && naoDinheiro === total) {
    problemas.push('PIX e cartão já cobrem o total: retire o dinheiro.');
  }
  const troco = problemas.length === 0 && pago > total ? pago - total : 0;
  const pronto = pagamentos.length > 0 && falta === 0 && problemas.length === 0;
  return { pago, falta, troco, problemas, pronto };
}
