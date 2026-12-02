import { useState } from 'react';
import { Link } from 'react-router';
import type { TipoMovimentoCaixa } from '../../api/caixas';
import { comprovanteFechamento } from '../../api/relatorios';
import type { Caixa } from '../../api/tipos';
import { imprimirHtml } from '../../componentes/comprovante';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useEnvio } from '../../hooks/useEnvio';
import { formatarDinheiro, paraCentavos } from '../../util/dinheiro';
import { formatarDataHora } from '../../util/formato';
import { nomeDaForma } from '../venda/pagamento';
import { FechamentoDialogo, MovimentoCaixaDialogo } from './Dialogos';
import { resumirMovimentos, situacaoDiferenca } from './fechamento';

const dinheiro = (v: number) => formatarDinheiro(paraCentavos(v));

/** Diferença com sinal e a palavra (cor não basta para quem não distingue vermelho e verde). */
export function Diferenca({ valor }: { valor: number }) {
  const centavos = paraCentavos(valor);
  const s = situacaoDiferenca(centavos);
  const texto = s === 'confere' ? 'confere' : `${s} de ${formatarDinheiro(Math.abs(centavos))}`;
  return <span className={s === 'falta' ? 'negativo' : s === 'sobra' ? 'aviso-texto' : 'positivo'}>{texto}</span>;
}

/** Imprime o resumo do fechamento (cupom de 80 mm), para conferir com a gaveta e assinar. */
export function ImprimirFechamento({ caixaId, rotulo = 'Imprimir fechamento' }: { caixaId: number; rotulo?: string }) {
  const impressao = useEnvio();
  return (
    <>
      <button
        type="button"
        className="secundario"
        disabled={impressao.enviando}
        onClick={() => void impressao.executar(async () => imprimirHtml(await comprovanteFechamento(caixaId)))}
      >
        {impressao.enviando ? 'Abrindo impressão…' : rotulo}
      </button>
      <MensagemErro erro={impressao.erro} />
    </>
  );
}

/** Conferência do fechamento: esperado × contado por forma. */
export function ResultadoFechamento({ caixa }: { caixa: Caixa }) {
  return (
    <div className="pilha">
      <div className="tabela">
        <table>
          <thead>
            <tr>
              <th>Forma</th>
              <th className="num">Esperado</th>
              <th className="num">Contado</th>
              <th className="num">Diferença</th>
            </tr>
          </thead>
          <tbody>
            {caixa.conferencias.map((c) => (
              <tr key={c.forma}>
                <td>{nomeDaForma(c.forma)}</td>
                <td className="num">{dinheiro(c.valorEsperado)}</td>
                <td className="num">{dinheiro(c.valorContado)}</td>
                <td className="num">
                  <Diferenca valor={c.diferenca} />
                </td>
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr>
              <th>Total</th>
              <th className="num">{dinheiro(caixa.totalEsperado ?? 0)}</th>
              <th className="num">{dinheiro(caixa.totalContado ?? 0)}</th>
              <th className="num">
                <Diferenca valor={caixa.diferenca ?? 0} />
              </th>
            </tr>
          </tfoot>
        </table>
      </div>
      <p className="suave">
        Fechado em {caixa.dataFechamento && formatarDataHora(caixa.dataFechamento)} por {caixa.fechadoPor}
        {caixa.observacaoFechamento && ` · “${caixa.observacaoFechamento}”`}
      </p>
      <div className="acoes">
        <ImprimirFechamento caixaId={caixa.id} />
      </div>
    </div>
  );
}

interface Props {
  caixa: Caixa;
  /** dono do caixa, ou ADMIN (operador que saiu sem fechar) */
  podeOperar: boolean;
  aoMudar: (caixa: Caixa) => void;
}

/** Situação do caixa, sangrias e suprimentos, e o fechamento. */
export function PainelCaixa({ caixa, podeOperar, aoMudar }: Props) {
  const [dialogo, setDialogo] = useState<TipoMovimentoCaixa | 'fechar' | null>(null);
  const { sangrias, suprimentos } = resumirMovimentos(caixa);
  const aberto = caixa.status === 'ABERTO';

  return (
    <div className="pilha">
      <dl className="resumo">
        <div>
          <dt>Caixa</dt>
          <dd>
            nº {caixa.id} · {caixa.operador} <span className={`etiqueta ${aberto ? 'ok' : ''}`}>{aberto ? 'aberto' : 'fechado'}</span>
          </dd>
        </div>
        <div>
          <dt>Abertura</dt>
          <dd>{formatarDataHora(caixa.dataAbertura)}</dd>
        </div>
        <div>
          <dt>Fundo de troco</dt>
          <dd>{dinheiro(caixa.fundoTroco)}</dd>
        </div>
        <div>
          <dt>Suprimentos</dt>
          <dd>{formatarDinheiro(suprimentos)}</dd>
        </div>
        <div>
          <dt>Sangrias</dt>
          <dd>{formatarDinheiro(sangrias)}</dd>
        </div>
      </dl>

      {aberto && podeOperar && (
        <div className="acoes">
          <button type="button" className="secundario" onClick={() => setDialogo('suprimento')}>
            Suprimento
          </button>
          <button type="button" className="secundario" onClick={() => setDialogo('sangria')}>
            Sangria
          </button>
          <button type="button" onClick={() => setDialogo('fechar')}>
            Fechar caixa
          </button>
        </div>
      )}

      {!aberto && <ResultadoFechamento caixa={caixa} />}

      {caixa.movimentos.length > 0 && (
        <details>
          <summary>
            {caixa.movimentos.length} {caixa.movimentos.length === 1 ? 'movimento' : 'movimentos'} de gaveta
          </summary>
          <div className="tabela">
            <table>
              <thead>
                <tr>
                  <th>Data</th>
                  <th>Tipo</th>
                  <th className="num">Valor</th>
                  <th>Motivo</th>
                  <th>Usuário</th>
                </tr>
              </thead>
              <tbody>
                {caixa.movimentos.map((m) => (
                  <tr key={m.id}>
                    <td>{formatarDataHora(m.dataHora)}</td>
                    <td>{m.tipo === 'SANGRIA' ? 'Sangria' : 'Suprimento'}</td>
                    <td className="num">{dinheiro(m.valor)}</td>
                    <td>{m.motivo}</td>
                    <td>{m.usuario}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </details>
      )}

      <p>
        <Link to={`/vendas?caixa=${caixa.id}`}>Ver as vendas deste caixa</Link>
      </p>

      {(dialogo === 'sangria' || dialogo === 'suprimento') && (
        <MovimentoCaixaDialogo
          caixa={caixa}
          tipo={dialogo}
          aoFechar={() => setDialogo(null)}
          aoConcluir={(c) => {
            setDialogo(null);
            aoMudar(c);
          }}
        />
      )}
      {dialogo === 'fechar' && (
        <FechamentoDialogo
          caixa={caixa}
          aoFechar={() => setDialogo(null)}
          aoFechado={(c) => {
            setDialogo(null);
            aoMudar(c);
          }}
        />
      )}
    </div>
  );
}
