import { describe, expect, it } from 'vitest';
import type { ItemVenda, VendaResponse } from '../../api/tipos';
import { erroMotivo, formasPagas, montarDevolucao, podeDevolver, restante } from './devolucao';
import { dataIso, erroFiltro, filtroInicial, paramsVendas } from './filtro';

describe('filtro do histórico', () => {
  it('usa a data local, não a UTC', () => {
    expect(dataIso(new Date(2026, 11, 2, 23, 30))).toBe('2026-12-02');
    expect(dataIso(new Date(2026, 0, 5))).toBe('2026-01-05');
  });

  it('começa nas vendas de hoje; vindo de um caixa, sem período', () => {
    expect(filtroInicial(new Date(2026, 11, 2))).toMatchObject({ de: '2026-12-02', ate: '2026-12-02', caixaId: '' });
    expect(filtroInicial(new Date(2026, 11, 2), '7')).toMatchObject({ de: '', ate: '', caixaId: '7' });
  });

  it('só manda o que foi preenchido', () => {
    const f = { ...filtroInicial(new Date(2026, 11, 2)), numero: ' 15 ', operador: '' };
    expect(paramsVendas(f, 2).toString()).toBe('page=2&size=20&de=2026-12-02&ate=2026-12-02&numero=15');
  });

  it('aponta número com letras e período invertido', () => {
    const base = filtroInicial(new Date(2026, 11, 2));
    expect(erroFiltro(base)).toBeNull();
    expect(erroFiltro({ ...base, numero: '12a' })).toMatch(/dígitos/);
    expect(erroFiltro({ ...base, de: '2026-12-03' })).toMatch(/anterior/);
  });
});

const item = (produtoId: number, quantidade: number, devolvida = 0, unidade: ItemVenda['unidade'] = 'UN'): ItemVenda => ({
  produtoId, sku: `P${produtoId}`, nome: `Produto ${produtoId}`, unidade, quantidade, precoTabela: 10, precoUnitario: 10,
  subtotal: 10 * quantidade, desconto: 0, total: 10 * quantidade, quantidadeDevolvida: devolvida, valorDevolvido: 0,
});

const venda = (over: Partial<VendaResponse> = {}): VendaResponse => ({
  id: 1, numero: 1, caixaId: 1, operador: 'op1', clienteId: null, clienteNome: null, status: 'CONCLUIDA', dataHora: '2026-12-02T10:00:00', subtotal: 50,
  descontoItens: 0, descontoVenda: 0, total: 50, troco: 0, valorDevolvido: 0,
  itens: [item(1, 3, 1), item(2, 1.5, 0, 'KG')],
  pagamentos: [{ forma: 'PIX', valor: 20, valorRecebido: 20 }, { forma: 'DINHEIRO', valor: 25, valorRecebido: 30 }, { forma: 'PIX', valor: 5, valorRecebido: 5 }],
  devolucoes: [],
  ...over,
});

describe('devolução', () => {
  it('restante desconta o que já voltou', () => {
    expect(restante(item(1, 3, 1))).toBe(2000);
  });

  it('só venda concluída com algo a devolver', () => {
    expect(podeDevolver(venda())).toBe(true);
    expect(podeDevolver(venda({ status: 'CANCELADA' }))).toBe(false);
    expect(podeDevolver(venda({ itens: [item(1, 2, 2)] }))).toBe(false);
  });

  it('formas pagas sem repetir', () => {
    expect(formasPagas(venda())).toEqual(['PIX', 'DINHEIRO']);
  });

  it('monta só os itens com quantidade, e os reembolsos preenchidos', () => {
    const { req, erros } = montarDevolucao(venda(), { 1: '2', 2: '' }, ' defeito ', { PIX: '10,00', DINHEIRO: '' });
    expect(erros).toEqual({});
    expect(req).toEqual({ motivo: 'defeito', itens: [{ produtoId: 1, quantidade: 2 }], reembolsos: [{ forma: 'PIX', valor: 10 }] });
  });

  it('sem reembolso digitado, deixa a API decidir', () => {
    expect(montarDevolucao(venda(), { 2: '0,5' }, 'troca', {}).req).toEqual({ motivo: 'troca', itens: [{ produtoId: 2, quantidade: 0.5 }] });
  });

  it('recusa passar do restante, fração em UN, nenhum item e motivo vazio', () => {
    expect(montarDevolucao(venda(), { 1: '3' }, 'x', {}).erros['item.1']).toMatch(/No máximo 2 UN/);
    expect(montarDevolucao(venda(), { 1: '1,5' }, 'x', {}).erros['item.1']).toMatch(/inválida/);
    expect(montarDevolucao(venda(), {}, 'x', {}).erros.itens).toBeDefined();
    expect(montarDevolucao(venda(), { 1: '1' }, ' ', {}).erros.motivo).toBeDefined();
    expect(erroMotivo('  ')).toMatch(/motivo/);
    expect(erroMotivo('cliente desistiu')).toBeNull();
  });
});
