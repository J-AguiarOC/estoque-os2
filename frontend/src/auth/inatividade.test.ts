import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { monitorarInatividade } from './inatividade';

const MINUTO = 60_000;

describe('monitorarInatividade', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });
  afterEach(() => {
    vi.useRealTimers();
  });

  it('expira uma vez depois do limite sem uso', () => {
    const expirou = vi.fn();
    monitorarInatividade(new EventTarget(), 30 * MINUTO, expirou);

    vi.advanceTimersByTime(29 * MINUTO);
    expect(expirou).not.toHaveBeenCalled();
    vi.advanceTimersByTime(MINUTO);
    expect(expirou).toHaveBeenCalledOnce();
    vi.advanceTimersByTime(60 * MINUTO);
    expect(expirou).toHaveBeenCalledOnce();
  });

  it('teclado ou mouse reiniciam a contagem', () => {
    const janela = new EventTarget();
    const expirou = vi.fn();
    monitorarInatividade(janela, 30 * MINUTO, expirou);

    vi.advanceTimersByTime(25 * MINUTO);
    janela.dispatchEvent(new Event('keydown'));
    vi.advanceTimersByTime(25 * MINUTO);
    janela.dispatchEvent(new Event('pointerdown'));
    vi.advanceTimersByTime(25 * MINUTO);
    expect(expirou).not.toHaveBeenCalled();

    vi.advanceTimersByTime(5 * MINUTO);
    expect(expirou).toHaveBeenCalledOnce();
  });

  it('parado, não expira', () => {
    const expirou = vi.fn();
    const parar = monitorarInatividade(new EventTarget(), MINUTO, expirou);
    parar();
    vi.advanceTimersByTime(10 * MINUTO);
    expect(expirou).not.toHaveBeenCalled();
  });
});
