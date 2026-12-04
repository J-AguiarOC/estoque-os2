import { useState } from 'react';
import { historicoProduto } from '../../api/produtos';
import type { Movimentacao, Produto } from '../../api/tipos';
import { Dialogo } from '../../componentes/Dialogo';
import { MensagemErro } from '../../componentes/MensagemErro';
import { Paginacao } from '../../componentes/Paginacao';
import { useConsulta } from '../../hooks/useConsulta';
import { formatarDinheiro, paraCentavos } from '../../util/dinheiro';
import { formatarDataHora } from '../../util/formato';
import { formatarQuantidade, paraMilesimos } from '../../util/quantidade';

function origem(m: Movimentacao): string {
  if (m.origem === 'VENDA') return m.tipo === 'ENTRADA' ? 'Devolução de venda' : 'Venda';
  if (m.origem === 'ORDEM_SERVICO') return `OS ${m.ordemServicoId ?? ''}`;
  return 'Manual';
}

/** Kardex do produto: cada entrada e saída com o saldo depois dela. Preço e valor só para quem vê custo. */
export function HistoricoDialogo({ produto, aoFechar }: { produto: Produto; aoFechar: () => void }) {
  const [pagina, setPagina] = useState(0);
  const consulta = useConsulta(() => historicoProduto(produto.id, pagina), String(pagina));
  const comValor = consulta.dados?.content.some((m) => m.valorTotal !== undefined) ?? false;
  const qtd = (q: number) => formatarQuantidade(paraMilesimos(q), produto.unidade);

  return (
    <Dialogo titulo={`Histórico de ${produto.sku}`} aoFechar={aoFechar} largura={860}>
      <p className="suave">{produto.nome}</p>
      <MensagemErro erro={consulta.erro} />
      {consulta.dados && consulta.dados.content.length === 0 && <p className="suave">Nenhuma movimentação ainda.</p>}
      {consulta.dados && consulta.dados.content.length > 0 && (
        <div className="tabela">
          <table>
            <thead>
              <tr>
                <th>Data</th>
                <th>Origem</th>
                <th className="num">Quantidade</th>
                {comValor && <th className="num">Valor</th>}
                <th className="num">Saldo</th>
                <th>Usuário</th>
                <th>Observação</th>
              </tr>
            </thead>
            <tbody>
              {consulta.dados.content.map((m) => (
                <tr key={m.id}>
                  <td>{formatarDataHora(m.dataMovimentacao)}</td>
                  <td>{origem(m)}</td>
                  <td className={`num ${m.tipo === 'ENTRADA' ? 'positivo' : 'negativo'}`}>
                    {m.tipo === 'ENTRADA' ? '+' : '−'}
                    {qtd(m.quantidade)}
                  </td>
                  {comValor && <td className="num">{m.valorTotal === undefined ? '' : formatarDinheiro(paraCentavos(m.valorTotal))}</td>}
                  <td className="num">{qtd(m.saldoApos)}</td>
                  <td>{m.usuario ?? ''}</td>
                  <td>{m.observacao}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {consulta.dados && <Paginacao pagina={consulta.dados.page} aoMudar={setPagina} />}
    </Dialogo>
  );
}
