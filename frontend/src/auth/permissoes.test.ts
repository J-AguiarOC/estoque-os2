import { describe, expect, it } from 'vitest';
import type { Perfil } from '../api/tipos';
import { pode, podeAcessar, telaInicial, type Acao, type Tela } from './permissoes';

const telasDe = (perfil: Perfil): Tela[] =>
  (
    ['venda', 'caixa', 'vendas', 'clientes', 'produtos', 'ordens', 'relatorios', 'usuarios', 'auditoria'] as const
  ).filter((t) => podeAcessar(perfil, t));

const quemPode = (acao: Acao): Perfil[] =>
  (['ADMIN', 'ESTOQUE', 'VENDAS', 'CAIXA'] as const).filter((p) => pode(p, acao));

describe('telas por perfil', () => {
  it('ADMIN vê tudo', () => {
    expect(telasDe('ADMIN')).toHaveLength(9);
  });

  it('CAIXA fica no balcão: venda, caixa, as próprias vendas, clientes e os próprios relatórios', () => {
    expect(telasDe('CAIXA')).toEqual(['venda', 'caixa', 'vendas', 'clientes', 'relatorios']);
  });

  it('ESTOQUE não vende, não abre caixa e não vê clientes (LGPD)', () => {
    expect(telasDe('ESTOQUE')).toEqual(['produtos', 'ordens', 'relatorios']);
  });

  it('VENDAS vende e consulta, sem usuários nem auditoria', () => {
    expect(telasDe('VENDAS')).toEqual(['venda', 'caixa', 'vendas', 'clientes', 'produtos', 'ordens', 'relatorios']);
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

describe('ações (seção 5 do escopo e SecurityConfig)', () => {
  it('só o ADMIN altera preço, passa do limite de desconto, cancela venda e opera caixa alheio', () => {
    for (const acao of ['alterarPreco', 'descontoAcimaDoLimite', 'cancelarVenda', 'operarCaixaAlheio'] as const) {
      expect(quemPode(acao)).toEqual(['ADMIN']);
    }
  });

  it('custo e cadastro de produto: ADMIN e ESTOQUE', () => {
    expect(quemPode('verCusto')).toEqual(['ADMIN', 'ESTOQUE']);
    expect(quemPode('editarProduto')).toEqual(['ADMIN', 'ESTOQUE']);
  });

  it('caixas e vendas de todos os operadores: ADMIN e VENDAS', () => {
    expect(quemPode('verTodosOperadores')).toEqual(['ADMIN', 'VENDAS']);
  });

  it('clientes: o balcão cadastra, VENDAS altera, só o ADMIN inativa', () => {
    expect(quemPode('cadastrarCliente')).toEqual(['ADMIN', 'VENDAS', 'CAIXA']);
    expect(quemPode('alterarCliente')).toEqual(['ADMIN', 'VENDAS']);
    expect(quemPode('inativarCliente')).toEqual(['ADMIN']);
  });

  it('OS: ADMIN e VENDAS abrem e editam; o ESTOQUE também finaliza (baixa as peças)', () => {
    expect(quemPode('editarOs')).toEqual(['ADMIN', 'VENDAS']);
    expect(quemPode('finalizarOs')).toEqual(['ADMIN', 'ESTOQUE', 'VENDAS']);
  });

  it('auditoria só para o ADMIN', () => {
    expect(quemPode('verAuditoria')).toEqual(['ADMIN']);
  });
});
