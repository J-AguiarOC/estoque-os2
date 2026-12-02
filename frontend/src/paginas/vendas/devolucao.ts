import type { DevolucaoRequest, FormaPagamento, ItemVenda, Reembolso, VendaResponse } from '../../api/tipos';
import { centavosParaApi, lerDinheiro } from '../../util/dinheiro';
import { formatarQuantidade, lerQuantidade, milesimosParaApi, paraMilesimos } from '../../util/quantidade';

/** Quanto do item ainda pode voltar, em milésimos. */
export function restante(item: ItemVenda): number {
  return paraMilesimos(item.quantidade) - paraMilesimos(item.quantidadeDevolvida);
}

/** Venda concluída com algum item ainda não devolvido. */
export function podeDevolver(venda: VendaResponse): boolean {
  return venda.status === 'CONCLUIDA' && venda.itens.some((i) => restante(i) > 0);
}

/** Formas em que a venda foi paga, sem repetir, na ordem do pagamento. */
export function formasPagas(venda: VendaResponse): FormaPagamento[] {
  return [...new Set(venda.pagamentos.map((p) => p.forma))];
}

type Erros = Partial<Record<string, string>>;

function lerMotivo(motivo: string, erros: Erros): string {
  const m = motivo.trim();
  if (!m) erros.motivo = 'Informe o motivo (fica no histórico da venda)';
  else if (m.length > 255) erros.motivo = 'Até 255 caracteres';
  return m;
}

/** Valores digitados por forma; todos vazios = deixar a API decidir (mesmas formas do pagamento). */
export function lerReembolsos(textos: Partial<Record<FormaPagamento, string>>, erros: Erros): Reembolso[] | undefined {
  const lista: Reembolso[] = [];
  for (const [forma, texto] of Object.entries(textos) as [FormaPagamento, string][]) {
    if (!texto.trim()) continue;
    const centavos = lerDinheiro(texto);
    if (centavos === null || centavos === 0) erros[`reembolso.${forma}`] = 'Valor em reais maior que zero';
    else lista.push({ forma, valor: centavosParaApi(centavos) });
  }
  return lista.length > 0 ? lista : undefined;
}

/**
 * Devolução parcial: quantidade por produto (vazio ou 0 = não devolve), até o que resta de cada item.
 * O valor devolvido (com o rateio do desconto da venda) quem calcula é a API.
 */
export function montarDevolucao(
  venda: VendaResponse,
  quantidades: Record<number, string>,
  motivo: string,
  reembolsos: Partial<Record<FormaPagamento, string>>,
): { req: DevolucaoRequest | null; erros: Erros } {
  const erros: Erros = {};
  const itens: DevolucaoRequest['itens'] = [];
  for (const item of venda.itens) {
    const texto = (quantidades[item.produtoId] ?? '').trim();
    if (texto === '' || /^0+([.,]0*)?$/.test(texto)) continue;
    const q = lerQuantidade(texto, item.unidade);
    if (q === null) erros[`item.${item.produtoId}`] = 'Quantidade inválida para a unidade';
    else if (q > restante(item)) erros[`item.${item.produtoId}`] = `No máximo ${formatarQuantidade(restante(item), item.unidade)}`;
    else itens.push({ produtoId: item.produtoId, quantidade: milesimosParaApi(q) });
  }
  if (itens.length === 0 && Object.keys(erros).length === 0) erros.itens = 'Informe a quantidade de ao menos um item';
  const m = lerMotivo(motivo, erros);
  const lista = lerReembolsos(reembolsos, erros);
  if (Object.keys(erros).length > 0) return { req: null, erros };
  return { req: { motivo: m, itens, ...(lista && { reembolsos: lista }) }, erros };
}

/** Cancelamento: só o motivo; o dinheiro volta nas formas em que a venda foi paga. */
export function erroMotivo(motivo: string): string | null {
  const erros: Erros = {};
  lerMotivo(motivo, erros);
  return erros.motivo ?? null;
}
