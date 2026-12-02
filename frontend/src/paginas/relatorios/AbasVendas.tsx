import type { ReactNode } from 'react';
import { baixarRelatorioVendas, relatorioVendas, type TipoRelatorioVendas } from '../../api/relatorios';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useConsulta } from '../../hooks/useConsulta';
import { useEnvio } from '../../hooks/useEnvio';
import { formatarDinheiro, paraCentavos } from '../../util/dinheiro';
import { formatarDataHora } from '../../util/formato';
import { formatarQuantidade, paraMilesimos } from '../../util/quantidade';
import { Diferenca, ImprimirFechamento } from '../caixa/PainelCaixa';
import { nomeDaForma } from '../venda/pagamento';
import { formatarDia, nomeCsv, paramsRelatorio, type FiltroRelatorio } from './relatorios';

const dinheiro = (v: number) => formatarDinheiro(paraCentavos(v));
const qtd = (v: number | null, unidade: Parameters<typeof formatarQuantidade>[1] | null) =>
  v === null || unidade === null ? '' : formatarQuantidade(paraMilesimos(v), unidade);

export interface PropsAba {
  filtro: FiltroRelatorio;
  /** ADMIN e VENDAS: o filtro de operador vai para a API; o CAIXA recebe só os próprios dados */
  veTodos: boolean;
}

/** Busca um relatório de vendas sempre que o filtro muda. */
function useRelatorio<K extends TipoRelatorioVendas>(tipo: K, { filtro, veTodos }: PropsAba) {
  const params = paramsRelatorio(filtro, veTodos);
  return useConsulta(() => relatorioVendas(tipo, params), `${tipo}?${params}`);
}

/** Botão "Exportar CSV" do relatório, com o mesmo filtro da tela. */
function BotaoCsv({ tipo, base, filtro, veTodos }: PropsAba & { tipo: TipoRelatorioVendas; base: string }) {
  const envio = useEnvio();
  return (
    <span className="acoes">
      <button
        type="button"
        className="secundario"
        disabled={envio.enviando}
        onClick={() =>
          void envio.executar(() => baixarRelatorioVendas(tipo, paramsRelatorio(filtro, veTodos), nomeCsv(base, filtro, veTodos)))
        }
      >
        {envio.enviando ? 'Gerando…' : 'Exportar CSV'}
      </button>
      <MensagemErro erro={envio.erro} />
    </span>
  );
}

function Secao({ titulo, csv, children }: { titulo: string; csv: ReactNode; children: ReactNode }) {
  return (
    <section className="pilha">
      <div className="cabecalho">
        <h2>{titulo}</h2>
        {csv}
      </div>
      {children}
    </section>
  );
}

function Carregando({ erro, vazio, carregando }: { erro: unknown; vazio: boolean; carregando: boolean }) {
  if (erro) return <MensagemErro erro={erro} />;
  if (carregando && vazio) return <p className="carregando">Carregando…</p>;
  return null;
}

// ---------- vendas: totais, por forma, por operador e por dia ----------

export function AbaVendas(props: PropsAba) {
  const dias = useRelatorio('periodo', props);
  const formas = useRelatorio('formas', props);
  const operadores = useRelatorio('operadores', props);
  const t = dias.dados?.total;

  return (
    <div className="pilha">
      <Carregando erro={dias.erro} vazio={!dias.dados} carregando={dias.carregando} />
      {t && (
        <dl className="resumo cartao-largo">
          <div>
            <dt>Vendas</dt>
            <dd>{t.vendas}</dd>
          </div>
          <div>
            <dt>Vendido</dt>
            <dd>{dinheiro(t.vendido)}</dd>
          </div>
          <div>
            <dt>Descontos dados</dt>
            <dd>{dinheiro(t.descontos)}</dd>
          </div>
          <div>
            <dt>Cancelado e devolvido</dt>
            <dd className={t.devolvido > 0 ? 'negativo' : undefined}>
              {dinheiro(t.devolvido)} ({t.devolucoes})
            </dd>
          </div>
          <div>
            <dt>Líquido</dt>
            <dd>
              <strong>{dinheiro(t.liquido)}</strong>
            </dd>
          </div>
          <div>
            <dt>Ticket médio</dt>
            <dd>{dinheiro(t.ticketMedio)}</dd>
          </div>
        </dl>
      )}
      <p className="suave dica">
        Cancelamentos e devoluções contam no dia em que foram feitos, não no dia da venda. O dinheiro aparece sem o troco.
      </p>

      <Secao titulo="Por forma de pagamento" csv={<BotaoCsv tipo="formas" base="vendas-por-forma" {...props} />}>
        <Carregando erro={formas.erro} vazio={!formas.dados} carregando={formas.carregando} />
        {formas.dados && (
          <div className="tabela" aria-busy={formas.carregando}>
            <table>
              <thead>
                <tr>
                  <th>Forma</th>
                  <th className="num">Vendas</th>
                  <th className="num">Recebido</th>
                  <th className="num">Devoluções</th>
                  <th className="num">Reembolsado</th>
                  <th className="num">Líquido</th>
                </tr>
              </thead>
              <tbody>
                {formas.dados.linhas.map((f) => (
                  <tr key={f.forma}>
                    <td>{f.forma && nomeDaForma(f.forma)}</td>
                    <td className="num">{f.vendas}</td>
                    <td className="num">{dinheiro(f.recebido)}</td>
                    <td className="num">{f.devolucoes}</td>
                    <td className="num">{dinheiro(f.reembolsado)}</td>
                    <td className="num">{dinheiro(f.liquido)}</td>
                  </tr>
                ))}
              </tbody>
              <tfoot>
                <tr>
                  <th>Total</th>
                  <th className="num">{formas.dados.total.vendas}</th>
                  <th className="num">{dinheiro(formas.dados.total.recebido)}</th>
                  <th className="num">{formas.dados.total.devolucoes}</th>
                  <th className="num">{dinheiro(formas.dados.total.reembolsado)}</th>
                  <th className="num">{dinheiro(formas.dados.total.liquido)}</th>
                </tr>
              </tfoot>
            </table>
          </div>
        )}
      </Secao>

      <Secao titulo="Por operador" csv={<BotaoCsv tipo="operadores" base="vendas-por-operador" {...props} />}>
        <Carregando erro={operadores.erro} vazio={!operadores.dados} carregando={operadores.carregando} />
        {operadores.dados && operadores.dados.linhas.length === 0 && <p className="vazio">Nenhuma venda no período.</p>}
        {operadores.dados && operadores.dados.linhas.length > 0 && (
          <div className="tabela" aria-busy={operadores.carregando}>
            <table>
              <thead>
                <tr>
                  <th>Operador</th>
                  <th className="num">Vendas</th>
                  <th className="num">Vendido</th>
                  <th className="num">Devolvido</th>
                  <th className="num">Líquido</th>
                  <th className="num">Ticket médio</th>
                </tr>
              </thead>
              <tbody>
                {operadores.dados.linhas.map((o) => (
                  <tr key={o.operador}>
                    <td>
                      {o.nome} <span className="suave">({o.operador})</span>
                    </td>
                    <td className="num">{o.vendas}</td>
                    <td className="num">{dinheiro(o.vendido)}</td>
                    <td className="num">{o.devolvido > 0 ? dinheiro(o.devolvido) : ''}</td>
                    <td className="num">{dinheiro(o.liquido)}</td>
                    <td className="num">{dinheiro(o.ticketMedio)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Secao>

      <Secao titulo="Por dia" csv={<BotaoCsv tipo="periodo" base="vendas-por-dia" {...props} />}>
        {dias.dados && dias.dados.linhas.length === 0 && <p className="vazio">Nenhuma venda no período.</p>}
        {dias.dados && dias.dados.linhas.length > 0 && (
          <div className="tabela" aria-busy={dias.carregando}>
            <table>
              <thead>
                <tr>
                  <th>Dia</th>
                  <th className="num">Vendas</th>
                  <th className="num">Bruto</th>
                  <th className="num">Descontos</th>
                  <th className="num">Vendido</th>
                  <th className="num">Devolvido</th>
                  <th className="num">Líquido</th>
                </tr>
              </thead>
              <tbody>
                {dias.dados.linhas.map((d) => (
                  <tr key={d.dia}>
                    <td>{d.dia && formatarDia(d.dia)}</td>
                    <td className="num">{d.vendas}</td>
                    <td className="num">{dinheiro(d.bruto)}</td>
                    <td className="num">{d.descontos > 0 ? dinheiro(d.descontos) : ''}</td>
                    <td className="num">{dinheiro(d.vendido)}</td>
                    <td className="num">{d.devolvido > 0 ? dinheiro(d.devolvido) : ''}</td>
                    <td className="num">{dinheiro(d.liquido)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Secao>
    </div>
  );
}

// ---------- mais vendidos ----------

export function AbaProdutos(props: PropsAba) {
  const r = useRelatorio('produtos', props);
  return (
    <Secao titulo="Produtos mais vendidos" csv={<BotaoCsv tipo="produtos" base="produtos-mais-vendidos" {...props} />}>
      <p className="suave dica">Pelo valor líquido: já com o desconto da venda repartido entre os itens e sem o que voltou.</p>
      <Carregando erro={r.erro} vazio={!r.dados} carregando={r.carregando} />
      {r.dados && r.dados.linhas.length === 0 && <p className="vazio">Nenhum produto vendido no período.</p>}
      {r.dados && r.dados.linhas.length > 0 && (
        <div className="tabela" aria-busy={r.carregando}>
          <table>
            <thead>
              <tr>
                <th className="num">#</th>
                <th>SKU</th>
                <th>Produto</th>
                <th className="num">Qtd. vendida</th>
                <th className="num">Vendido</th>
                <th className="num">Qtd. devolvida</th>
                <th className="num">Devolvido</th>
                <th className="num">Qtd. líquida</th>
                <th className="num">Líquido</th>
              </tr>
            </thead>
            <tbody>
              {r.dados.linhas.map((p, i) => (
                <tr key={p.produtoId}>
                  <td className="num">{i + 1}</td>
                  <td className="mono">{p.sku}</td>
                  <td>{p.nome}</td>
                  <td className="num">{qtd(p.quantidadeVendida, p.unidade)}</td>
                  <td className="num">{dinheiro(p.valorVendido)}</td>
                  <td className="num">{p.quantidadeDevolvida ? qtd(p.quantidadeDevolvida, p.unidade) : ''}</td>
                  <td className="num">{p.valorDevolvido > 0 ? dinheiro(p.valorDevolvido) : ''}</td>
                  <td className="num">{qtd(p.quantidadeLiquida, p.unidade)}</td>
                  <td className="num">
                    <strong>{dinheiro(p.valorLiquido)}</strong>
                  </td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr>
                <th colSpan={4}>Total</th>
                <th className="num">{dinheiro(r.dados.total.valorVendido)}</th>
                <th />
                <th className="num">{dinheiro(r.dados.total.valorDevolvido)}</th>
                <th />
                <th className="num">{dinheiro(r.dados.total.valorLiquido)}</th>
              </tr>
            </tfoot>
          </table>
        </div>
      )}
    </Secao>
  );
}

// ---------- cancelamentos e devoluções ----------

export function AbaDevolucoes(props: PropsAba) {
  const r = useRelatorio('devolucoes', props);
  return (
    <Secao titulo="Cancelamentos e devoluções" csv={<BotaoCsv tipo="devolucoes" base="cancelamentos-e-devolucoes" {...props} />}>
      <Carregando erro={r.erro} vazio={!r.dados} carregando={r.carregando} />
      {r.dados && r.dados.linhas.length === 0 && <p className="vazio">Nenhum cancelamento ou devolução no período.</p>}
      {r.dados && r.dados.linhas.length > 0 && (
        <>
          <dl className="resumo">
            <div>
              <dt>Cancelamentos</dt>
              <dd>{r.dados.total.cancelamentos}</dd>
            </div>
            <div>
              <dt>Devoluções</dt>
              <dd>{r.dados.total.devolucoes}</dd>
            </div>
            <div>
              <dt>Valor devolvido</dt>
              <dd className="negativo">{dinheiro(r.dados.total.valor)}</dd>
            </div>
            {r.dados.total.porForma.map((f) => (
              <div key={f.forma}>
                <dt>em {nomeDaForma(f.forma)}</dt>
                <dd>{dinheiro(f.valor)}</dd>
              </div>
            ))}
          </dl>
          <div className="tabela" aria-busy={r.carregando}>
            <table>
              <thead>
                <tr>
                  <th>Data</th>
                  <th>Tipo</th>
                  <th className="num">Venda</th>
                  <th>Operador</th>
                  <th>Feito por</th>
                  <th>Motivo</th>
                  <th>Itens</th>
                  <th>Reembolso</th>
                  <th className="num">Valor</th>
                </tr>
              </thead>
              <tbody>
                {r.dados.linhas.map((d) => (
                  <tr key={d.id}>
                    <td>{formatarDataHora(d.dataHora)}</td>
                    <td>
                      <span className={`etiqueta ${d.tipo === 'CANCELAMENTO' ? 'cancelada' : ''}`}>
                        {d.tipo === 'CANCELAMENTO' ? 'cancelamento' : 'devolução'}
                      </span>
                    </td>
                    <td className="num">{d.vendaNumero}</td>
                    <td>{d.operador}</td>
                    <td>{d.usuario}</td>
                    <td>{d.motivo}</td>
                    <td>{d.itens.map((i) => `${i.sku} ${formatarQuantidade(paraMilesimos(i.quantidade), i.unidade)}`).join(', ')}</td>
                    <td>{d.reembolsos.map((x) => `${nomeDaForma(x.forma)} ${dinheiro(x.valor)}`).join(', ')}</td>
                    <td className="num">{dinheiro(d.valor)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </Secao>
  );
}

// ---------- fechamentos de caixa ----------

export function AbaCaixas(props: PropsAba) {
  const r = useRelatorio('caixas', props);
  return (
    <Secao titulo="Fechamentos de caixa" csv={<BotaoCsv tipo="caixas" base="fechamentos-de-caixa" {...props} />}>
      <p className="suave dica">
        Caixas fechados no período. “Imprimir” gera o resumo de 80 mm com a conta do esperado de cada forma, para conferir com
        a gaveta e os extratos e assinar.
      </p>
      <Carregando erro={r.erro} vazio={!r.dados} carregando={r.carregando} />
      {r.dados && r.dados.linhas.length === 0 && <p className="vazio">Nenhum caixa fechado no período.</p>}
      {r.dados && r.dados.linhas.length > 0 && (
        <>
          <div className="tabela" aria-busy={r.carregando}>
            <table>
              <thead>
                <tr>
                  <th className="num">Caixa</th>
                  <th>Operador</th>
                  <th>Abertura</th>
                  <th>Fechamento</th>
                  <th className="num">Vendas</th>
                  <th className="num">Esperado</th>
                  <th className="num">Contado</th>
                  <th className="num">Diferença</th>
                  <th aria-label="Ações" />
                </tr>
              </thead>
              <tbody>
                {r.dados.linhas.map((c) => (
                  <tr key={c.caixaId}>
                    <td className="num">{c.caixaId}</td>
                    <td>{c.operador}</td>
                    <td>{formatarDataHora(c.dataAbertura)}</td>
                    <td>
                      {formatarDataHora(c.dataFechamento)}
                      {c.fechadoPor !== c.operador && <span className="suave"> por {c.fechadoPor}</span>}
                    </td>
                    <td className="num">{c.vendas}</td>
                    <td className="num">{dinheiro(c.totalEsperado)}</td>
                    <td className="num">{dinheiro(c.totalContado)}</td>
                    <td className="num">
                      <Diferenca valor={c.diferenca} />
                    </td>
                    <td className="acoes-linha">
                      <ImprimirFechamento caixaId={c.caixaId} rotulo="Imprimir" />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <h3>Total por forma de pagamento</h3>
          <div className="tabela">
            <table>
              <thead>
                <tr>
                  <th>Forma</th>
                  <th className="num">Vendas</th>
                  <th className="num">Reembolsos</th>
                  <th className="num">Esperado</th>
                  <th className="num">Contado</th>
                  <th className="num">Diferença</th>
                </tr>
              </thead>
              <tbody>
                {r.dados.total.formas.map((f) => (
                  <tr key={f.forma}>
                    <td>{nomeDaForma(f.forma)}</td>
                    <td className="num">{dinheiro(f.vendas)}</td>
                    <td className="num">{dinheiro(f.reembolsos)}</td>
                    <td className="num">{dinheiro(f.esperado)}</td>
                    <td className="num">{dinheiro(f.contado)}</td>
                    <td className="num">
                      <Diferenca valor={f.diferenca} />
                    </td>
                  </tr>
                ))}
              </tbody>
              <tfoot>
                <tr>
                  <th colSpan={3}>
                    Total ({r.dados.total.caixas} {r.dados.total.caixas === 1 ? 'caixa' : 'caixas'})
                  </th>
                  <th className="num">{dinheiro(r.dados.total.esperado)}</th>
                  <th className="num">{dinheiro(r.dados.total.contado)}</th>
                  <th className="num">
                    <Diferenca valor={r.dados.total.diferenca} />
                  </th>
                </tr>
              </tfoot>
            </table>
          </div>
        </>
      )}
    </Secao>
  );
}
