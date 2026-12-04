import { describe, expect, it } from 'vitest';
import type { Produto } from '../../api/tipos';
import { CARRINHO_VAZIO, carrinhoReducer, resumir, type AcaoCarrinho, type Carrinho } from './carrinho';

function produto(id: number, sku: string, preco: number, unidade: Produto['unidade'] = 'UN'): Produto {
  return {
    id, sku, nome: `Produto ${sku}`, descricao: null, precoVenda: preco, unidade, codigoBarras: null,
    quantidadeEstoque: 100, estoqueMinimo: 0, abaixoDoMinimo: false, ativo: true,
  };
}

const PARAFUSO = produto(1, 'PAR-1', 0.35);
const FIO = produto(2, 'FIO-1', 4.99, 'M');
const PORCA = produto(3, 'POR-1', 0.2);

const aplicar = (...acoes: AcaoCarrinho[]): Carrinho => acoes.reduce(carrinhoReducer, CARRINHO_VAZIO);
const incluir = (p: Produto, quantidade: number): AcaoCarrinho => ({ tipo: 'incluir', produto: p, quantidade });

describe('incluir', () => {
  it('guarda o preço do cadastro em centavos e seleciona o item novo', () => {
    const c = aplicar(incluir(PARAFUSO, 2000), incluir(FIO, 1500));
    expect(c.itens.map((i) => [i.sku, i.quantidade, i.preco, i.precoTabela])).toEqual([
      ['PAR-1', 2000, 35, 35],
      ['FIO-1', 1500, 499, 499],
    ]);
    expect(c.selecionado).toBe(1);
  });

  it('o mesmo produto lido de novo soma na linha existente e a seleciona', () => {
    const c = aplicar(incluir(PARAFUSO, 1000), incluir(FIO, 1000), incluir(PARAFUSO, 1000));
    expect(c.itens).toHaveLength(2);
    expect(c.itens[0]!.quantidade).toBe(2000);
    expect(c.selecionado).toBe(0);
  });
});

describe('edição', () => {
  it('altera quantidade, preço e descontos; recusa valores negativos e quantidade zero', () => {
    let c = aplicar(incluir(PARAFUSO, 1000));
    c = carrinhoReducer(c, { tipo: 'quantidade', indice: 0, quantidade: 10000 });
    c = carrinhoReducer(c, { tipo: 'preco', indice: 0, preco: 30 });
    c = carrinhoReducer(c, { tipo: 'descontoItem', indice: 0, desconto: 50 });
    c = carrinhoReducer(c, { tipo: 'descontoVenda', desconto: 10 });
    expect(c.itens[0]).toMatchObject({ quantidade: 10000, preco: 30, desconto: 50 });
    expect(c.descontoVenda).toBe(10);

    expect(carrinhoReducer(c, { tipo: 'quantidade', indice: 0, quantidade: 0 })).toBe(c);
    expect(carrinhoReducer(c, { tipo: 'descontoItem', indice: 0, desconto: -1 })).toBe(c);
    expect(carrinhoReducer(c, { tipo: 'quantidade', indice: 5, quantidade: 1000 })).toBe(c);
  });
});

describe('remover e desfazer', () => {
  it('Esc remove o selecionado e o Ctrl+Z o devolve na mesma posição', () => {
    let c = aplicar(incluir(PARAFUSO, 1000), incluir(FIO, 1000), incluir(PORCA, 1000));
    c = carrinhoReducer(c, { tipo: 'remover', indice: 1 });
    expect(c.itens.map((i) => i.sku)).toEqual(['PAR-1', 'POR-1']);
    expect(c.selecionado).toBe(1);

    c = carrinhoReducer(c, { tipo: 'desfazer' });
    expect(c.itens.map((i) => i.sku)).toEqual(['PAR-1', 'FIO-1', 'POR-1']);
    expect(c.selecionado).toBe(1);
    expect(c.removido).toBeNull();
    expect(carrinhoReducer(c, { tipo: 'desfazer' })).toBe(c);
  });

  it('remover o último deixa a seleção no anterior; sem itens, -1', () => {
    let c = aplicar(incluir(PARAFUSO, 1000), incluir(FIO, 1000));
    c = carrinhoReducer(c, { tipo: 'remover', indice: 1 });
    expect(c.selecionado).toBe(0);
    c = carrinhoReducer(c, { tipo: 'remover', indice: 0 });
    expect(c.selecionado).toBe(-1);
  });
});

describe('seleção', () => {
  it('↑ e ↓ andam sem sair da lista', () => {
    let c = aplicar(incluir(PARAFUSO, 1000), incluir(FIO, 1000), incluir(PORCA, 1000));
    c = carrinhoReducer(c, { tipo: 'mover', delta: 1 });
    expect(c.selecionado).toBe(2);
    c = carrinhoReducer(c, { tipo: 'mover', delta: -5 });
    expect(c.selecionado).toBe(0);
    c = carrinhoReducer(c, { tipo: 'selecionar', indice: 1 });
    expect(c.selecionado).toBe(1);
  });
});

describe('ajustar ao disponível', () => {
  it('usa o saldo das faltas e tira o que não tem nenhum', () => {
    const c = carrinhoReducer(aplicar(incluir(PARAFUSO, 5000), incluir(FIO, 3000), incluir(PORCA, 2000)), {
      tipo: 'ajustarAoDisponivel',
      faltas: [
        { produtoId: 1, sku: 'PAR-1', nome: '', unidade: 'UN', disponivel: 2, necessario: 5 },
        { produtoId: 3, sku: 'POR-1', nome: '', unidade: 'UN', disponivel: 0, necessario: 2 },
      ],
    });
    expect(c.itens.map((i) => [i.sku, i.quantidade])).toEqual([
      ['PAR-1', 2000],
      ['FIO-1', 3000],
    ]);
  });
});

describe('resumir (mesmas contas da API)', () => {
  it('subtotal com meio para cima, descontos e total', () => {
    let c = aplicar(incluir(PARAFUSO, 3000), incluir(FIO, 1255)); // 3 × 0,35 = 1,05; 1,255 × 4,99 = 6,26245 → 6,26
    c = carrinhoReducer(c, { tipo: 'descontoItem', indice: 1, desconto: 26 });
    c = carrinhoReducer(c, { tipo: 'descontoVenda', desconto: 5 });
    const r = resumir(c);
    expect(r.linhas).toEqual([
      { subtotal: 105, total: 105 },
      { subtotal: 626, total: 600 },
    ]);
    expect(r).toMatchObject({ subtotal: 731, descontoItens: 26, descontoVenda: 5, total: 700, problemas: [] });
  });

  it('aponta o que a API recusaria', () => {
    let c = aplicar(incluir(PARAFUSO, 1000));
    c = carrinhoReducer(c, { tipo: 'descontoItem', indice: 0, desconto: 36 });
    expect(resumir(c).problemas).toEqual(['Desconto de PAR-1 maior que o valor do item.']);

    c = carrinhoReducer(c, { tipo: 'descontoItem', indice: 0, desconto: 0 });
    c = carrinhoReducer(c, { tipo: 'descontoVenda', desconto: 36 });
    expect(resumir(c).problemas).toEqual(['Desconto da venda maior que o valor dos itens.']);

    c = carrinhoReducer(c, { tipo: 'descontoVenda', desconto: 35 });
    expect(resumir(c).problemas).toEqual(['O total da venda precisa ser maior que zero.']);
  });

  it('carrinho vazio não tem problema nem total', () => {
    expect(resumir(CARRINHO_VAZIO)).toMatchObject({ total: 0, problemas: [] });
  });
});

describe('cliente da venda (escopo 4.2)', () => {
  it('identifica, troca e remove o cliente sem mexer nos itens; limpar tira o cliente', () => {
    let c = aplicar(incluir(PARAFUSO, 1000), { tipo: 'cliente', cliente: { id: 7, nome: 'Maria' } });
    expect(c.cliente).toEqual({ id: 7, nome: 'Maria' });
    expect(c.itens).toHaveLength(1);
    c = carrinhoReducer(c, { tipo: 'cliente', cliente: null });
    expect(c.cliente).toBeNull();
    c = carrinhoReducer(carrinhoReducer(c, { tipo: 'cliente', cliente: { id: 8, nome: 'João' } }), { tipo: 'limpar' });
    expect(c).toEqual(CARRINHO_VAZIO);
  });
});

