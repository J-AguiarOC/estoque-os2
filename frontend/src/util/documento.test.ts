import { describe, expect, it } from 'vitest';
import { documentoMascarado, erroDocumento, formatarDocumento, semPontuacao } from './documento';

describe('erroDocumento (mesmas regras do Documento.java)', () => {
  it('aceita CPF e CNPJ válidos, com ou sem pontuação, e vazio', () => {
    for (const ok of ['529.982.247-25', '11144477735', '11.222.333/0001-81', '12.abc.345/01de-35', '', '  ']) {
      expect(erroDocumento(ok)).toBeNull();
    }
  });

  it('recusa verificador errado e sequência repetida', () => {
    expect(erroDocumento('529.982.247-24')).toMatch(/CPF inválido/);
    expect(erroDocumento('111.111.111-11')).toMatch(/CPF inválido/);
    expect(erroDocumento('11.222.333/0001-82')).toMatch(/CNPJ inválido/);
    expect(erroDocumento('12.ABC.345/01DE-36')).toMatch(/CNPJ inválido/);
  });

  it('recusa tamanho ou formato errado', () => {
    for (const ruim of ['123', '5299822472', '12ABC34501DEAB']) {
      expect(erroDocumento(ruim)).toMatch(/Informe um CPF/);
    }
  });
});

describe('formatação', () => {
  it('formata CPF e CNPJ (numérico e alfanumérico)', () => {
    expect(formatarDocumento('52998224725')).toBe('529.982.247-25');
    expect(formatarDocumento('11222333000181')).toBe('11.222.333/0001-81');
    expect(formatarDocumento('12ABC34501DE35')).toBe('12.ABC.345/01DE-35');
    expect(formatarDocumento(null)).toBe('');
  });

  it('semPontuacao serve para comparar o que foi digitado', () => {
    expect(semPontuacao(' 12.abc.345/01de-35 ')).toBe('12ABC34501DE35');
  });
  it('formata a máscara da API como o documento inteiro (LGPD, só o ADMIN vê tudo)', () => {
    expect(formatarDocumento('***982247**')).toBe('***.982.247-**');
    expect(formatarDocumento('**222333******')).toBe('**.222.333/****-**');
    expect(documentoMascarado('***.982.247-**')).toBe(true);
    expect(documentoMascarado('529.982.247-25')).toBe(false);
  });
});
