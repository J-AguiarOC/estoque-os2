import { afterEach, describe, expect, it, vi } from 'vitest';
import { aoNaoAutorizado, api, cabecalhoBasic, definirCredenciais, ErroApi } from './cliente';

describe('cabecalhoBasic', () => {
  it('codifica login e senha em UTF-8, como o Spring decodifica', () => {
    expect(cabecalhoBasic({ login: 'admin', senha: 'admin123' })).toBe('Basic YWRtaW46YWRtaW4xMjM=');
    const base64 = cabecalhoBasic({ login: 'joão', senha: 'Ação2026x' }).slice('Basic '.length);
    const bytes = Uint8Array.from(atob(base64), (c) => c.charCodeAt(0));
    expect(new TextDecoder('utf-8', { fatal: true }).decode(bytes)).toBe('joão:Ação2026x');
  });
});

function resposta(status: number, corpo?: unknown, tipo = 'application/problem+json'): Response {
  return new Response(corpo === undefined ? null : JSON.stringify(corpo), {
    status,
    headers: { 'Content-Type': tipo },
  });
}

describe('api', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    definirCredenciais(null);
    aoNaoAutorizado(() => {});
  });

  it('manda Basic e X-Requested-With e devolve o JSON', async () => {
    const fetch = vi.fn().mockResolvedValue(resposta(200, { login: 'admin' }, 'application/json'));
    vi.stubGlobal('fetch', fetch);
    definirCredenciais({ login: 'admin', senha: 'admin123' });

    await expect(api.get('/api/me')).resolves.toEqual({ login: 'admin' });
    const headers = fetch.mock.calls[0]![1].headers as Record<string, string>;
    expect(headers.Authorization).toBe('Basic YWRtaW46YWRtaW4xMjM=');
    expect(headers['X-Requested-With']).toBe('XMLHttpRequest');
  });

  it('transforma o Problem Details em ErroApi com a mensagem e os erros por campo', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        resposta(400, { status: 400, detail: 'Corrija os campos informados', erros: { senha: 'fraca' } }),
      ),
    );
    const erro = await api.post('/api/usuarios', {}).catch((e: unknown) => e);
    expect(erro).toBeInstanceOf(ErroApi);
    expect(erro).toMatchObject({ status: 400, message: 'Corrija os campos informados', erros: { senha: 'fraca' } });
  });

  it('traz a lista de faltas do 422 de estoque insuficiente', async () => {
    const falta = { produtoId: 7, sku: 'POR-1', nome: 'Porca', unidade: 'UN', disponivel: 1, necessario: 3 };
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(resposta(422, { status: 422, detail: 'Estoque insuficiente: ...', faltas: [falta] })),
    );
    await expect(api.post('/api/vendas', {})).rejects.toMatchObject({ status: 422, faltas: [falta] });
  });

  it('usa mensagem padrão quando o corpo não é Problem Details', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(resposta(403, undefined, 'text/plain')));
    await expect(api.get('/api/usuarios')).rejects.toMatchObject({
      status: 403,
      message: 'Seu perfil não tem permissão para esta ação.',
    });
  });

  it('falha de rede vira status 0', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));
    await expect(api.get('/api/me')).rejects.toMatchObject({ status: 0 });
  });

  it('401 numa chamada da sessão encerra a sessão; na tentativa de login, não', async () => {
    const perdeu = vi.fn();
    aoNaoAutorizado(perdeu);
    vi.stubGlobal('fetch', vi.fn().mockImplementation(() => Promise.resolve(resposta(401))));

    await expect(api.get('/api/me', { credenciais: { login: 'x', senha: 'y' } })).rejects.toMatchObject({
      status: 401,
    });
    expect(perdeu).not.toHaveBeenCalled();

    definirCredenciais({ login: 'admin', senha: 'trocada' });
    await expect(api.get('/api/produtos')).rejects.toMatchObject({ status: 401 });
    expect(perdeu).toHaveBeenCalledOnce();
  });
});
