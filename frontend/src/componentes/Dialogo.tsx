import { useEffect, useId, useRef, type ReactNode } from 'react';

interface Props {
  titulo: string;
  aoFechar: () => void;
  children: ReactNode;
  /** largura máxima em px (padrão 460, a do painel de pagamento) */
  largura?: number;
}

/** Diálogos abertos, do mais antigo ao mais novo: o Esc fecha só o de cima. */
const abertos: object[] = [];

/**
 * Janela sobre a tela (mesmo visual do pagamento da venda). Abre com o foco no primeiro campo;
 * Esc ou clique fora fecham; ao fechar, o foco volta para onde estava.
 * O Esc é ouvido na janela inteira: se o botão com foco sumir (ex.: depois de confirmar uma ação),
 * o foco cai no body e mesmo assim o Esc fecha.
 */
export function Dialogo({ titulo, aoFechar, children, largura = 460 }: Props) {
  const painel = useRef<HTMLDivElement>(null);
  const idTitulo = useId();
  const fechar = useRef(aoFechar);
  fechar.current = aoFechar;

  useEffect(() => {
    const anterior = document.activeElement as HTMLElement | null;
    const primeiro = painel.current?.querySelector<HTMLElement>(
      'input:not([disabled]), select:not([disabled]), textarea:not([disabled])',
    );
    (primeiro ?? painel.current)?.focus();

    const eu = {};
    abertos.push(eu);
    const teclar = (e: KeyboardEvent) => {
      if (e.key !== 'Escape' || e.defaultPrevented || abertos[abertos.length - 1] !== eu) return;
      e.preventDefault();
      fechar.current();
    };
    window.addEventListener('keydown', teclar);
    return () => {
      window.removeEventListener('keydown', teclar);
      abertos.splice(abertos.indexOf(eu), 1);
      anterior?.focus?.();
    };
  }, []);

  return (
    <div
      className="sobreposicao"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) fechar.current();
      }}
    >
      <div
        ref={painel}
        className="dialogo"
        role="dialog"
        aria-modal="true"
        aria-labelledby={idTitulo}
        tabIndex={-1}
        style={{ width: `min(${largura}px, 100%)` }}
      >
        <div className="dialogo-topo">
          <h2 id={idTitulo}>{titulo}</h2>
          <button type="button" className="remover" aria-label="Fechar" onClick={() => fechar.current()}>
            ×
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}
