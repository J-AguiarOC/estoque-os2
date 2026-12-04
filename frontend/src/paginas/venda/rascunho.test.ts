import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { CARRINHO_VAZIO } from './carrinho';
import { lerRascunho, salvarRascunho } from './rascunho';

class StorageFalso {
  [chave: string]: unknown;
  getItem(k: string): string | null {
    return Object.hasOwn(this, k) ? (this[k] as string) : null;
  }
  setItem(k: string, v: string): void {
    this[k] = v;
  }
  removeItem(k: string): void {
    delete this[k];
  }
}

beforeEach(() => {
  vi.stubGlobal('sessionStorage', new StorageFalso());
});
afterEach(() => {
  vi.unstubAllGlobals();
});

describe('rascunho da venda', () => {
  it('rascunho gravado antes do cliente existir vem sem cliente', () => {
    sessionStorage.setItem('estoque-os.venda.op1', JSON.stringify({ itens: [], selecionado: -1, descontoVenda: 0 }));
    expect(lerRascunho('op1').cliente).toBeNull();
  });

  it('o cliente escolhido antes do primeiro item sobrevive ao F5', () => {
    salvarRascunho('op1', { ...CARRINHO_VAZIO, cliente: { id: 7, nome: 'Maria' } });
    expect(lerRascunho('op1').cliente).toEqual({ id: 7, nome: 'Maria' });
  });
});
