import { baixarCurvaAbc, baixarValorEstoque, baixoEstoque, curvaAbc, valorEstoque } from '../../api/relatorios';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useConsulta } from '../../hooks/useConsulta';
import { useEnvio } from '../../hooks/useEnvio';
import { formatarDinheiro, paraCentavos } from '../../util/dinheiro';
import { formatarQuantidade, paraMilesimos } from '../../util/quantidade';
import type { FiltroRelatorio } from './relatorios';

const dinheiro = (v: number) => formatarDinheiro(paraCentavos(v));
const PERCENTUAL = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

function BotaoCsv({ baixar }: { baixar: () => Promise<void> }) {
  const envio = useEnvio();
  return (
    <span className="acoes">
      <button type="button" className="secundario" disabled={envio.enviando} onClick={() => void envio.executar(baixar)}>
        {envio.enviando ? 'Gerando…' : 'Exportar CSV'}
      </button>
      <MensagemErro erro={envio.erro} />
    </span>
  );
}

/** Foto do estoque agora: abaixo do mínimo (todos) e valor do estoque (só quem vê custo). */
export function AbaEstoque({ veValor }: { veValor: boolean }) {
  const baixo = useConsulta(baixoEstoque, 'baixo-estoque');
  const valor = useConsulta(() => (veValor ? valorEstoque() : Promise.resolve(null)), `valor|${veValor}`);

  return (
    <div className="pilha">
      <section className="pilha">
        <h2>Abaixo do estoque mínimo</h2>
        <MensagemErro erro={baixo.erro} />
        {baixo.dados && baixo.dados.length === 0 && <p className="vazio">Nenhum produto abaixo do mínimo.</p>}
        {baixo.dados && baixo.dados.length > 0 && (
          <div className="tabela">
            <table>
              <thead>
                <tr>
                  <th>SKU</th>
                  <th>Produto</th>
                  <th className="num">Saldo</th>
                  <th className="num">Mínimo</th>
                </tr>
              </thead>
              <tbody>
                {baixo.dados.map((p) => (
                  <tr key={p.id}>
                    <td className="mono">{p.sku}</td>
                    <td>{p.nome}</td>
                    <td className="num negativo">{formatarQuantidade(paraMilesimos(p.quantidadeEstoque), p.unidade)}</td>
                    <td className="num">{formatarQuantidade(paraMilesimos(p.estoqueMinimo), p.unidade)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {veValor && (
        <section className="pilha">
          <div className="cabecalho">
            <h2>Valor do estoque</h2>
            <BotaoCsv baixar={baixarValorEstoque} />
          </div>
          <MensagemErro erro={valor.erro} />
          {valor.dados && (
            <>
              <dl className="resumo cartao-largo">
                {valor.dados.totalCusto !== undefined && (
                  <div>
                    <dt>A preço de custo</dt>
                    <dd>{dinheiro(valor.dados.totalCusto)}</dd>
                  </div>
                )}
                <div>
                  <dt>A preço de venda</dt>
                  <dd>{dinheiro(valor.dados.totalVenda)}</dd>
                </div>
                {valor.dados.margemPotencial !== undefined && (
                  <div>
                    <dt>Margem potencial</dt>
                    <dd>{dinheiro(valor.dados.margemPotencial)}</dd>
                  </div>
                )}
              </dl>
              <div className="tabela">
                <table>
                  <thead>
                    <tr>
                      <th>SKU</th>
                      <th>Produto</th>
                      <th className="num">Saldo</th>
                      <th className="num">Valor a custo</th>
                      <th className="num">Valor a venda</th>
                    </tr>
                  </thead>
                  <tbody>
                    {valor.dados.itens.map((i) => (
                      <tr key={i.produtoId}>
                        <td className="mono">{i.sku}</td>
                        <td>{i.nome}</td>
                        <td className="num">{formatarQuantidade(paraMilesimos(i.quantidade), i.unidade)}</td>
                        <td className="num">{i.valorCusto !== undefined && dinheiro(i.valorCusto)}</td>
                        <td className="num">{dinheiro(i.valorVenda)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </section>
      )}
    </div>
  );
}

/** Curva ABC do consumo no período (saídas menos devoluções de venda). */
export function AbaCurvaAbc({ filtro }: { filtro: FiltroRelatorio }) {
  const r = useConsulta(() => curvaAbc(filtro.de, filtro.ate), `${filtro.de}|${filtro.ate}`);
  return (
    <section className="pilha">
      <div className="cabecalho">
        <h2>Curva ABC</h2>
        <BotaoCsv baixar={() => baixarCurvaAbc(filtro.de, filtro.ate)} />
      </div>
      <p className="suave dica">
        Valor que saiu do estoque no período (vendas, ordens de serviço e saídas manuais), menos as devoluções de venda. A: até
        80% do total; B: até 95%; C: o resto.
      </p>
      <MensagemErro erro={r.erro} />
      {r.dados && r.dados.itens.length === 0 && <p className="vazio">Nenhuma saída no período.</p>}
      {r.dados && r.dados.itens.length > 0 && (
        <div className="tabela" aria-busy={r.carregando}>
          <table>
            <thead>
              <tr>
                <th className="num">#</th>
                <th>SKU</th>
                <th>Produto</th>
                <th className="num">Valor</th>
                <th className="num">% do total</th>
                <th className="num">% acumulado</th>
                <th>Classe</th>
              </tr>
            </thead>
            <tbody>
              {r.dados.itens.map((i, n) => (
                <tr key={i.sku}>
                  <td className="num">{n + 1}</td>
                  <td className="mono">{i.sku}</td>
                  <td>{i.nome}</td>
                  <td className="num">{dinheiro(i.valor)}</td>
                  <td className="num">{PERCENTUAL.format(i.percentual)}%</td>
                  <td className="num">{PERCENTUAL.format(i.percentualAcumulado)}%</td>
                  <td>
                    <span className={`etiqueta ${i.classe === 'A' ? 'ok' : ''}`}>{i.classe}</span>
                  </td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr>
                <th colSpan={3}>Total</th>
                <th className="num">{dinheiro(r.dados.total)}</th>
                <th colSpan={3} />
              </tr>
            </tfoot>
          </table>
        </div>
      )}
    </section>
  );
}
