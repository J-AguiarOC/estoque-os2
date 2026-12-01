import type { FaltaEstoque as Falta } from '../../api/tipos';
import { formatarQuantidade, paraMilesimos } from '../../util/quantidade';

interface Props {
  faltas: Falta[];
  aoAjustar: () => void;
  aoFechar: () => void;
}

/** O 422 de estoque insuficiente (cenário 2): nada foi baixado e cada item em falta aparece. */
export function FaltaEstoque({ faltas, aoAjustar, aoFechar }: Props) {
  const q = (valor: number, f: Falta) => formatarQuantidade(paraMilesimos(valor), f.unidade);
  return (
    <section className="falta-estoque" role="alert">
      <h2>Venda recusada: estoque insuficiente</h2>
      <p>Nada foi baixado e nenhum pagamento foi registrado. Ajuste os itens abaixo e finalize de novo.</p>
      <ul>
        {faltas.map((f) => (
          <li key={f.produtoId}>
            <strong>{f.sku}</strong> – {f.nome}: disponível <strong>{q(f.disponivel, f)}</strong>, na venda{' '}
            <strong>{q(f.necessario, f)}</strong>
          </li>
        ))}
      </ul>
      <div className="acoes">
        <button type="button" onClick={aoAjustar}>
          Ajustar ao disponível
        </button>
        <button type="button" className="secundario" onClick={aoFechar}>
          Fechar <kbd>Esc</kbd>
        </button>
      </div>
    </section>
  );
}
