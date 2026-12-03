import { describe, expect, it } from 'vitest';
import type { Caixa } from '../../api/tipos';
import { CONTAGEM_VAZIA, montarFechamento, resumirMovimentos, situacaoDiferenca } from './fechamento';

describe('montarFechamento', () => {
  it('manda as quatro formas, vazio como zero, e a observação aparada', () => {
    const { req, erros } = montarFechamento({ ...CONTAGEM_VAZIA, DINHEIRO: '1.350,50', PIX: '120' }, '  troco conferido ');
    expect(erros).toEqual({});
    expect(req).toEqual({
      contagens: [
        { forma: 'DINHEIRO', valorContado: 1350.5 },
        { forma: 'PIX', valorContado: 120 },
        { forma: 'DEBITO', valorContado: 0 },
        { forma: 'CREDITO', valorContado: 0 },
      ],
      observacao: 'troco conferido',
    });
  });

  it('sem observação, o campo fica de fora', () => {
    expect(montarFechamento(CONTAGEM_VAZIA, ' ').req).not.toHaveProperty('observacao');
  });

  it('valor inválido aponta a forma e não monta o pedido', () => {
    const { req, erros } = montarFechamento({ ...CONTAGEM_VAZIA, DEBITO: '12,345', DINHEIRO: '-5' }, '');
    expect(req).toBeNull();
    expect(Object.keys(erros).sort()).toEqual(['DEBITO', 'DINHEIRO']);
  });

  it('fora do dinheiro aceita contado negativo (extrato com estorno)', () => {
    const { req, erros } = montarFechamento({ ...CONTAGEM_VAZIA, PIX: '-50,00', CREDITO: '- 1.200,10' }, '');
    expect(erros).toEqual({});
    expect(req?.contagens).toContainEqual({ forma: 'PIX', valorContado: -50 });
    expect(req?.contagens).toContainEqual({ forma: 'CREDITO', valorContado: -1200.1 });
  });

  it('sinal sozinho ou duplicado é inválido', () => {
    const { erros } = montarFechamento({ ...CONTAGEM_VAZIA, PIX: '-', DEBITO: '--5' }, '');
    expect(Object.keys(erros).sort()).toEqual(['DEBITO', 'PIX']);
  });
});

describe('resumo do caixa', () => {
  it('soma sangrias e suprimentos em centavos', () => {
    const caixa = {
      movimentos: [
        { tipo: 'SANGRIA', valor: 100.1 },
        { tipo: 'SUPRIMENTO', valor: 50 },
        { tipo: 'SANGRIA', valor: 0.2 },
      ],
    } as Caixa;
    expect(resumirMovimentos(caixa)).toEqual({ sangrias: 10030, suprimentos: 5000 });
  });

  it('diferença positiva é sobra, negativa é falta', () => {
    expect(situacaoDiferenca(1)).toBe('sobra');
    expect(situacaoDiferenca(-1)).toBe('falta');
    expect(situacaoDiferenca(0)).toBe('confere');
  });
});
