import { describe, expect, it } from 'vitest';
import type { Perfil } from '../api/tipos';
import { pode, podeAcessar, telaInicial, type Tela } from './permissoes';

const telasDe = (perfil: Perfil): Tela[] =>
  (['venda', 'caixa', 'vendas', 'produtos', 'ordens', 'relatorios', 'usuarios', 'auditoria'] as const).filter(
    (t) => podeAcessar(perfil, t),
  );

describe('telas por perfil', () => {
  it('ADMIN vê tudo', () => {
    expect(telasDe('ADMIN')).toHaveLength(8);
  });

  it('CAIXA fica no balcão: venda, caixa e as próprias vendas', () => {
    expect(telasDe('CAIXA')).toEqual(['venda', 'caixa', 'vendas']);
  });

  it('ESTOQUE não vende nem abre caixa', () => {
    expect(telasDe('ESTOQUE')).toEqual(['produtos', 'ordens', 'relatorios']);
  });

  it('VENDAS vende e consulta, sem usuários nem auditoria', () => {
    expect(telasDe('VENDAS')).toEqual(['venda', 'caixa', 'vendas', 'produtos', 'ordens', 'relatorios']);
  });

  it('tela inicial é a de venda, menos para o ESTOQUE', () => {
    expect(telaInicial('CAIXA')).toBe('venda');
    expect(telaInicial('VENDAS')).toBe('venda');
    expect(telaInicial('ADMIN')).toBe('venda');
    expect(telaInicial('ESTOQUE')).toBe('produtos');
    for (const perfil of ['ADMIN', 'ESTOQUE', 'VENDAS', 'CAIXA'] as const) {
      expect(podeAcessar(perfil, telaInicial(perfil))).toBe(true);
    }
  });
});

describe('ações (seção 5 do escopo)', () => {
  it('só o ADMIN altera preço, passa do limite de desconto e cancela venda', () => {
    for (const acao of ['alterarPreco', 'descontoAcimaDoLimite', 'cancelarVenda'] as const) {
      expect(pode('ADMIN', acao)).toBe(true);
      expect(pode('VENDAS', acao)).toBe(false);
      expect(pode('CAIXA', acao)).toBe(false);
      expect(pode('ESTOQUE', acao)).toBe(false);
    }
  });

  it('custo e cadastro de produto: ADMIN e ESTOQUE', () => {
    for (const acao of ['verCusto', 'editarProduto'] as const) {
      expect(pode('ADMIN', acao)).toBe(true);
      expect(pode('ESTOQUE', acao)).toBe(true);
      expect(pode('VENDAS', acao)).toBe(false);
      expect(pode('CAIXA', acao)).toBe(false);
    }
  });
});
