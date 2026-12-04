/**
 * Cópia das credenciais em sessionStorage, para o login sobreviver ao F5.
 * Some ao fechar a aba; nunca em localStorage. O storage pode estar bloqueado: tudo em try/catch.
 *
 * Prazo (auditoria #43): o "reabrir aba fechada" do navegador restaura o sessionStorage, então a sessão
 * salva guarda quando foi criada e o último uso. Vencida por inatividade ou pelo limite do turno, o F5
 * não a traz de volta.
 */
import type { Credenciais } from '../api/cliente';
import { MINUTOS_INATIVIDADE } from './inatividade';

const CHAVE = 'estoque-os.sessao';

/** Limite absoluto de uma sessão, mesmo em uso (um turno). Depois disso, entrar de novo. */
export const HORAS_MAXIMAS_SESSAO = 12;

export interface SessaoSalva {
  credenciais: Credenciais;
  /** Date.now() do login */
  criadaEm: number;
  /** Date.now() do último uso registrado (teclado ou mouse) */
  ultimoUso: number;
}

/** Quando a sessão deixa de valer mesmo em uso. */
export function fimDoTurno(s: SessaoSalva): number {
  return s.criadaEm + HORAS_MAXIMAS_SESSAO * 3_600_000;
}

function ler(): SessaoSalva | null {
  try {
    const valor = sessionStorage.getItem(CHAVE);
    if (!valor) return null;
    const obj: unknown = JSON.parse(valor);
    if (
      typeof obj === 'object' && obj !== null &&
      'login' in obj && typeof obj.login === 'string' &&
      'senha' in obj && typeof obj.senha === 'string' &&
      'criadaEm' in obj && typeof obj.criadaEm === 'number' &&
      'ultimoUso' in obj && typeof obj.ultimoUso === 'number'
    ) {
      return { credenciais: { login: obj.login, senha: obj.senha }, criadaEm: obj.criadaEm, ultimoUso: obj.ultimoUso };
    }
  } catch {
    // storage bloqueado ou valor corrompido: sem sessão
  }
  return null;
}

function gravar(s: SessaoSalva): void {
  try {
    sessionStorage.setItem(CHAVE, JSON.stringify({ ...s.credenciais, criadaEm: s.criadaEm, ultimoUso: s.ultimoUso }));
  } catch {
    // sem storage: o login vale até o F5
  }
}

/**
 * A sessão salva, se ainda valer em {@code agora}. Vencida (inatividade, limite do turno ou gravada sem
 * horários por uma versão anterior), as credenciais são apagadas; a venda em andamento fica.
 */
export function lerSessao(agora: number = Date.now()): SessaoSalva | null {
  const s = ler();
  const valida =
    s !== null && agora - s.ultimoUso < MINUTOS_INATIVIDADE * 60_000 && agora < fimDoTurno(s);
  if (!valida) {
    apagarCredenciais();
    return null;
  }
  return s;
}

export function salvarSessao(c: Credenciais, agora: number = Date.now()): void {
  gravar({ credenciais: c, criadaEm: agora, ultimoUso: agora });
}

/** Grava o último uso (o monitor de inatividade chama no máximo a cada conferência). */
export function registrarUso(agora: number = Date.now()): void {
  const s = ler();
  if (s) gravar({ ...s, ultimoUso: agora });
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

/**
 * Ao entrar: o que for de outro login (sessão, venda em andamento) sai; o do mesmo login fica.
 * As chaves por login são "estoque-os.<tipo>.<login>", e o login pode ter ponto: compara o login inteiro,
 * não o fim da chave ("estoque-os.venda.joao.op1" não é do "op1").
 */
export function manterSoDoLogin(login: string): void {
  apagarChaves((k) => /^estoque-os\.[^.]+\.(.+)$/.exec(k)?.[1] !== login);
}

/**
 * Depois de um F5, a senha salva é conferida de novo. Só um 401 (senha recusada) encerra a sessão;
 * 429, 5xx (ex.: deploy em andamento) e falta de rede mantêm tudo, inclusive a venda em andamento e a
 * chave de idempotência, para que um reenvio não duplique a venda (auditoria #42).
 */
export function acaoAposFalhaNoF5(status: number): 'manter' | 'sair' {
  return status === 401 ? 'sair' : 'manter';
}
