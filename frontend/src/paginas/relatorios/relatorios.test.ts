import { describe, expect, it } from 'vitest';
import {
  abasDo,
  atalhoAtivo,
  descreverPeriodo,
  erroPeriodo,
  filtroInicial,
  formatarDia,
  nomeCsv,
  paramsRelatorio,
  periodo,
  usaOperador,
  usaPeriodo,
  veValorDoEstoque,
} from './relatorios';

// 2 de dezembro de 2026, 23h30 (hora local): à noite o UTC já é amanhã
const HOJE = new Date(2026, 11, 2, 23, 30);

describe('abas por perfil (espelho do SecurityConfig)', () => {
  it('ADMIN vê todas', () => {
    expect(abasDo('ADMIN')).toEqual(['vendas', 'produtos', 'devolucoes', 'caixas', 'estoque', 'curva']);
  });

  it('CAIXA vê os relatórios de vendas (só os próprios dados, filtrados na API), sem estoque', () => {
    expect(abasDo('CAIXA')).toEqual(['vendas', 'produtos', 'devolucoes', 'caixas']);
  });

  it('VENDAS vê vendas e o baixo estoque, sem custo nem Curva ABC', () => {
    expect(abasDo('VENDAS')).toEqual(['vendas', 'produtos', 'devolucoes', 'caixas', 'estoque']);
    expect(veValorDoEstoque('VENDAS')).toBe(false);
  });

  it('ESTOQUE vê só os de estoque, com custo', () => {
    expect(abasDo('ESTOQUE')).toEqual(['estoque', 'curva']);
    expect(veValorDoEstoque('ESTOQUE')).toBe(true);
  });

  it('estoque é uma foto (sem período); operador só nos de vendas', () => {
    expect(usaPeriodo('estoque')).toBe(false);
    expect(usaPeriodo('curva')).toBe(true);
    expect(usaOperador('curva')).toBe(false);
    expect(usaOperador('caixas')).toBe(true);
  });
});

describe('período', () => {
  it('atalhos em dias inteiros, na data local', () => {
    expect(periodo('hoje', HOJE)).toEqual({ de: '2026-12-02', ate: '2026-12-02' });
    expect(periodo('ontem', HOJE)).toEqual({ de: '2026-12-01', ate: '2026-12-01' });
    expect(periodo('semana', HOJE)).toEqual({ de: '2026-11-26', ate: '2026-12-02' });
    expect(periodo('mes', HOJE)).toEqual({ de: '2026-12-01', ate: '2026-12-02' });
    expect(periodo('mesPassado', HOJE)).toEqual({ de: '2026-11-01', ate: '2026-11-30' });
  });

  it('virada de ano e mês de 28 dias', () => {
    expect(periodo('ontem', new Date(2027, 0, 1))).toEqual({ de: '2026-12-31', ate: '2026-12-31' });
    expect(periodo('mesPassado', new Date(2027, 2, 15))).toEqual({ de: '2027-02-01', ate: '2027-02-28' });
  });

  it('começa em hoje e reconhece o atalho do período', () => {
    const f = filtroInicial(HOJE);
    expect(f).toEqual({ de: '2026-12-02', ate: '2026-12-02', operador: '' });
    expect(atalhoAtivo(f, HOJE)).toBe('hoje');
    expect(atalhoAtivo({ ...f, de: '2026-11-01', ate: '2026-11-30' }, HOJE)).toBe('mesPassado');
    expect(atalhoAtivo({ ...f, de: '2026-11-15' }, HOJE)).toBeNull();
  });

  it('aponta data vazia e período invertido', () => {
    const f = filtroInicial(HOJE);
    expect(erroPeriodo(f)).toBeNull();
    expect(erroPeriodo({ ...f, de: '' })).toMatch(/duas datas/);
    expect(erroPeriodo({ ...f, de: '2026-12-03' })).toMatch(/anterior/);
  });
});

describe('parâmetros e arquivo', () => {
  const f = { de: '2026-12-01', ate: '2026-12-31', operador: ' op1 ' };

  it('o operador só vai para quem vê todos', () => {
    expect(paramsRelatorio(f, true).toString()).toBe('de=2026-12-01&ate=2026-12-31&operador=op1');
    expect(paramsRelatorio(f, false).toString()).toBe('de=2026-12-01&ate=2026-12-31');
    expect(paramsRelatorio({ ...f, operador: '  ' }, true).toString()).toBe('de=2026-12-01&ate=2026-12-31');
  });

  it('nome do CSV com o período (e o operador filtrado)', () => {
    expect(nomeCsv('vendas-por-forma', f, false)).toBe('vendas-por-forma_2026-12-01_2026-12-31.csv');
    expect(nomeCsv('vendas-por-forma', f, true)).toBe('vendas-por-forma_op1_2026-12-01_2026-12-31.csv');
    expect(nomeCsv('x', { ...f, operador: '../a b' }, true)).toBe('x_..ab_2026-12-01_2026-12-31.csv');
  });

  it('datas no formato brasileiro, sem erro de fuso', () => {
    expect(formatarDia('2026-12-02')).toBe('02/12/2026');
    expect(descreverPeriodo('2026-12-02', '2026-12-02')).toBe('02/12/2026');
    expect(descreverPeriodo('2026-12-01', '2026-12-31')).toBe('01/12/2026 a 31/12/2026');
  });
});
