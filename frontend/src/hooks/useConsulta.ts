import { useCallback, useEffect, useRef, useState } from 'react';

export interface Consulta<T> {
  /** undefined enquanto a primeira resposta não chega */
  dados: T | undefined;
  erro: unknown;
  carregando: boolean;
  recarregar: () => void;
}

/**
 * Busca na API sempre que {@code chave} muda (texto da busca, página, filtros) e guarda só a resposta
 * mais recente: uma resposta lenta de um filtro antigo não sobrescreve a do filtro atual.
 * Os dados anteriores ficam na tela enquanto a nova busca não volta.
 */
export function useConsulta<T>(buscar: () => Promise<T>, chave: string): Consulta<T> {
  const [dados, setDados] = useState<T | undefined>(undefined);
  const [erro, setErro] = useState<unknown>(null);
  const [carregando, setCarregando] = useState(true);
  const [versao, setVersao] = useState(0);
  const funcao = useRef(buscar);
  funcao.current = buscar;

  useEffect(() => {
    let valida = true;
    setCarregando(true);
    funcao.current().then(
      (r) => {
        if (!valida) return;
        setDados(r);
        setErro(null);
        setCarregando(false);
      },
      (e: unknown) => {
        if (!valida) return;
        setErro(e);
        setCarregando(false);
      },
    );
    return () => {
      valida = false;
    };
  }, [chave, versao]);

  const recarregar = useCallback(() => setVersao((v) => v + 1), []);
  return { dados, erro, carregando, recarregar };
}
