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

  it('depois do F5 continua contando do último uso salvo, não recomeça', () => {
    const expirou = vi.fn();
    monitorarInatividade(new EventTarget(), 30 * MINUTO, expirou, { inicio: Date.now() - 20 * MINUTO });
    vi.advanceTimersByTime(10 * MINUTO);
    expect(expirou).toHaveBeenCalledWith('inatividade');
  });

  it('expira no limite absoluto mesmo em uso', () => {
    const janela = new EventTarget();
    const expirou = vi.fn();
    monitorarInatividade(janela, 30 * MINUTO, expirou, { expiraEm: Date.now() + 40 * MINUTO });
    for (let i = 0; i < 4; i++) {
      vi.advanceTimersByTime(10 * MINUTO);
      janela.dispatchEvent(new Event('keydown'));
    }
    vi.advanceTimersByTime(MINUTO);
    expect(expirou).toHaveBeenCalledOnce();
    expect(expirou).toHaveBeenCalledWith('limite');
  });

  it('avisa o uso no máximo uma vez por conferência, para gravar na sessão', () => {
    const janela = new EventTarget();
    const usou = vi.fn();
    monitorarInatividade(janela, 30 * MINUTO, vi.fn(), { aoUsar: usou });
    vi.advanceTimersByTime(1_000);
    janela.dispatchEvent(new Event('keydown'));
    janela.dispatchEvent(new Event('pointermove'));
    vi.advanceTimersByTime(14_000);
    expect(usou).toHaveBeenCalledOnce();
    vi.advanceTimersByTime(15_000);
    expect(usou).toHaveBeenCalledOnce(); // sem uso novo, nada a gravar
  });
});
