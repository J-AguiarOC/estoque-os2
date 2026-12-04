import { describe, expect, it } from 'vitest';
import type { Carrinho } from './carrinho';
import { CARRINHO_VAZIO } from './carrinho';
import { chaveDoPedido, gerarChave, montarPedido } from './pedido';

const carrinho: Carrinho = {
  ...CARRINHO_VAZIO,
  itens: [
    { produtoId: 1, sku: 'PAR-1', nome: 'Parafuso', unidade: 'UN', precoTabela: 35, preco: 35, quantidade: 3000, desconto: 0 },
    { produtoId: 2, sku: 'FIO-1', nome: 'Fio', unidade: 'M', precoTabela: 499, preco: 450, quantidade: 1500, desconto: 25 },
  ],
  descontoVenda: 100,
};

describe('montarPedido', () => {
  it('manda preço só quando difere da tabela e descontos só quando há', () => {
    expect(montarPedido(carrinho, [{ forma: 'DINHEIRO', valor: 2000 }])).toEqual({
      itens: [
        { produtoId: 1, quantidade: 3 },
        { produtoId: 2, quantidade: 1.5, precoUnitario: 4.5, desconto: 0.25 },
      ],
      desconto: 1,
      pagamentos: [{ forma: 'DINHEIRO', valor: 20 }],
    });
  });

  it('manda o cliente só quando identificado', () => {
    expect(montarPedido(carrinho, [])).not.toHaveProperty('clienteId');
    expect(montarPedido({ ...carrinho, cliente: { id: 7, nome: 'Maria' } }, [])).toMatchObject({ clienteId: 7 });
  });

  it('trocar o cliente muda o pedido, então a chave de idempotência é outra', () => {
    const comMaria = montarPedido({ ...carrinho, cliente: { id: 7, nome: 'Maria' } }, []);
    const semCliente = montarPedido(carrinho, []);
    const primeira = chaveDoPedido(null, semCliente, () => 'k1');
    expect(chaveDoPedido(primeira, comMaria, () => 'k2').chave).toBe('k2');
  });

  it('sem desconto da venda, o campo não vai', () => {
    expect(montarPedido({ ...carrinho, descontoVenda: 0 }, [])).not.toHaveProperty('desconto');
  });
});

describe('chaveDoPedido', () => {
  const gerar = (() => {
    let n = 0;
    return () => `chave-${++n}`;
  })();

  it('o mesmo pedido mantém a chave (reenvio); outro pedido ganha chave nova', () => {
    const pedido = montarPedido(carrinho, [{ forma: 'PIX', valor: 952 }]);
    const primeira = chaveDoPedido(null, pedido, gerar);
    expect(chaveDoPedido(primeira, montarPedido(carrinho, [{ forma: 'PIX', valor: 952 }]), gerar)).toBe(primeira);

    const outro = montarPedido(carrinho, [{ forma: 'DEBITO', valor: 952 }]);
    const segunda = chaveDoPedido(primeira, outro, gerar);
    expect(segunda.chave).not.toBe(primeira.chave);
  });

  it('a chave gerada serve à API (8 a 64 caracteres, letras e números)', () => {
    const chave = gerarChave();
    expect(chave).toMatch(/^[0-9a-f]{32}$/);
    expect(gerarChave()).not.toBe(chave);
  });
});
