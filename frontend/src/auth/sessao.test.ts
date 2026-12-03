import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { acaoAposFalhaNoF5, apagarCredenciais, apagarSessao, manterSoDoLogin } from './sessao';

/** sessionStorage mínimo: as chaves ficam como propriedades próprias, como no navegador (Object.keys funciona). */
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

let storage: StorageFalso;

beforeEach(() => {
  storage = new StorageFalso();
  vi.stubGlobal('sessionStorage', storage);
  storage.setItem('estoque-os.sessao', '{"login":"op1","senha":"x"}');
  storage.setItem('estoque-os.venda.op1', '{"itens":[],"chave":"k-1"}');
  storage.setItem('outro-app', 'fica');
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('acaoAposFalhaNoF5', () => {
  it('só sai quando a senha foi recusada (401)', () => {
    expect(acaoAposFalhaNoF5(401)).toBe('sair');
  });

  it.each([0, 429, 500, 502, 503])('mantém a sessão e a venda em andamento com status %i', (status) => {
    expect(acaoAposFalhaNoF5(status)).toBe('manter');
  });
});

describe('apagarCredenciais', () => {
  it('apaga só a senha salva; a venda em andamento e a chave de idempotência ficam', () => {
    apagarCredenciais();
    expect(storage.getItem('estoque-os.sessao')).toBeNull();
    expect(storage.getItem('estoque-os.venda.op1')).toContain('k-1');
  });
});

describe('apagarSessao', () => {
  it('no logout apaga tudo da aplicação e nada de fora', () => {
    apagarSessao();
    expect(storage.getItem('estoque-os.sessao')).toBeNull();
    expect(storage.getItem('estoque-os.venda.op1')).toBeNull();
    expect(storage.getItem('outro-app')).toBe('fica');
  });
});

describe('manterSoDoLogin', () => {
  it('entrar com o mesmo login preserva a venda em andamento', () => {
    manterSoDoLogin('op1');
    expect(storage.getItem('estoque-os.venda.op1')).toContain('k-1');
  });

  it('entrar com outro login apaga o que era do anterior', () => {
    manterSoDoLogin('op2');
    expect(storage.getItem('estoque-os.venda.op1')).toBeNull();
    expect(storage.getItem('estoque-os.sessao')).toBeNull();
    expect(storage.getItem('outro-app')).toBe('fica');
  });

  it('login com ponto não confunde a venda de outro operador com a sua', () => {
    storage.setItem('estoque-os.venda.joao.op1', '{"chave":"k-joao"}');
    manterSoDoLogin('op1');
    expect(storage.getItem('estoque-os.venda.joao.op1')).toBeNull();
    expect(storage.getItem('estoque-os.venda.op1')).toContain('k-1');
  });

  it('o próprio login com ponto mantém a sua venda', () => {
    storage.setItem('estoque-os.venda.joao.op1', '{"chave":"k-joao"}');
    manterSoDoLogin('joao.op1');
    expect(storage.getItem('estoque-os.venda.joao.op1')).toContain('k-joao');
    expect(storage.getItem('estoque-os.venda.op1')).toBeNull();
  });
});
