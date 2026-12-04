import type { VendaResponse } from '../../api/tipos';
import { formatarDinheiro, paraCentavos } from '../../util/dinheiro';

interface Props {
  venda: VendaResponse;
  imprimindo: boolean;
  aoImprimir: () => void;
  aoFechar: () => void;
}

/** Aviso da venda concluída; a próxima leitura já começa a venda seguinte. */
export function VendaConcluida({ venda, imprimindo, aoImprimir, aoFechar }: Props) {
  const troco = paraCentavos(venda.troco);
  return (
    <section className="venda-concluida" role="status">
      <div>
        <h2>Venda nº {venda.numero} concluída</h2>
        {venda.clienteNome && <p>Cliente: {venda.clienteNome}</p>}
        <p>
          Total {formatarDinheiro(paraCentavos(venda.total))}
          {troco > 0 && (
            <>
              {' · '}
              <span className="troco">Troco {formatarDinheiro(troco)}</span>
            </>
          )}
        </p>
      </div>
      <div className="acoes">
        <button type="button" onClick={aoImprimir} disabled={imprimindo}>
          {imprimindo ? 'Abrindo impressão…' : (
            <>
              Imprimir comprovante <kbd>Enter</kbd>
            </>
          )}
        </button>
        <button type="button" className="secundario" onClick={aoFechar}>
          Nova venda <kbd>Esc</kbd>
        </button>
      </div>
    </section>
  );
}
