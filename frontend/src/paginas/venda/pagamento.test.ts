import { describe, expect, it } from 'vitest';
import { adicionarPagamento, situacao, type PagamentoTela } from './pagamento';

describe('adicionarPagamento', () => {
  it('a mesma forma soma na linha existente (um pagamento só em dinheiro)', () => {
    let p: PagamentoTela[] = [];
    p = adicionarPagamento(p, 'DINHEIRO', 5000);
    p = adicionarPagamento(p, 'PIX', 1000);
    p = adicionarPagamento(p, 'DINHEIRO', 2000);
    expect(p).toEqual([
      { forma: 'DINHEIRO', valor: 7000 },
      { forma: 'PIX', valor: 1000 },
    ]);
  });

  it('ignora valor zero', () => {
    expect(adicionarPagamento([], 'PIX', 0)).toEqual([]);
  });
});

describe('situacao', () => {
  it('falta enquanto não cobre o total', () => {
    expect(situacao(10000, [{ forma: 'PIX', valor: 3000 }])).toMatchObject({
      pago: 3000, falta: 7000, troco: 0, pronto: false, problemas: [],
    });
  });

  it('misto com troco só do dinheiro (cenário 1)', () => {
    const s = situacao(10000, [
      { forma: 'DEBITO', valor: 4000 },
      { forma: 'DINHEIRO', valor: 10000 },
    ]);
    expect(s).toMatchObject({ pago: 14000, falta: 0, troco: 4000, pronto: true, problemas: [] });
  });

  it('valor exato em cartão: pronto, sem troco', () => {
    expect(situacao(10000, [{ forma: 'CREDITO', valor: 10000 }])).toMatchObject({ troco: 0, pronto: true });
  });

  it('PIX e cartão acima do total são recusados', () => {
    const s = situacao(10000, [{ forma: 'PIX', valor: 12000 }]);
    expect(s.pronto).toBe(false);
    expect(s.troco).toBe(0);
    expect(s.problemas).toEqual(['PIX e cartão passam do total: troco só em dinheiro.']);
  });

  it('dinheiro desnecessário quando cartão já cobre o total', () => {
    const s = situacao(10000, [
      { forma: 'DEBITO', valor: 10000 },
      { forma: 'DINHEIRO', valor: 500 },
    ]);
    expect(s.pronto).toBe(false);
    expect(s.problemas).toEqual(['PIX e cartão já cobrem o total: retire o dinheiro.']);
  });

  it('sem pagamento não está pronto', () => {
    expect(situacao(10000, []).pronto).toBe(false);
  });
});
