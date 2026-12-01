import { describe, expect, it } from 'vitest';
import { ehCodigoBarras, lerDesconto, lerEntrada } from './entradaCodigo';

describe('lerEntrada', () => {
  it('termo simples', () => {
    expect(lerEntrada('  7891234567895 ')).toEqual({ termo: '7891234567895', quantidade: null });
    expect(lerEntrada('parafuso sextavado')).toEqual({ termo: 'parafuso sextavado', quantidade: null });
  });

  it('multiplicador antes do *', () => {
    expect(lerEntrada('5*7891234567895')).toEqual({ termo: '7891234567895', quantidade: '5' });
    expect(lerEntrada('1,5 * fio')).toEqual({ termo: 'fio', quantidade: '1,5' });
    expect(lerEntrada('*fio')).toEqual({ termo: 'fio', quantidade: null });
  });

  it('sem termo não há o que buscar', () => {
    expect(lerEntrada('')).toBeNull();
    expect(lerEntrada('   ')).toBeNull();
    expect(lerEntrada('5*')).toBeNull();
  });
});

describe('ehCodigoBarras', () => {
  it('só dígitos, de 8 a 14', () => {
    expect(ehCodigoBarras('78912345')).toBe(true);
    expect(ehCodigoBarras('07891234567895')).toBe(true);
    expect(ehCodigoBarras('1234567')).toBe(false);
    expect(ehCodigoBarras('123456789012345')).toBe(false);
    expect(ehCodigoBarras('PAR-1')).toBe(false);
  });
});

describe('lerDesconto', () => {
  it('em reais', () => {
    expect(lerDesconto('5', 10000)).toBe(500);
    expect(lerDesconto('2,50', 10000)).toBe(250);
    expect(lerDesconto('', 10000)).toBe(0);
  });

  it('em % do valor, arredondado meio para cima', () => {
    expect(lerDesconto('10%', 10000)).toBe(1000);
    expect(lerDesconto('10 %', 10000)).toBe(1000);
    expect(lerDesconto('2,5%', 1999)).toBe(50); // 49,975 → 50
    expect(lerDesconto('100%', 1999)).toBe(1999);
    expect(lerDesconto('0%', 1999)).toBe(0);
  });

  it('recusa formato inválido e mais de 100%', () => {
    expect(lerDesconto('abc', 10000)).toBeNull();
    expect(lerDesconto('101%', 10000)).toBeNull();
    expect(lerDesconto('-5', 10000)).toBeNull();
    expect(lerDesconto('5,123%', 10000)).toBeNull();
  });
});
