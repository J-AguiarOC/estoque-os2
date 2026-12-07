import { afterEach, describe, expect, it, vi } from 'vitest';
import { aoNaoAutorizado, api, cabecalhoBasic, definirCredenciais, ErroApi, PRAZO_MS } from './cliente';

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

  // #53: proxy que não responde não deixa o PDV "finalizando" para sempre
  it('sem resposta no prazo, cancela o pedido e vira status 0', async () => {
    vi.useFakeTimers();
    try {
      const fetch = vi.fn().mockImplementation(
        (_url: string, init: RequestInit) =>
          new Promise((_ok, falha) => {
            init.signal?.addEventListener('abort', () => falha(new DOMException('abortado', 'AbortError')));
          }),
      );
      vi.stubGlobal('fetch', fetch);
      const pedido = api.post('/api/vendas', {}).catch((e: unknown) => e);
      await vi.advanceTimersByTimeAsync(PRAZO_MS - 1);
      expect((fetch.mock.calls[0]![1] as RequestInit).signal?.aborted).toBe(false);
      await vi.advanceTimersByTimeAsync(1);
      const erro = await pedido;
      expect(erro).toBeInstanceOf(ErroApi);
      expect(erro).toMatchObject({ status: 0 });
      expect((erro as ErroApi).message).toContain('não respondeu');
    } finally {
      vi.useRealTimers();
    }
  });

  // 5.000 produtos levam cerca de 1 minuto para gravar: cortar aos 30 s daria erro com os produtos já criados
  it('envio de arquivo espera 5 minutos, não os 30 s das outras chamadas', async () => {
    vi.useFakeTimers();
    try {
      const fetch = vi.fn().mockImplementation(
        (_url: string, init: RequestInit) =>
          new Promise((_ok, falha) => {
            init.signal?.addEventListener('abort', () => falha(new DOMException('abortado', 'AbortError')));
          }),
      );
      vi.stubGlobal('fetch', fetch);
      const pedido = api.enviarArquivo('/api/produtos/importacao', new Blob(['x'])).catch((e: unknown) => e);
      await vi.advanceTimersByTimeAsync(5 * 60_000 - 1);
      expect((fetch.mock.calls[0]![1] as RequestInit).signal?.aborted).toBe(false);
      await vi.advanceTimersByTimeAsync(1);
      expect(await pedido).toMatchObject({ status: 0 });
    } finally {
      vi.useRealTimers();
    }
  });

  it('resposta rápida não deixa o prazo correndo', async () => {
    vi.useFakeTimers();
    try {
      vi.stubGlobal('fetch', vi.fn().mockResolvedValue(resposta(200, { ok: 1 }, 'application/json')));
      await expect(api.get('/api/me')).resolves.toEqual({ ok: 1 });
      expect(vi.getTimerCount()).toBe(0);
    } finally {
      vi.useRealTimers();
    }
  });

  // #53: o index.html do fallback do SPA chega como 200 quando o /api não alcança a API
  it('200 que não é JSON vira ErroApi, não SyntaxError', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(new Response('<!doctype html><html></html>', { status: 200, headers: { 'Content-Type': 'text/html' } })),
    );
    const erro = await api.get('/api/me').catch((e: unknown) => e);
    expect(erro).toBeInstanceOf(ErroApi);
    expect(erro).toMatchObject({ status: 0 });
    expect((erro as ErroApi).message).toContain('inesperada');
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

  it('enviarArquivo manda o arquivo cru como text/csv', async () => {
    const fetch = vi.fn().mockResolvedValue(resposta(200, { linhas: 1 }, 'application/json'));
    vi.stubGlobal('fetch', fetch);
    const arquivo = new Blob(['sku;nome;preco_venda\n'], { type: 'text/csv' });

    await expect(api.enviarArquivo('/api/produtos/importacao', arquivo)).resolves.toEqual({ linhas: 1 });
    const init = fetch.mock.calls[0]![1] as RequestInit;
    expect(init.method).toBe('POST');
    expect(init.body).toBe(arquivo);
    expect((init.headers as Record<string, string>)['Content-Type']).toBe('text/csv');
  });
});
