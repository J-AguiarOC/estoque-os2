import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { imprimirHtml } from './comprovante';

/**
 * Navegador de mentira, só com o que imprimirHtml usa: o iframe carrega assim que entra na página,
 * print() volta na hora (como depois de o operador fechar a janela de impressão) e o afterprint
 * só chega se o teste mandar, porque nem todo navegador o envia.
 */
function navegadorFalso() {
  const ouvintes = new Map<string, () => void>();
  const janela = {
    print: vi.fn(),
    focus: vi.fn(),
    addEventListener: vi.fn((tipo: string, fn: () => void) => ouvintes.set(tipo, fn)),
  };
  const iframe = {
    style: { cssText: '' },
    srcdoc: '',
    onload: null as null | (() => void),
    contentWindow: janela,
    setAttribute: vi.fn(),
    remove: vi.fn(),
    blur: vi.fn(),
  };
  const documento = {
    activeElement: null as unknown,
    createElement: vi.fn(() => iframe),
    body: {
      appendChild: vi.fn(() => queueMicrotask(() => iframe.onload?.())),
    },
  };
  return { documento, iframe, janela, afterprint: () => ouvintes.get('afterprint')?.() };
}

/** Deixa rodar o onload e o que vier na sequência, sem avançar o relógio. */
const microtarefas = async () => {
  for (let i = 0; i < 5; i++) await Promise.resolve();
};

describe('imprimirHtml', () => {
  let nav: ReturnType<typeof navegadorFalso>;

  beforeEach(() => {
    vi.useFakeTimers();
    nav = navegadorFalso();
    vi.stubGlobal('document', nav.documento);
  });
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.useRealTimers();
  });

  it('termina quando print() volta, sem esperar o afterprint (a tela não fica em "Abrindo impressão…")', async () => {
    let terminou = false;
    void imprimirHtml('<p>comprovante</p>').then(() => (terminou = true));
    await microtarefas();

    expect(nav.janela.print).toHaveBeenCalledOnce();
    expect(terminou).toBe(true);
  });

  it('não leva o foco para o comprovante: Esc, Enter e F4 continuam chegando à tela de venda', async () => {
    void imprimirHtml('<p>comprovante</p>');
    await microtarefas();

    expect(nav.janela.focus).not.toHaveBeenCalled();
  });

  it('se o navegador deixar o foco no comprovante, devolve à tela', async () => {
    nav.janela.print.mockImplementation(() => {
      nav.documento.activeElement = nav.iframe;
    });
    void imprimirHtml('<p>comprovante</p>');
    await microtarefas();

    expect(nav.iframe.blur).toHaveBeenCalled();
  });

  it('isola o comprovante: sem scripts, só o necessário para imprimir', async () => {
    void imprimirHtml('<p>comprovante</p>');
    await microtarefas();

    expect(nav.iframe.setAttribute).toHaveBeenCalledWith('sandbox', 'allow-same-origin allow-modals');
    expect(nav.iframe.srcdoc).toBe('<p>comprovante</p>');
  });

  it('remove o iframe no afterprint, ou em até 60 s se ele não vier', async () => {
    void imprimirHtml('<p>a</p>');
    await microtarefas();
    expect(nav.iframe.remove).not.toHaveBeenCalled();
    nav.afterprint();
    expect(nav.iframe.remove).toHaveBeenCalledOnce();

    const outro = navegadorFalso();
    vi.stubGlobal('document', outro.documento);
    void imprimirHtml('<p>b</p>');
    await microtarefas();
    vi.advanceTimersByTime(60_000);
    expect(outro.iframe.remove).toHaveBeenCalledOnce();
  });

  it('se o comprovante não carregar, desiste em 10 s em vez de travar a tela', async () => {
    nav.documento.body.appendChild = vi.fn(); // onload nunca vem
    let terminou = false;
    void imprimirHtml('<p>comprovante</p>').then(() => (terminou = true));
    await microtarefas();
    expect(terminou).toBe(false);

    vi.advanceTimersByTime(10_000);
    await microtarefas();
    expect(terminou).toBe(true);
    expect(nav.iframe.remove).toHaveBeenCalledOnce();
    expect(nav.janela.print).not.toHaveBeenCalled();
  });
});
