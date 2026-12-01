import { useEffect } from 'react';
import type { Produto } from '../../api/tipos';
import { formatarDinheiro, paraCentavos } from '../../util/dinheiro';
import { formatarQuantidade, paraMilesimos } from '../../util/quantidade';

interface Props {
  termo: string;
  produtos: Produto[];
  indice: number;
  aoEscolher: (indice: number) => void;
}

/** Vários produtos para o termo: ↑/↓ e Enter escolhem (teclas tratadas na tela), Esc fecha. */
export function ResultadosBusca({ termo, produtos, indice, aoEscolher }: Props) {
  useEffect(() => {
    document.getElementById(`resultado-${indice}`)?.scrollIntoView({ block: 'nearest' });
  }, [indice]);

  return (
    <div className="resultados-busca" role="listbox" aria-label={`Produtos para ${termo}`}>
      <p className="suave">
        {produtos.length} produtos para “{termo}”. <kbd>↑</kbd> <kbd>↓</kbd> escolhem, <kbd>Enter</kbd> inclui,{' '}
        <kbd>Esc</kbd> fecha.
      </p>
      <table>
        <tbody>
          {produtos.map((p, i) => (
            <tr
              key={p.id}
              id={`resultado-${i}`}
              role="option"
              aria-selected={i === indice}
              className={i === indice ? 'selecionada' : ''}
              onMouseDown={(e) => e.preventDefault() /* o foco fica no campo de código */}
              onClick={() => aoEscolher(i)}
            >
              <td className="sku">{p.sku}</td>
              <td className="nome">{p.nome}</td>
              <td className="num">{formatarDinheiro(paraCentavos(p.precoVenda))}</td>
              <td className="num suave">estoque {formatarQuantidade(paraMilesimos(p.quantidadeEstoque), p.unidade)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
