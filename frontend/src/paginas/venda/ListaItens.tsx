import { useEffect, type Dispatch } from 'react';
import { CampoEdicao } from '../../componentes/CampoEdicao';
import { dinheiroParaEdicao, formatarDinheiro, lerDinheiro } from '../../util/dinheiro';
import { lerQuantidade, quantidadeParaEdicao } from '../../util/quantidade';
import type { AcaoCarrinho, Carrinho, Resumo } from './carrinho';
import { lerDesconto } from './entradaCodigo';

interface Props {
  carrinho: Carrinho;
  resumo: Resumo;
  /** produtos em falta no último 422 (linhas em vermelho) */
  emFalta: ReadonlySet<number>;
  podeAlterarPreco: boolean;
  despachar: Dispatch<AcaoCarrinho>;
  /** volta o foco ao campo de código */
  aoTerminarEdicao: () => void;
}

export function ListaItens({ carrinho, resumo, emFalta, podeAlterarPreco, despachar, aoTerminarEdicao }: Props) {
  const { itens, selecionado } = carrinho;

  useEffect(() => {
    document.getElementById(`linha-${selecionado}`)?.scrollIntoView({ block: 'nearest' });
  }, [selecionado, itens.length]);

  if (itens.length === 0) {
    return (
      <div className="lista-vazia">
        <p>Leia o código de barras ou digite o SKU ou o nome do produto e tecle Enter.</p>
        <p className="suave">
          Para mais de uma unidade: <kbd>5*</kbd> antes do código.
        </p>
      </div>
    );
  }

  return (
    <div className="lista-itens">
      <table>
        <thead>
          <tr>
            <th className="num">#</th>
            <th>Código</th>
            <th>Produto</th>
            <th className="num">Qtd</th>
            <th>Un</th>
            <th className="num">Preço (R$)</th>
            <th className="num">Desconto (R$)</th>
            <th className="num">Total</th>
            <th aria-label="Remover" />
          </tr>
        </thead>
        <tbody>
          {itens.map((item, i) => {
            const linha = resumo.linhas[i]!;
            const classes = [i === selecionado ? 'selecionada' : '', emFalta.has(item.produtoId) ? 'falta' : '']
              .join(' ')
              .trim();
            return (
              <tr
                key={item.produtoId}
                id={`linha-${i}`}
                className={classes}
                aria-selected={i === selecionado}
                onClick={() => despachar({ tipo: 'selecionar', indice: i })}
              >
                <td className="num suave">{i + 1}</td>
                <td className="sku">{item.sku}</td>
                <td className="nome">{item.nome}</td>
                <td className="num">
                  <CampoEdicao
                    id={`qtd-${i}`}
                    rotulo={`Quantidade de ${item.sku}`}
                    className="qtd"
                    texto={quantidadeParaEdicao(item.quantidade)}
                    ler={(t) => lerQuantidade(t, item.unidade)}
                    aoConfirmar={(q) => despachar({ tipo: 'quantidade', indice: i, quantidade: q })}
                    aoTerminar={aoTerminarEdicao}
                  />
                </td>
                <td>{item.unidade}</td>
                <td className="num">
                  {podeAlterarPreco ? (
                    <CampoEdicao
                      rotulo={`Preço de ${item.sku}`}
                      className={item.preco !== item.precoTabela ? 'alterado' : ''}
                      texto={dinheiroParaEdicao(item.preco)}
                      ler={lerDinheiro}
                      aoConfirmar={(p) => despachar({ tipo: 'preco', indice: i, preco: p })}
                      aoTerminar={aoTerminarEdicao}
                    />
                  ) : (
                    dinheiroParaEdicao(item.preco)
                  )}
                </td>
                <td className="num">
                  <CampoEdicao
                    rotulo={`Desconto de ${item.sku} (R$ ou %)`}
                    texto={dinheiroParaEdicao(item.desconto)}
                    ler={(t) => lerDesconto(t, linha.subtotal)}
                    aoConfirmar={(d) => despachar({ tipo: 'descontoItem', indice: i, desconto: d })}
                    aoTerminar={aoTerminarEdicao}
                  />
                </td>
                <td className="num total-linha">{formatarDinheiro(linha.total)}</td>
                <td>
                  <button
                    type="button"
                    className="remover"
                    title="Remover item (Esc)"
                    aria-label={`Remover ${item.sku}`}
                    onClick={(e) => {
                      e.stopPropagation();
                      despachar({ tipo: 'remover', indice: i });
                      aoTerminarEdicao();
                    }}
                  >
                    ×
                  </button>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
