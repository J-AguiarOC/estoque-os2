import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  acaoAposFalhaNoF5,
  apagarCredenciais,
  apagarSessao,
  HORAS_MAXIMAS_SESSAO,
  lerSessao,
  manterSoDoLogin,
  registrarUso,
  salvarSessao,
} from './sessao';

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

describe('prazo da sessão salva (auditoria #43)', () => {
  const MINUTO = 60_000;
  const T0 = 1_000_000_000_000;
  const op1 = { login: 'op1', senha: 'x' };

  it('dentro do prazo, o F5 devolve as credenciais e os horários originais', () => {
    salvarSessao(op1, T0);
    expect(lerSessao(T0 + 29 * MINUTO)).toEqual({ credenciais: op1, criadaEm: T0, ultimoUso: T0 });
  });

  it('30 minutos sem uso: o F5 não traz a sessão de volta, mas a venda em andamento fica', () => {
    salvarSessao(op1, T0);
    expect(lerSessao(T0 + 30 * MINUTO)).toBeNull();
    expect(storage.getItem('estoque-os.sessao')).toBeNull();
    expect(storage.getItem('estoque-os.venda.op1')).toContain('k-1');
  });

  it('o uso registrado adia a inatividade', () => {
    salvarSessao(op1, T0);
    registrarUso(T0 + 20 * MINUTO);
    expect(lerSessao(T0 + 45 * MINUTO)?.ultimoUso).toBe(T0 + 20 * MINUTO);
  });

  it('mesmo em uso, vence no limite absoluto do turno', () => {
    salvarSessao(op1, T0);
    const limite = T0 + HORAS_MAXIMAS_SESSAO * 60 * MINUTO;
    registrarUso(limite - MINUTO);
    expect(lerSessao(limite - 1)).not.toBeNull();
    expect(lerSessao(limite)).toBeNull();
  });

  it('sessão gravada sem horários (versão anterior) não vale', () => {
    // o beforeEach grava {"login":"op1","senha":"x"}, como a versão anterior
    expect(lerSessao(T0)).toBeNull();
  });

  it('registrar uso sem sessão salva não cria sessão', () => {
    apagarCredenciais();
    registrarUso(T0);
    expect(storage.getItem('estoque-os.sessao')).toBeNull();
  });
});
