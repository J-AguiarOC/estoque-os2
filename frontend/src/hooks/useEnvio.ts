import { useCallback, useRef, useState } from 'react';

export interface Envio {
  enviando: boolean;
  erro: unknown;
  setErro: (erro: unknown) => void;
  /** Roda a ação uma vez por vez (duplo clique não envia duas); erro fica em {@code erro}. */
  executar: <T>(acao: () => Promise<T>) => Promise<T | undefined>;
}

/** Estado de um botão que chama a API: travado durante o envio e com a mensagem de erro da API. */
export function useEnvio(): Envio {
  const [enviando, setEnviando] = useState(false);
  const [erro, setErro] = useState<unknown>(null);
  const emCurso = useRef(false);

  const executar = useCallback(async <T,>(acao: () => Promise<T>): Promise<T | undefined> => {
    if (emCurso.current) return undefined;
    emCurso.current = true;
    setEnviando(true);
    setErro(null);
    try {
      return await acao();
    } catch (e) {
      setErro(e);
      return undefined;
    } finally {
      emCurso.current = false;
      setEnviando(false);
    }
  }, []);

  return { enviando, erro, setErro, executar };
}
