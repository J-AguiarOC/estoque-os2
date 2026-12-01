import { useEffect, useRef } from 'react';

/**
 * Teclas da tela inteira (F2, F4, Esc...). Campos que tratam a tecla chamam preventDefault ou
 * stopPropagation, e ela não chega aqui.
 */
export function useTeclas(aoTeclar: (e: KeyboardEvent) => void): void {
  const atual = useRef(aoTeclar);
  useEffect(() => {
    atual.current = aoTeclar;
  });
  useEffect(() => {
    const ouvir = (e: KeyboardEvent) => {
      if (!e.defaultPrevented) atual.current(e);
    };
    window.addEventListener('keydown', ouvir);
    return () => window.removeEventListener('keydown', ouvir);
  }, []);
}
