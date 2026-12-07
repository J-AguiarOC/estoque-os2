/**
 * Único ponto de acesso à API. Autenticação HTTP Basic em toda chamada (decisão da etapa 5A):
 * se um dia trocarmos por token, só este arquivo muda.
 */
import type { FaltaEstoque, ProblemDetail } from './tipos';

export interface Credenciais {
  login: string;
  senha: string;
}

export class ErroApi extends Error {
  /** 0 = sem resposta do servidor (rede, proxy fora do ar) */
  readonly status: number;
  /** 400: mensagem por campo */
  readonly erros: Record<string, string>;
  /** 422 de estoque insuficiente: um item por produto em falta */
  readonly faltas: FaltaEstoque[];

  constructor(status: number, mensagem: string, erros: Record<string, string> = {}, faltas: FaltaEstoque[] = []) {
    super(mensagem);
    this.name = 'ErroApi';
    this.status = status;
    this.erros = erros;
    this.faltas = faltas;
  }
}

/**
 * Prazo de cada chamada (#53). Passou, o pedido é cancelado e vira ErroApi(0). Uma venda pode ter sido
 * gravada mesmo assim: o PDV reenvia com a mesma Idempotency-Key e recebe a mesma venda, sem duplicar.
 */
export const PRAZO_MS = 30_000;

/** Envio de arquivo (importação): gravar 5.000 produtos leva cerca de 1 minuto no servidor. */
const PRAZO_ARQUIVO_MS = 5 * 60_000;

const SEM_RESPOSTA_NO_PRAZO =
  'O servidor não respondeu a tempo. Confira a rede e tente de novo: uma venda repetida não é registrada duas vezes.';
const RESPOSTA_INESPERADA =
  'Resposta inesperada do servidor: a API não foi alcançada. Confira a rede e tente de novo.';

const MENSAGEM_PADRAO: Record<number, string> = {
  0: 'Sem conexão com o servidor. Confira a rede e tente de novo.',
  401: 'Usuário ou senha inválidos.',
  403: 'Seu perfil não tem permissão para esta ação.',
  404: 'Não encontrado.',
  409: 'Conflito com outra operação. Atualize e tente de novo.',
  429: 'Muitas tentativas. Aguarde alguns minutos.',
};

let credenciais: Credenciais | null = null;
let aoPerderSessao: () => void = () => {};

export function definirCredenciais(c: Credenciais | null): void {
  credenciais = c;
}

/** Chamado quando uma requisição autenticada recebe 401 (senha trocada, usuário desativado). */
export function aoNaoAutorizado(fn: () => void): void {
  aoPerderSessao = fn;
}

/** "Basic " + base64 de "login:senha" em UTF-8 (btoa sozinho quebra com "ç" e acentos). */
export function cabecalhoBasic({ login, senha }: Credenciais): string {
  const bytes = new TextEncoder().encode(`${login}:${senha}`);
  let binario = '';
  for (const b of bytes) binario += String.fromCharCode(b);
  return `Basic ${btoa(binario)}`;
}

interface Opcoes {
  corpo?: unknown;
  /** Arquivo enviado como corpo cru (ex.: CSV da importação), no lugar do JSON. */
  arquivo?: Blob;
  cabecalhos?: Record<string, string>;
  /** Usa estas credenciais em vez das da sessão (tela de login). */
  credenciais?: Credenciais;
}

async function enviar(metodo: string, caminho: string, opcoes: Opcoes, aceita: string): Promise<Response> {
  const cred = opcoes.credenciais ?? credenciais;
  const headers: Record<string, string> = {
    Accept: aceita,
    // Sem este cabeçalho o Spring manda o desafio Basic e o navegador abre a janela de login dele.
    'X-Requested-With': 'XMLHttpRequest',
    ...opcoes.cabecalhos,
  };
  if (cred) headers.Authorization = cabecalhoBasic(cred);
  if (opcoes.corpo !== undefined) headers['Content-Type'] = 'application/json';
  if (opcoes.arquivo !== undefined) headers['Content-Type'] = 'text/csv';

  const controle = new AbortController();
  const prazo = setTimeout(() => controle.abort(), opcoes.arquivo ? PRAZO_ARQUIVO_MS : PRAZO_MS);
  let resposta: Response;
  try {
    resposta = await fetch(caminho, {
      method: metodo,
      headers,
      body: opcoes.arquivo ?? (opcoes.corpo === undefined ? undefined : JSON.stringify(opcoes.corpo)),
      cache: 'no-store',
      signal: controle.signal,
    });
  } catch {
    throw new ErroApi(0, controle.signal.aborted ? SEM_RESPOSTA_NO_PRAZO : MENSAGEM_PADRAO[0]!);
  } finally {
    clearTimeout(prazo);
  }

  if (!resposta.ok) {
    if (resposta.status === 401 && !opcoes.credenciais && credenciais) aoPerderSessao();
    throw await erroDe(resposta);
  }
  return resposta;
}

async function erroDe(resposta: Response): Promise<ErroApi> {
  let problema: ProblemDetail = {};
  if ((resposta.headers.get('Content-Type') ?? '').includes('json')) {
    try {
      problema = (await resposta.json()) as ProblemDetail;
    } catch {
      // corpo vazio ou inválido: fica a mensagem padrão
    }
  }
  const mensagem =
    problema.detail ?? MENSAGEM_PADRAO[resposta.status] ?? `Erro ${resposta.status} no servidor.`;
  return new ErroApi(resposta.status, mensagem, problema.erros ?? {}, problema.faltas ?? []);
}

async function json<T>(metodo: string, caminho: string, opcoes: Opcoes = {}): Promise<T> {
  const resposta = await enviar(metodo, caminho, opcoes, 'application/json, application/problem+json');
  if (resposta.status === 204) return undefined as T;
  // o index.html do fallback do SPA chega como 200 quando o /api não alcança a API (#53)
  if (!(resposta.headers.get('Content-Type') ?? '').includes('json')) throw new ErroApi(0, RESPOSTA_INESPERADA);
  try {
    return (await resposta.json()) as T;
  } catch {
    throw new ErroApi(0, RESPOSTA_INESPERADA);
  }
}

export const api = {
  get: <T>(caminho: string, opcoes?: Opcoes) => json<T>('GET', caminho, opcoes),
  post: <T>(caminho: string, corpo?: unknown, opcoes?: Opcoes) => json<T>('POST', caminho, { ...opcoes, corpo }),
  put: <T>(caminho: string, corpo?: unknown, opcoes?: Opcoes) => json<T>('PUT', caminho, { ...opcoes, corpo }),
  patch: <T>(caminho: string, corpo?: unknown, opcoes?: Opcoes) => json<T>('PATCH', caminho, { ...opcoes, corpo }),
  delete: <T>(caminho: string, opcoes?: Opcoes) => json<T>('DELETE', caminho, opcoes),
  /** POST com um arquivo como corpo (text/csv); a resposta é JSON. */
  enviarArquivo: <T>(caminho: string, arquivo: Blob) => json<T>('POST', caminho, { arquivo }),

  /** HTML do comprovante: a URL exige o Basic, então não dá para só abrir numa janela. */
  async texto(caminho: string): Promise<string> {
    return (await enviar('GET', caminho, {}, 'text/html, text/plain')).text();
  },

  /** CSV e outros arquivos: busca com o Basic e entrega ao navegador como download. */
  async baixar(caminho: string, nomeArquivo: string): Promise<void> {
    const blob = await (await enviar('GET', caminho, {}, '*/*')).blob();
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = nomeArquivo;
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 0);
  },
};
