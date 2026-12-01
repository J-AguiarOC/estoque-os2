/**
 * Cópia das credenciais em sessionStorage, para o login sobreviver ao F5.
 * Some ao fechar a aba; nunca em localStorage. O storage pode estar bloqueado: tudo em try/catch.
 */
import type { Credenciais } from '../api/cliente';

const CHAVE = 'estoque-os.sessao';

export function lerSessao(): Credenciais | null {
  try {
    const valor = sessionStorage.getItem(CHAVE);
    if (!valor) return null;
    const obj: unknown = JSON.parse(valor);
    if (
      typeof obj === 'object' && obj !== null &&
      'login' in obj && typeof obj.login === 'string' &&
      'senha' in obj && typeof obj.senha === 'string'
    ) {
      return { login: obj.login, senha: obj.senha };
    }
  } catch {
    // storage bloqueado ou valor corrompido: sem sessão
  }
  return null;
}

export function salvarSessao(c: Credenciais): void {
  try {
    sessionStorage.setItem(CHAVE, JSON.stringify(c));
  } catch {
    // sem storage: o login vale até o F5
  }
}

export function apagarSessao(): void {
  try {
    sessionStorage.removeItem(CHAVE);
  } catch {
    // nada a apagar
  }
}
