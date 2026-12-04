/**
 * CPF e CNPJ, espelho de model/Documento.java: a tela avisa antes de enviar, mas quem decide é a API.
 * CNPJ alfanumérico (desde 07/2026): 12 posições podem ter letras; cada caractere vale código ASCII − 48.
 */

/** Tira pontos, traços, barras e espaços; letras em maiúsculas. */
export function semPontuacao(texto: string): string {
  return texto.replace(/[\s./-]/g, '').toUpperCase();
}

const valor = (c: string) => c.charCodeAt(0) - 48;
const repetido = (s: string) => [...s].every((c) => c === s[0]);

function digitoCpf(s: string, pesoInicial: number): number {
  let soma = 0;
  for (let i = 0; i < pesoInicial - 1; i++) soma += valor(s[i]!) * (pesoInicial - i);
  const resto = (soma * 10) % 11;
  return resto === 10 ? 0 : resto;
}

function digitoCnpj(s: string, tamanho: number): number {
  let soma = 0;
  let peso = 2;
  for (let i = tamanho - 1; i >= 0; i--) {
    soma += valor(s[i]!) * peso;
    peso = peso === 9 ? 2 : peso + 1;
  }
  const resto = soma % 11;
  return resto < 2 ? 0 : 11 - resto;
}

function cpfValido(d: string): boolean {
  return !repetido(d) && digitoCpf(d, 10) === valor(d[9]!) && digitoCpf(d, 11) === valor(d[10]!);
}

function cnpjValido(d: string): boolean {
  return !repetido(d) && digitoCnpj(d, 12) === valor(d[12]!) && digitoCnpj(d, 13) === valor(d[13]!);
}

/** null se estiver ok (inclusive vazio, que é opcional); senão a mensagem para o campo. */
export function erroDocumento(texto: string): string | null {
  const d = semPontuacao(texto);
  if (d === '') return null;
  if (/^\d{11}$/.test(d)) return cpfValido(d) ? null : 'CPF inválido: confira os números';
  if (/^[0-9A-Z]{12}\d{2}$/.test(d)) return cnpjValido(d) ? null : 'CNPJ inválido: confira os caracteres';
  return 'Informe um CPF (11 dígitos) ou um CNPJ (14 caracteres)';
}

/** A API manda o documento mascarado (com *) a quem não é ADMIN (LGPD, Documento.mascarar). */
export function documentoMascarado(texto: string): boolean {
  return texto.includes('*');
}

/**
 * "52998224725" → "529.982.247-25"; "12ABC34501DE35" → "12.ABC.345/01DE-35"; a máscara também
 * ("***982247**" → "***.982.247-**"); outros, como vieram.
 */
export function formatarDocumento(documento: string | null): string {
  if (!documento) return '';
  if (/^[\d*]{11}$/.test(documento)) return documento.replace(/^(.{3})(.{3})(.{3})(.{2})$/, '$1.$2.$3-$4');
  if (/^[0-9A-Z*]{14}$/.test(documento)) {
    return documento.replace(/^(.{2})(.{3})(.{3})(.{4})(.{2})$/, '$1.$2.$3/$4-$5');
  }
  return documento;
}
