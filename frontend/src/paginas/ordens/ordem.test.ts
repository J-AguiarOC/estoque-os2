import { describe, expect, it } from 'vitest';
import type { OrdemServico, Produto } from '../../api/tipos';
import {
  acoesDa,
  adicionarProduto,
  erroFiltroOrdens,
  errosDaApiNaOrdem,
  formDeOrdem,
  paramsOrdens,
  totalDaPrevia,
  validarOrdem,
  type FormOrdem,
} from './ordem';

const produto = (id: number, preco: number, unidade: Produto['unidade'] = 'UN'): Produto => ({
  id,
  sku: `P-${id}`,
  nome: `Produto ${id}`,
  descricao: null,
  precoVenda: preco,
  unidade,
  codigoBarras: null,
  quantidadeEstoque: 10,
  estoqueMinimo: 0,
  abaixoDoMinimo: false,
  ativo: true,
});

const os: OrdemServico = {
  id: 7,
  cliente: 'Maria',
  clienteId: 3,
  status: 'EM_ANDAMENTO',
  valorTotal: 150,
  dataAbertura: '2026-12-04T10:00:00',
  dataFechamento: null,
  descricaoProblema: 'Não liga',
  solucao: null,
  valorMaoDeObra: 50,
  valorPecas: 100,
  itens: [{ produtoId: 1, sku: 'P-1', produto: 'Produto 1', unidade: 'UN', quantidade: 2, precoUnitario: 50, subtotal: 100 }],
};

describe('ações por situação e perfil (espelho de StatusOrdemServico.podeIrPara)', () => {
  it('aberta: iniciar, editar e cancelar; ainda não finaliza', () => {
    expect(acoesDa('ABERTA', 'VENDAS')).toEqual(['editar', 'iniciar', 'cancelar']);
  });

  it('em andamento: aguardar peças ou finalizar', () => {
    expect(acoesDa('EM_ANDAMENTO', 'ADMIN')).toEqual(['editar', 'aguardar', 'finalizar', 'cancelar']);
  });

  it('aguardando peças: retomar ou finalizar', () => {
    expect(acoesDa('AGUARDANDO_PECAS', 'VENDAS')).toEqual(['editar', 'retomar', 'finalizar', 'cancelar']);
  });

  it('o ESTOQUE só finaliza; o CAIXA nada', () => {
    expect(acoesDa('EM_ANDAMENTO', 'ESTOQUE')).toEqual(['finalizar']);
    expect(acoesDa('ABERTA', 'ESTOQUE')).toEqual([]);
    expect(acoesDa('EM_ANDAMENTO', 'CAIXA')).toEqual([]);
  });

  it('encerrada não muda mais', () => {
    expect(acoesDa('FINALIZADA', 'ADMIN')).toEqual([]);
    expect(acoesDa('CANCELADA', 'ADMIN')).toEqual([]);
  });
});

describe('formulário da OS', () => {
  it('nova OS começa vazia, com cliente avulso', () => {
    const f = formDeOrdem();
    expect(f).toMatchObject({ clienteId: null, cliente: '', itens: [] });
  });

  it('OS existente: o preço base do item é o gravado', () => {
    const f = formDeOrdem(os);
    expect(f.clienteId).toBe(3);
    expect(f.clienteNome).toBe('Maria');
    expect(f.maoDeObra).toBe('50,00');
    expect(f.itens[0]).toMatchObject({ produtoId: 1, quantidade: '2', preco: '50,00', precoBase: 5000 });
  });

  it('adicionar produto usa o preço do cadastro e não repete o produto', () => {
    let f = adicionarProduto(formDeOrdem(), produto(1, 12.5));
    f = adicionarProduto(f, produto(1, 12.5));
    expect(f.itens).toHaveLength(1);
    expect(f.itens[0]).toMatchObject({ quantidade: '1', preco: '12,50', precoBase: 1250 });
  });

  it('prévia do total: mão de obra + peças, em centavos, ignorando o que é inválido', () => {
    let f: FormOrdem = { ...adicionarProduto(adicionarProduto(formDeOrdem(), produto(1, 10)), produto(2, 3.33, 'KG')), maoDeObra: '40' };
    f = { ...f, itens: [{ ...f.itens[0]!, quantidade: '2' }, { ...f.itens[1]!, quantidade: '1,5' }] };
    expect(totalDaPrevia(f)).toBe(4000 + 2000 + 500); // 1,5 x 3,33 = 4,995 → 5,00
    f = { ...f, itens: [{ ...f.itens[0]!, quantidade: 'x' }, f.itens[1]!] };
    expect(totalDaPrevia(f)).toBe(4500);
  });
});

describe('peça removida e incluída de novo', () => {
  it('mostra o preço do cadastro e o manda no pedido, porque a API ainda tem o gravado', () => {
    const f = formDeOrdem(os); // P-1 gravado a 50,00
    const sem = { ...f, itens: [] };
    const de_novo = adicionarProduto(sem, produto(1, 80));
    expect(de_novo.itens[0]).toMatchObject({ preco: '80,00', precoBase: 5000 });
    expect(validarOrdem(de_novo).req?.itens).toEqual([{ produtoId: 1, quantidade: 1, precoUnitario: 80 }]);
  });
});

describe('erros da API por item', () => {
  it('itens[i].campo vira o campo da linha do produto; o resto fica em itens', () => {
    let f = adicionarProduto(adicionarProduto(formDeOrdem(), produto(4, 1)), produto(9, 1));
    f = { ...f, cliente: 'Zé' };
    expect(
      errosDaApiNaOrdem({ 'itens[1].quantidade': 'deve ser <= 1000000', 'itens[0].precoUnitario': 'inválido', 'itens': 'muitos', cliente: 'x' }, f),
    ).toEqual({ 'quantidade.9': 'deve ser <= 1000000', 'preco.4': 'inválido', itens: 'muitos', cliente: 'x' });
  });
});

describe('validarOrdem', () => {
  it('quantidade acima de 1.000.000 é recusada na tela', () => {
    let f = adicionarProduto({ ...formDeOrdem(), cliente: 'Zé' }, produto(1, 1));
    f = { ...f, itens: [{ ...f.itens[0]!, quantidade: '2000000' }] };
    expect(validarOrdem(f).erros['quantidade.1']).toBe('No máximo 1.000.000');
  });

  it('cliente avulso é obrigatório; com o cadastro, vai só o id', () => {
    expect(validarOrdem(formDeOrdem()).erros.cliente).toBeTruthy();
    const { req } = validarOrdem({ ...formDeOrdem(), clienteId: 9, clienteNome: 'Ana' });
    expect(req).toEqual({ clienteId: 9, itens: [] });
  });

  it('não manda o preço quando igual ao base (a API mantém o gravado ou usa o do cadastro)', () => {
    const { req } = validarOrdem(formDeOrdem(os));
    expect(req).toEqual({
      clienteId: 3,
      descricaoProblema: 'Não liga',
      valorMaoDeObra: 50,
      itens: [{ produtoId: 1, quantidade: 2 }],
    });
  });

  it('preço mudado vai no pedido (a API aceita só do ADMIN)', () => {
    const f = formDeOrdem(os);
    const { req } = validarOrdem({ ...f, itens: [{ ...f.itens[0]!, preco: '45' }] });
    expect(req?.itens).toEqual([{ produtoId: 1, quantidade: 2, precoUnitario: 45 }]);
  });

  it('quantidade inválida para a unidade e preço inválido ficam no item', () => {
    let f = adicionarProduto({ ...formDeOrdem(), cliente: 'Zé' }, produto(1, 10));
    f = { ...f, itens: [{ ...f.itens[0]!, quantidade: '1,5', preco: 'abc' }] };
    const { req, erros } = validarOrdem(f);
    expect(req).toBeNull();
    expect(erros['quantidade.1']).toBeTruthy();
    expect(erros['preco.1']).toBeTruthy();
  });

  it('mão de obra inválida e textos longos', () => {
    const { erros } = validarOrdem({ ...formDeOrdem(), cliente: 'Zé', maoDeObra: '-3', descricaoProblema: 'x'.repeat(501) });
    expect(erros.maoDeObra).toBeTruthy();
    expect(erros.descricaoProblema).toBeTruthy();
  });

  it('cliente avulso vai aparado; vazios ficam de fora', () => {
    const { req } = validarOrdem({ ...formDeOrdem(), cliente: '  Zé  ', maoDeObra: ' ' });
    expect(req).toEqual({ cliente: 'Zé', itens: [] });
  });
});

describe('filtro da lista', () => {
  it('campos vazios ficam de fora', () => {
    expect(paramsOrdens({ q: ' ', status: '', de: '', ate: '' }, 0).toString()).toBe('page=0&size=20');
    expect(paramsOrdens({ q: ' maria ', status: 'ABERTA', de: '2026-12-01', ate: '2026-12-04' }, 2).toString()).toBe(
      'page=2&size=20&q=maria&status=ABERTA&de=2026-12-01&ate=2026-12-04',
    );
  });

  it('período invertido é recusado na tela', () => {
    expect(erroFiltroOrdens({ q: '', status: '', de: '2026-12-05', ate: '2026-12-01' })).toBeTruthy();
    expect(erroFiltroOrdens({ q: '', status: '', de: '2026-12-01', ate: '' })).toBeNull();
  });
});
