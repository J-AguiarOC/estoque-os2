import type { Caixa, FecharCaixaRequest, FormaPagamento } from '../../api/tipos';
import { centavosParaApi, lerDinheiro, paraCentavos } from '../../util/dinheiro';
import { FORMAS } from '../venda/pagamento';

/** Texto digitado em cada forma no fechamento cego. */
export type Contagem = Record<FormaPagamento, string>;

export const CONTAGEM_VAZIA: Contagem = { DINHEIRO: '', PIX: '', DEBITO: '', CREDITO: '' };

/**
 * Monta o pedido de fechamento. Campo vazio conta como 0 (a API trata a forma não informada como 0),
 * mas vai explícito: o operador vê no resultado que contou zero. Inválido: mensagem por forma.
 */
export function montarFechamento(
  contagem: Contagem,
  observacao: string,
): { req: FecharCaixaRequest | null; erros: Partial<Record<FormaPagamento | 'observacao', string>> } {
  const erros: Partial<Record<FormaPagamento | 'observacao', string>> = {};
  const contagens: FecharCaixaRequest['contagens'] = [];
  for (const { forma } of FORMAS) {
    const texto = contagem[forma].trim();
    const centavos = texto === '' ? 0 : lerContado(forma, texto);
    if (centavos === null) erros[forma] = 'Valor em reais, por exemplo 150,00';
    else contagens.push({ forma, valorContado: centavosParaApi(centavos) });
  }
  const obs = observacao.trim();
  if (obs.length > 255) erros.observacao = 'Até 255 caracteres';
  if (Object.keys(erros).length > 0) return { req: null, erros };
  return { req: { contagens, ...(obs && { observacao: obs }) }, erros };
}

/**
 * Fora do dinheiro o contado é o extrato (maquininha, banco), que fica negativo quando o caixa estornou mais
 * do que recebeu na forma. Gaveta negativa não existe: no DINHEIRO o sinal é recusado (a API também recusa).
 */
function lerContado(forma: FormaPagamento, texto: string): number | null {
  const negativo = forma !== 'DINHEIRO' && texto.startsWith('-');
  const centavos = lerDinheiro(negativo ? texto.slice(1) : texto);
  if (centavos === null || !negativo) return centavos;
  return centavos === 0 ? 0 : -centavos;
}

export interface ResumoCaixa {
  sangrias: number;
  suprimentos: number;
}

/** Totais de sangria e suprimento do caixa, em centavos. */
export function resumirMovimentos(caixa: Caixa): ResumoCaixa {
  let sangrias = 0;
  let suprimentos = 0;
  for (const m of caixa.movimentos) {
    if (m.tipo === 'SANGRIA') sangrias += paraCentavos(m.valor);
    else suprimentos += paraCentavos(m.valor);
  }
  return { sangrias, suprimentos };
}

/** "Sobra", "Falta" ou "Confere" para a diferença (contado − esperado), em centavos. */
export function situacaoDiferenca(diferencaCentavos: number): 'sobra' | 'falta' | 'confere' {
  if (diferencaCentavos > 0) return 'sobra';
  if (diferencaCentavos < 0) return 'falta';
  return 'confere';
}
