import type { Pagina } from '../api/tipos';

interface Props {
  pagina: Pagina<unknown>['page'];
  aoMudar: (numero: number) => void;
}

/** "Página 2 de 5 · 87 registros" com anterior e próxima. Some quando cabe tudo numa página. */
export function Paginacao({ pagina, aoMudar }: Props) {
  const { number: atual, totalPages: total, totalElements } = pagina;
  return (
    <nav className="paginacao" aria-label="Paginação">
      <span className="suave">
        {totalElements} {totalElements === 1 ? 'registro' : 'registros'}
        {total > 1 && ` · página ${atual + 1} de ${total}`}
      </span>
      {total > 1 && (
        <span className="acoes">
          <button type="button" className="secundario" disabled={atual === 0} onClick={() => aoMudar(atual - 1)}>
            ‹ Anterior
          </button>
          <button type="button" className="secundario" disabled={atual + 1 >= total} onClick={() => aoMudar(atual + 1)}>
            Próxima ›
          </button>
        </span>
      )}
    </nav>
  );
}
