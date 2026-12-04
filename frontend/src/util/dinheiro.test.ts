import { describe, expect, it } from 'vitest';
import { centavosParaApi, dinheiroParaEdicao, formatarDinheiro, lerDinheiro, paraCentavos } from './dinheiro';

/** Intl usa espaço não separável depois de "R$". */
const semNbsp = (s: string) => s.replace(/\s/g, ' ');

describe('lerDinheiro', () => {
  it.each([
    ['12', 1200],
    ['12,5', 1250],
    ['12,50', 1250],
    ['0,01', 1],
    ['12,', 1200],
    ['1.234,56', 123456],
    ['1234,56', 123456],
    ['R$ 12,50', 1250],
    [' 7 ', 700],
    ['12.50', 1250],
    ['12.5', 1250],
    ['1.234', 123400],
    ['1.234.567', 123456700],
  ])('"%s" vira %i centavos', (texto, centavos) => {
    expect(lerDinheiro(texto)).toBe(centavos);
  });

  // #52: grupo de milhar que começa em 0 não existe ("0.500" era lido como R$ 500,00)
  it.each(['', 'abc', '-5', '12,345', '1.23.4', '12,5,0', '1,234.56', '12.345,6.7', '.5', '1e3', '0.500',
    '0.500,00', '00.500', '0.000'])(
    'recusa "%s"',
    (texto) => {
      expect(lerDinheiro(texto)).toBeNull();
    },
  );
});

describe('conversões com a API', () => {
  it('converte sem erro de ponto flutuante', () => {
    expect(paraCentavos(0.1 + 0.2)).toBe(30);
    expect(paraCentavos(19.99)).toBe(1999);
    expect(paraCentavos(1.01)).toBe(101);
    expect(centavosParaApi(1250)).toBe(12.5);
    expect(JSON.stringify(centavosParaApi(123456789))).toBe('1234567.89');
  });
});

describe('dinheiroParaEdicao', () => {
  it('volta a ser lido igual por lerDinheiro', () => {
    for (const c of [0, 5, 1250, 123456, 100000000]) {
      expect(lerDinheiro(dinheiroParaEdicao(c))).toBe(c);
    }
    expect(dinheiroParaEdicao(123456)).toBe('1234,56');
    expect(dinheiroParaEdicao(5)).toBe('0,05');
  });
});

describe('formatarDinheiro', () => {
  it('usa o formato brasileiro', () => {
    expect(semNbsp(formatarDinheiro(123456))).toBe('R$ 1.234,56');
    expect(semNbsp(formatarDinheiro(5))).toBe('R$ 0,05');
  });
});
