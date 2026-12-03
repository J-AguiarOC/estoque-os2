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

/** Apaga as chaves da aplicação que a condição escolher. */
function apagarChaves(apagar: (chave: string) => boolean): void {
  try {
    for (const k of Object.keys(sessionStorage)) {
      if (k.startsWith('estoque-os.') && apagar(k)) sessionStorage.removeItem(k);
    }
  } catch {
    // nada a apagar
  }
}

/** Logout: apaga as credenciais e tudo o que a aplicação guardou na aba (ex.: venda em andamento). */
export function apagarSessao(): void {
  apagarChaves(() => true);
}

/** Apaga só a senha salva: a venda em andamento e a chave de idempotência sobrevivem a um novo login. */
export function apagarCredenciais(): void {
  try {
    sessionStorage.removeItem(CHAVE);
  } catch {
    // nada a apagar
  }
}

/** Ao entrar: o que for de outro login (sessão, venda em andamento) sai; o do mesmo login fica. */
export function manterSoDoLogin(login: string): void {
  apagarChaves((k) => !k.endsWith(`.${login}`));
}

/**
 * Depois de um F5, a senha salva é conferida de novo. Só um 401 (senha recusada) encerra a sessão;
 * 429, 5xx (ex.: deploy em andamento) e falta de rede mantêm tudo, inclusive a venda em andamento e a
 * chave de idempotência, para que um reenvio não duplique a venda (auditoria #42).
 */
export function acaoAposFalhaNoF5(status: number): 'manter' | 'sair' {
  return status === 401 ? 'sair' : 'manter';
}
