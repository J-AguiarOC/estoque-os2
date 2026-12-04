/**
 * Carrinho da tela de venda: reducer puro. Dinheiro em centavos, quantidade em milésimos.
 * As contas seguem as da API (ItemVenda e Venda.registrar) só para a prévia; quem decide é a API.
 */
import type { FaltaEstoque, Produto, UnidadeMedida } from '../../api/tipos';
import { paraCentavos } from '../../util/dinheiro';
import { paraMilesimos, subtotal } from '../../util/quantidade';
import type { ControleChave } from './pedido';

export interface ItemCarrinho {
  produtoId: number;
  sku: string;
  nome: string;
  unidade: UnidadeMedida;
  /** preço do cadastro no momento da leitura */
  precoTabela: number;
  /** preço praticado (diferente da tabela só para o ADMIN) */
  preco: number;
  quantidade: number;
  desconto: number;
}

export interface Carrinho {
  itens: ItemCarrinho[];
  /** índice do item selecionado; -1 sem itens */
  selecionado: number;
  descontoVenda: number;
  /** última remoção, para o Ctrl+Z */
  removido: { item: ItemCarrinho; indice: number } | null;
  /** chave de idempotência do pedido em andamento (sobrevive ao F5 com o rascunho) */
  chave: ControleChave | null;
  /** cliente do cadastro (opcional, escopo 4.2) */
  cliente: ClienteDaVenda | null;
}

export interface ClienteDaVenda {
  id: number;
  nome: string;
}

export type AcaoCarrinho =
  | { tipo: 'incluir'; produto: Produto; quantidade: number }
  | { tipo: 'quantidade'; indice: number; quantidade: number }
  | { tipo: 'preco'; indice: number; preco: number }
  | { tipo: 'descontoItem'; indice: number; desconto: number }
  | { tipo: 'descontoVenda'; desconto: number }
  | { tipo: 'remover'; indice: number }
  | { tipo: 'desfazer' }
  | { tipo: 'selecionar'; indice: number }
  | { tipo: 'mover'; delta: number }
  | { tipo: 'ajustarAoDisponivel'; faltas: FaltaEstoque[] }
  | { tipo: 'chave'; chave: ControleChave }
  | { tipo: 'cliente'; cliente: ClienteDaVenda | null }
  | { tipo: 'limpar' };

export const CARRINHO_VAZIO: Carrinho = {
  itens: [],
  selecionado: -1,
  descontoVenda: 0,
  removido: null,
  chave: null,
  cliente: null,
};

function limitar(indice: number, tamanho: number): number {
  return tamanho === 0 ? -1 : Math.min(Math.max(indice, 0), tamanho - 1);
}

function alterarItem(c: Carrinho, indice: number, mudanca: Partial<ItemCarrinho>): Carrinho {
  if (!c.itens[indice]) return c;
  const itens = c.itens.map((item, i) => (i === indice ? { ...item, ...mudanca } : item));
  return { ...c, itens, selecionado: indice };
}

export function carrinhoReducer(c: Carrinho, acao: AcaoCarrinho): Carrinho {
  switch (acao.tipo) {
    case 'incluir': {
      // o leitor lê item por item: o mesmo produto soma na linha que já existe
      const existente = c.itens.findIndex((i) => i.produtoId === acao.produto.id);
      if (existente >= 0) {
        return alterarItem(c, existente, { quantidade: c.itens[existente]!.quantidade + acao.quantidade });
      }
      const preco = paraCentavos(acao.produto.precoVenda);
      const novo: ItemCarrinho = {
        produtoId: acao.produto.id,
        sku: acao.produto.sku,
        nome: acao.produto.nome,
        unidade: acao.produto.unidade,
        precoTabela: preco,
        preco,
        quantidade: acao.quantidade,
        desconto: 0,
      };
      return { ...c, itens: [...c.itens, novo], selecionado: c.itens.length };
    }
    case 'quantidade':
      return acao.quantidade > 0 ? alterarItem(c, acao.indice, { quantidade: acao.quantidade }) : c;
    case 'preco':
      return acao.preco >= 0 ? alterarItem(c, acao.indice, { preco: acao.preco }) : c;
    case 'descontoItem':
      return acao.desconto >= 0 ? alterarItem(c, acao.indice, { desconto: acao.desconto }) : c;
    case 'descontoVenda':
      return acao.desconto >= 0 ? { ...c, descontoVenda: acao.desconto } : c;
    case 'remover': {
      const item = c.itens[acao.indice];
      if (!item) return c;
      const itens = c.itens.filter((_, i) => i !== acao.indice);
      return { ...c, itens, selecionado: limitar(acao.indice, itens.length), removido: { item, indice: acao.indice } };
    }
    case 'desfazer': {
      if (!c.removido) return c;
      const indice = Math.min(c.removido.indice, c.itens.length);
      const itens = [...c.itens.slice(0, indice), c.removido.item, ...c.itens.slice(indice)];
      return { ...c, itens, selecionado: indice, removido: null };
    }
    case 'selecionar':
      return c.itens[acao.indice] ? { ...c, selecionado: acao.indice } : c;
    case 'mover':
      return { ...c, selecionado: limitar(c.selecionado + acao.delta, c.itens.length) };
    case 'ajustarAoDisponivel': {
      const disponivel = new Map(acao.faltas.map((f) => [f.produtoId, paraMilesimos(f.disponivel)]));
      const itens = c.itens
        .map((i) => (disponivel.has(i.produtoId) ? { ...i, quantidade: disponivel.get(i.produtoId)! } : i))
        .filter((i) => i.quantidade > 0);
      return { ...c, itens, selecionado: limitar(c.selecionado, itens.length) };
    }
    case 'chave':
      return { ...c, chave: acao.chave };
    case 'cliente':
      return { ...c, cliente: acao.cliente };
    case 'limpar':
      return CARRINHO_VAZIO;
  }
}

export interface Resumo {
  /** subtotal (preço × quantidade) e total (− desconto) de cada linha */
  linhas: { subtotal: number; total: number }[];
  subtotal: number;
  descontoItens: number;
  descontoVenda: number;
  total: number;
  /** o que a API recusaria; enquanto houver, não dá para pagar */
  problemas: string[];
}

export function resumir(c: Carrinho): Resumo {
  const problemas: string[] = [];
  const linhas = c.itens.map((i) => {
    const sub = subtotal(i.preco, i.quantidade);
    if (i.desconto > sub) problemas.push(`Desconto de ${i.sku} maior que o valor do item.`);
    return { subtotal: sub, total: sub - i.desconto };
  });
  const sub = linhas.reduce((s, l) => s + l.subtotal, 0);
  const descontoItens = c.itens.reduce((s, i) => s + i.desconto, 0);
  const aposItens = sub - descontoItens;
  if (c.descontoVenda > 0 && c.descontoVenda > aposItens) {
    problemas.push('Desconto da venda maior que o valor dos itens.');
  }
  const total = aposItens - c.descontoVenda;
  if (c.itens.length > 0 && total <= 0 && problemas.length === 0) {
    problemas.push('O total da venda precisa ser maior que zero.');
  }
  return { linhas, subtotal: sub, descontoItens, descontoVenda: c.descontoVenda, total, problemas };
}
