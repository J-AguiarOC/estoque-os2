/**
 * Dinheiro no navegador é inteiro em centavos: soma e troco sem erro de ponto flutuante.
 * Serve para a prévia na tela; o valor que vale é o que a API calcula (Dinheiro.de, 2 casas).
 */

const FORMATO = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

/** Número vindo da API (sempre com no máximo 2 casas) para centavos. */
export function paraCentavos(valor: number): number {
  return Math.round(valor * 100);
}

/** Centavos para o número que vai no JSON da API (ex.: 1250 -> 12.5). */
export function centavosParaApi(centavos: number): number {
  return centavos / 100;
}

/** "R$ 1.234,56" */
export function formatarDinheiro(centavos: number): string {
  return FORMATO.format(centavos / 100);
}

/** Texto para editar num campo: 1250 → "12,50" (sem "R$" nem separador de milhar). */
export function dinheiroParaEdicao(centavos: number): string {
  const sinal = centavos < 0 ? '-' : '';
  const abs = Math.abs(centavos);
  return `${sinal}${Math.trunc(abs / 100)},${String(abs % 100).padStart(2, '0')}`;
}

/**
 * Lê o que o operador digitou, em centavos; null se não for um valor válido.
 * Aceita "12", "12,5", "1.234,56", "R$ 12,50" e, sem vírgula, ponto decimal com 1 ou 2 casas ("12.50").
 * Recusa negativo e mais de 2 casas (como a API, que não arredonda).
 */
export function lerDinheiro(texto: string): number | null {
  let t = texto.replace(/R\$/i, '').replace(/\s/g, '');
  if (t === '') return null;

  if (t.includes(',')) {
    // vírgula decimal: os pontos só podem separar milhar, e um número com milhar não começa em 0 (#52)
    if (!/^[1-9]\d{0,2}(\.\d{3})*(,\d{0,2})?$/.test(t) && !/^\d+(,\d{0,2})?$/.test(t)) return null;
    t = t.replace(/\./g, '').replace(',', '.');
  } else if (/^\d+\.\d{1,2}$/.test(t)) {
    // "12.50": ponto decimal (teclado numérico em layout americano)
  } else if (/^[1-9]\d{0,2}(\.\d{3})+$/.test(t)) {
    t = t.replace(/\./g, ''); // "1.234": milhar
  } else if (!/^\d+$/.test(t)) {
    return null;
  }

  const [inteiros = '0', decimais = ''] = t.split('.');
  const centavos = Number(inteiros) * 100 + Number(decimais.padEnd(2, '0'));
  return Number.isSafeInteger(centavos) ? centavos : null;
}
