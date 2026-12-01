const DATA_HORA = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' });

/** A API manda LocalDateTime sem fuso ("2026-12-01T17:15:05"): o navegador lê como hora local. */
export function formatarDataHora(iso: string): string {
  return DATA_HORA.format(new Date(iso));
}
