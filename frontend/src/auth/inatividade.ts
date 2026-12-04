/** Terminal de balcão é compartilhado: sem teclado nem mouse por este tempo, a sessão acaba. */
export const MINUTOS_INATIVIDADE = 30;

const EVENTOS = ['keydown', 'pointerdown', 'pointermove', 'wheel'] as const;
const INTERVALO_CONFERENCIA_MS = 15_000;

export type MotivoExpiracao = 'inatividade' | 'limite';

export interface OpcoesMonitor {
  /** Último uso conhecido (ex.: o salvo antes do F5): a contagem continua dele, não recomeça. */
  inicio?: number;
  /** Date.now() em que a sessão acaba mesmo em uso (limite do turno). */
  expiraEm?: number;
  /** Houve uso desde a última conferência (para gravar na sessão salva). */
  aoUsar?: (quando: number) => void;
}

/**
 * Chama aoExpirar uma vez quando passar limiteMs sem eventos de uso em alvo (a janela), ou ao chegar
 * em opcoes.expiraEm. Devolve a função que para o monitor.
 */
export function monitorarInatividade(
  alvo: EventTarget,
  limiteMs: number,
  aoExpirar: (motivo: MotivoExpiracao) => void,
  opcoes: OpcoesMonitor = {},
): () => void {
  let ultimoUso = opcoes.inicio ?? Date.now();
  let avisado = ultimoUso;
  const marcar = () => {
    ultimoUso = Date.now();
  };
  for (const e of EVENTOS) alvo.addEventListener(e, marcar, { passive: true });

  const parar = () => {
    clearInterval(timer);
    for (const e of EVENTOS) alvo.removeEventListener(e, marcar);
  };
  const timer = setInterval(() => {
    const agora = Date.now();
    if (opcoes.expiraEm !== undefined && agora >= opcoes.expiraEm) {
      parar();
      aoExpirar('limite');
    } else if (agora - ultimoUso >= limiteMs) {
      parar();
      aoExpirar('inatividade');
    } else if (ultimoUso !== avisado) {
      avisado = ultimoUso;
      opcoes.aoUsar?.(ultimoUso);
    }
  }, INTERVALO_CONFERENCIA_MS);

  return parar;
}
