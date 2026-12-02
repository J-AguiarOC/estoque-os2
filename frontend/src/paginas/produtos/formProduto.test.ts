import { describe, expect, it } from 'vitest';
import type { Produto } from '../../api/tipos';
import { formDeProduto, validarMovimento, validarProduto, type FormProduto } from './formProduto';

const valido: FormProduto = {
  sku: ' par-10 ',
  nome: ' Parafuso 10 mm ',
  descricao: '',
  precoCusto: '0,35',
  precoVenda: '1.234,50',
  estoqueMinimo: '50',
  unidade: 'UN',
  codigoBarras: '2000000000015',
};

describe('validarProduto', () => {
  it('monta o pedido com números da API e textos aparados', () => {
    const { req, erros } = validarProduto(valido);
    expect(erros).toEqual({});
    expect(req).toEqual({
      sku: 'par-10',
      nome: 'Parafuso 10 mm',
      descricao: null,
      precoCusto: 0.35,
      precoVenda: 1234.5,
      estoqueMinimo: 50,
      unidade: 'UN',
      codigoBarras: '2000000000015',
    });
  });

  it('estoque mínimo vazio ou zero vale 0; fração só em unidade fracionável', () => {
    expect(validarProduto({ ...valido, estoqueMinimo: '' }).req?.estoqueMinimo).toBe(0);
    expect(validarProduto({ ...valido, estoqueMinimo: '0,0' }).req?.estoqueMinimo).toBe(0);
    expect(validarProduto({ ...valido, estoqueMinimo: '1,5' }).erros.estoqueMinimo).toMatch(/inteiro/);
    expect(validarProduto({ ...valido, unidade: 'M', estoqueMinimo: '1,5' }).req?.estoqueMinimo).toBe(1.5);
  });

  it('código de barras vazio vai como "" (remove o atual); inválido é recusado', () => {
    expect(validarProduto({ ...valido, codigoBarras: ' ' }).req?.codigoBarras).toBe('');
    expect(validarProduto({ ...valido, codigoBarras: '123' }).erros.codigoBarras).toBeDefined();
    expect(validarProduto({ ...valido, codigoBarras: '789ABC12' }).erros.codigoBarras).toBeDefined();
  });

  it('aponta cada campo inválido e não monta o pedido', () => {
    const { req, erros } = validarProduto({ ...valido, sku: '', nome: ' ', precoCusto: 'abc', precoVenda: '' });
    expect(req).toBeNull();
    expect(Object.keys(erros).sort()).toEqual(['nome', 'precoCusto', 'precoVenda', 'sku']);
  });
});

describe('formDeProduto', () => {
  it('converte o produto da API para o texto dos campos, e volta igual', () => {
    const p: Produto = {
      id: 1, sku: 'FIO-1', nome: 'Fio', descricao: null, precoCusto: 20, precoVenda: 40.5, unidade: 'KG',
      codigoBarras: null, quantidadeEstoque: 3, estoqueMinimo: 0.25, abaixoDoMinimo: false, ativo: true,
    };
    const f = formDeProduto(p);
    expect(f).toMatchObject({ precoCusto: '20,00', precoVenda: '40,50', estoqueMinimo: '0,25', codigoBarras: '' });
    expect(validarProduto(f).req).toMatchObject({ precoCusto: 20, precoVenda: 40.5, estoqueMinimo: 0.25 });
  });
});

describe('validarMovimento', () => {
  it('preço vazio fica de fora (a API usa custo ou preço de venda)', () => {
    expect(validarMovimento({ tipo: 'ENTRADA', quantidade: '10', preco: '', observacao: ' NF 123 ' }, 'UN').req).toEqual({
      tipo: 'ENTRADA',
      quantidade: 10,
      observacao: 'NF 123',
    });
  });

  it('respeita a unidade do produto', () => {
    expect(validarMovimento({ tipo: 'SAIDA', quantidade: '1,5', preco: '', observacao: '' }, 'UN').erros.quantidade).toBeDefined();
    expect(validarMovimento({ tipo: 'SAIDA', quantidade: '1,5', preco: '2,00', observacao: '' }, 'KG').req).toEqual({
      tipo: 'SAIDA',
      quantidade: 1.5,
      precoUnitario: 2,
    });
    expect(validarMovimento({ tipo: 'ENTRADA', quantidade: '0', preco: '', observacao: '' }, 'KG').req).toBeNull();
  });
});
