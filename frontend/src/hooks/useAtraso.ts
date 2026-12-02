import { useEffect, useState } from 'react';

/** O valor só muda depois de {@code ms} sem digitação: a busca não vai à API a cada tecla. */
export function useAtraso<T>(valor: T, ms = 300): T {
  const [atrasado, setAtrasado] = useState(valor);
  useEffect(() => {
    const t = setTimeout(() => setAtrasado(valor), ms);
    return () => clearTimeout(t);
  }, [valor, ms]);
  return atrasado;
}
