/**
 * Venda em andamento guardada na aba (sessionStorage), por login: um F5 sem querer não perde o carrinho.
 * Apagada ao concluir a venda e ao sair (apagarSessao remove tudo com o prefixo "estoque-os.").
 */
import { CARRINHO_VAZIO, type Carrinho } from './carrinho';

const chave = (login: string) => `estoque-os.venda.${login}`;

export function lerRascunho(login: string): Carrinho {
  try {
    const valor = sessionStorage.getItem(chave(login));
    if (!valor) return CARRINHO_VAZIO;
    const c = JSON.parse(valor) as Partial<Carrinho>;
    if (!Array.isArray(c.itens)) return CARRINHO_VAZIO;
    return { ...CARRINHO_VAZIO, ...c, itens: c.itens };
  } catch {
    return CARRINHO_VAZIO;
  }
}

export function salvarRascunho(login: string, c: Carrinho): void {
  try {
    if (c.itens.length === 0 && !c.removido && !c.cliente) sessionStorage.removeItem(chave(login));
    else sessionStorage.setItem(chave(login), JSON.stringify(c));
  } catch {
    // sem storage: o carrinho vale até o F5
  }
}
