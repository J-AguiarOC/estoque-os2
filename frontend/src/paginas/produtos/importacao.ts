import type { ImportacaoProdutos } from '../../api/tipos';

/** O mesmo limite do servidor (ProdutoController.TAMANHO_MAXIMO_IMPORTACAO). */
export const TAMANHO_MAXIMO = 2 * 1024 * 1024;

/**
 * Modelo para o Excel pt-BR: ";" como separador, vírgula decimal e BOM para os acentos abrirem certo.
 * Código de barras com zero à esquerda: no Excel, formatar a coluna como Texto antes de digitar.
 */
export const MODELO_CSV =
  '﻿' +
  [
    'sku;nome;codigo_barras;preco_custo;preco_venda;estoque_inicial;estoque_minimo;unidade;descricao',
    'PAR-10;Parafuso 10 mm;7891234567895;0,35;0,90;500;50;UN;Zincado',
    'ARR-01;Arroz a granel;;4,20;6,50;25,5;5;KG;',
  ].join('\r\n') +
  '\r\n';

/** Mensagem para o arquivo escolhido, ou null se ele pode ser enviado. */
export function problemaDoArquivo(arquivo: { name: string; size: number }): string | null {
  if (!/\.(csv|txt)$/i.test(arquivo.name)) {
    return 'Escolha um arquivo .csv. No Excel: Arquivo › Salvar como › "CSV (separado por vírgulas)" ou "CSV UTF-8".';
  }
  if (arquivo.size === 0) return 'O arquivo está vazio.';
  if (arquivo.size > TAMANHO_MAXIMO) return 'O arquivo passa de 2 MB. Divida a planilha em partes.';
  return null;
}

const plural = (n: number, um: string, varios: string) => `${n.toLocaleString('pt-BR')} ${n === 1 ? um : varios}`;

/** Frase de resumo depois de conferir ou importar. */
export function resumo(r: ImportacaoProdutos): string {
  if (!r.simulacao && r.importados > 0) {
    return `${plural(r.importados, 'produto importado', 'produtos importados')}.`;
  }
  if (r.totalErros > 0) {
    const erros = plural(r.totalErros, 'linha com erro', 'linhas com erro');
    const fim = r.simulacao ? 'Corrija a planilha e confira de novo.' : 'Nada foi importado: corrija e envie de novo.';
    return `${plural(r.linhas, 'produto lido', 'produtos lidos')}, ${erros}. ${fim}`;
  }
  return `${plural(r.validas, 'produto pronto', 'produtos prontos')} para importar. Nada foi gravado ainda.`;
}

/** Só dá para importar depois de uma conferência sem erros do mesmo arquivo. */
export function podeImportar(r: ImportacaoProdutos | null): boolean {
  return r !== null && r.simulacao && r.totalErros === 0 && r.validas > 0;
}
