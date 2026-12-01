/** Terminal de balcão é compartilhado: sem teclado nem mouse por este tempo, a sessão acaba. */
export const MINUTOS_INATIVIDADE = 30;

const EVENTOS = ['keydown', 'pointerdown', 'pointermove', 'wheel'] as const;
const INTERVALO_CONFERENCIA_MS = 15_000;

/**
 * Chama aoExpirar uma vez quando passar limiteMs sem eventos de uso em alvo (a janela).
 * Devolve a função que para o monitor.
 */
export function monitorarInatividade(alvo: EventTarget, limiteMs: number, aoExpirar: () => void): () => void {
  let ultimoUso = Date.now();
  const marcar = () => {
    ultimoUso = Date.now();
  };
  for (const e of EVENTOS) alvo.addEventListener(e, marcar, { passive: true });

  const parar = () => {
    clearInterval(timer);
    for (const e of EVENTOS) alvo.removeEventListener(e, marcar);
  };
  const timer = setInterval(() => {
    if (Date.now() - ultimoUso >= limiteMs) {
      parar();
      aoExpirar();
    }
  }, INTERVALO_CONFERENCIA_MS);

  return parar;
}
