import { describe, expect, it } from 'vitest';
import type { ImportacaoProdutos } from '../../api/tipos';
import { MODELO_CSV, podeImportar, problemaDoArquivo, resumo, TAMANHO_MAXIMO } from './importacao';

const base: ImportacaoProdutos = {
  simulacao: true,
  linhas: 3,
  validas: 3,
  importados: 0,
  colunasIgnoradas: [],
  totalErros: 0,
  erros: [],
  previa: [],
};

describe('modelo', () => {
  it('tem BOM, ";" e as colunas obrigatórias', () => {
    expect(MODELO_CSV.startsWith('﻿')).toBe(true);
    const cabecalho = MODELO_CSV.slice(1).split('\r\n')[0]!.split(';');
    expect(cabecalho).toEqual(expect.arrayContaining(['sku', 'nome', 'preco_venda', 'codigo_barras', 'estoque_inicial']));
  });
});

describe('problemaDoArquivo', () => {
  it('aceita csv e txt até 2 MB', () => {
    expect(problemaDoArquivo({ name: 'produtos.CSV', size: 10 })).toBeNull();
    expect(problemaDoArquivo({ name: 'produtos.txt', size: TAMANHO_MAXIMO })).toBeNull();
  });

  it('recusa xlsx, vazio e grande demais', () => {
    expect(problemaDoArquivo({ name: 'produtos.xlsx', size: 10 })).toMatch(/CSV/);
    expect(problemaDoArquivo({ name: 'a.csv', size: 0 })).toMatch(/vazio/);
    expect(problemaDoArquivo({ name: 'a.csv', size: TAMANHO_MAXIMO + 1 })).toMatch(/2 MB/);
  });
});

describe('resumo e podeImportar', () => {
  it('conferência sem erros libera a importação', () => {
    expect(resumo(base)).toBe('3 produtos prontos para importar. Nada foi gravado ainda.');
    expect(podeImportar(base)).toBe(true);
  });

  it('conferência com erros não libera', () => {
    const r = { ...base, validas: 2, totalErros: 1 };
    expect(resumo(r)).toBe('3 produtos lidos, 1 linha com erro. Corrija a planilha e confira de novo.');
    expect(podeImportar(r)).toBe(false);
  });

  it('importação concluída e importação recusada', () => {
    expect(resumo({ ...base, simulacao: false, importados: 1 })).toBe('1 produto importado.');
    expect(resumo({ ...base, simulacao: false, totalErros: 2 })).toMatch(/Nada foi importado/);
    expect(podeImportar({ ...base, simulacao: false, importados: 3 })).toBe(false);
    expect(podeImportar(null)).toBe(false);
  });
});
