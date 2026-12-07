import { describe, expect, it } from 'vitest';
import { formatarQuantidade, lerQuantidade, quantidadeParaEdicao, subtotal } from './quantidade';

describe('lerQuantidade', () => {
  it('lê inteiros e frações com vírgula ou ponto', () => {
    expect(lerQuantidade('2', 'UN')).toBe(2000);
    expect(lerQuantidade('1,5', 'KG')).toBe(1500);
    expect(lerQuantidade('0.250', 'M')).toBe(250);
    expect(lerQuantidade('0,001', 'L')).toBe(1);
  });

  it('UN e G só aceitam inteiros', () => {
    expect(lerQuantidade('1,5', 'UN')).toBeNull();
    expect(lerQuantidade('10,5', 'G')).toBeNull();
    expect(lerQuantidade('10', 'G')).toBe(10000);
    expect(lerQuantidade('2,000', 'UN')).toBe(2000);
  });

  it('CX e PCT só aceitam inteiros', () => {
    expect(lerQuantidade('3', 'CX')).toBe(3000);
    expect(lerQuantidade('1,5', 'CX')).toBeNull();
    expect(lerQuantidade('10', 'PCT')).toBe(10000);
    expect(lerQuantidade('0,5', 'PCT')).toBeNull();
  });

  it.each(['', '0', '0,000', '-1', '1,2345', 'abc', '1,2,3'])('recusa "%s"', (texto) => {
    expect(lerQuantidade(texto, 'KG')).toBeNull();
  });
});

describe('subtotal', () => {
  it('multiplica e arredonda meio para cima, como Dinheiro.de', () => {
    expect(subtotal(1999, 3000)).toBe(5997); // 19,99 × 3
    expect(subtotal(1000, 1255)).toBe(1255); // 10,00 × 1,255
    expect(subtotal(333, 1500)).toBe(500); // 3,33 × 1,5 = 4,995 -> 5,00
    expect(subtotal(333, 1499)).toBe(499); // 4,99167 -> 4,99
  });

  it('não perde precisão quando o produto intermediário passa de 2^53', () => {
    // 1.000.000.001 × 9.999.999 = 9.999.999.009.999.999 (> Number.MAX_SAFE_INTEGER)
    expect(subtotal(1_000_000_001, 9_999_999)).toBe(9_999_999_010_000);
  });
});

describe('quantidadeParaEdicao', () => {
  it('sem milhar, volta a ser lida igual', () => {
    expect(quantidadeParaEdicao(1500)).toBe('1,5');
    expect(quantidadeParaEdicao(12000)).toBe('12');
    expect(quantidadeParaEdicao(1234567)).toBe('1234,567');
    expect(lerQuantidade(quantidadeParaEdicao(1234567), 'KG')).toBe(1234567);
  });
});

describe('formatarQuantidade', () => {
  it('mostra até 3 casas e a unidade', () => {
    expect(formatarQuantidade(1500, 'KG')).toBe('1,5 KG');
    expect(formatarQuantidade(3000, 'UN')).toBe('3 UN');
    expect(formatarQuantidade(1234567, 'M')).toBe('1.234,567 M');
  });
});
