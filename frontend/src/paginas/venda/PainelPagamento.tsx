import { useEffect, useRef, useState, type KeyboardEvent } from 'react';
import type { FormaPagamento } from '../../api/tipos';
import { MensagemErro } from '../../componentes/MensagemErro';
import { dinheiroParaEdicao, formatarDinheiro, lerDinheiro } from '../../util/dinheiro';
import { adicionarPagamento, FORMAS, nomeDaForma, situacao, type PagamentoTela } from './pagamento';

interface Props {
  total: number;
  pagamentos: PagamentoTela[];
  aoMudar: (pagamentos: PagamentoTela[]) => void;
  aoFinalizar: () => void;
  aoFechar: () => void;
  enviando: boolean;
  erro: unknown;
}

/**
 * Teclado: 1–4 escolhem a forma e abrem o valor (já com o que falta); Enter no valor inclui;
 * Enter ou F4 finalizam; Backspace tira o último pagamento; Esc volta para a venda.
 */
export function PainelPagamento({ total, pagamentos, aoMudar, aoFinalizar, aoFechar, enviando, erro }: Props) {
  const [forma, setForma] = useState<FormaPagamento | null>(null);
  const [valor, setValor] = useState('');
  const [valorInvalido, setValorInvalido] = useState(false);
  const painel = useRef<HTMLDivElement>(null);
  const campoValor = useRef<HTMLInputElement>(null);
  const s = situacao(total, pagamentos);

  useEffect(() => {
    if (forma) {
      campoValor.current?.focus();
      campoValor.current?.select();
    } else {
      painel.current?.focus();
    }
  }, [forma]);

  function escolher(f: FormaPagamento) {
    setForma(f);
    setValor(dinheiroParaEdicao(s.falta));
    setValorInvalido(false);
  }

  function incluir() {
    const centavos = lerDinheiro(valor);
    if (!forma || centavos === null || centavos <= 0) {
      setValorInvalido(true);
      return;
    }
    aoMudar(adicionarPagamento(pagamentos, forma, centavos));
    setForma(null);
  }

  function aoTeclarPainel(e: KeyboardEvent<HTMLDivElement>) {
    const tratar = () => {
      e.preventDefault();
      e.stopPropagation();
    };
    if (e.target === campoValor.current) {
      if (e.key === 'Enter') {
        tratar();
        incluir();
      } else if (e.key === 'Escape') {
        tratar();
        setForma(null);
      } else if (e.key === 'F4') {
        tratar();
      }
      return;
    }
    const atalho = FORMAS.find((f) => f.tecla === e.key);
    if (atalho) {
      tratar();
      escolher(atalho.forma);
    } else if (e.key === 'Enter' || e.key === 'F4') {
      tratar();
      if (s.pronto && !enviando) aoFinalizar();
    } else if (e.key === 'Backspace' || e.key === 'Delete') {
      tratar();
      aoMudar(pagamentos.slice(0, -1));
    } else if (e.key === 'Escape') {
      tratar();
      aoFechar();
    }
  }

  return (
    <div className="sobreposicao">
      <div
        ref={painel}
        className="painel-pagamento"
        role="dialog"
        aria-modal="true"
        aria-labelledby="titulo-pagamento"
        tabIndex={-1}
        onKeyDown={aoTeclarPainel}
      >
        <h2 id="titulo-pagamento">Pagamento</h2>
        <div className="total">
          <span>Total</span>
          <strong>{formatarDinheiro(total)}</strong>
        </div>

        <div className="formas">
          {FORMAS.map((f) => (
            <button
              key={f.forma}
              type="button"
              className={forma === f.forma ? 'ativa' : 'secundario'}
              onClick={() => escolher(f.forma)}
            >
              <kbd>{f.tecla}</kbd> {f.nome}
            </button>
          ))}
        </div>

        {forma && (
          <label className="valor">
            {forma === 'DINHEIRO' ? 'Valor recebido em dinheiro' : `Valor em ${nomeDaForma(forma)}`} (R$) —{' '}
            <kbd>Enter</kbd> inclui
            <input
              ref={campoValor}
              value={valor}
              onChange={(e) => {
                setValor(e.target.value);
                setValorInvalido(false);
              }}
              inputMode="decimal"
              autoComplete="off"
              aria-invalid={valorInvalido}
              className={valorInvalido ? 'invalido' : ''}
            />
          </label>
        )}

        {pagamentos.length > 0 && (
          <table className="pagamentos">
            <tbody>
              {pagamentos.map((p, i) => (
                <tr key={p.forma}>
                  <td>{nomeDaForma(p.forma)}</td>
                  <td className="num">{formatarDinheiro(p.valor)}</td>
                  <td>
                    <button
                      type="button"
                      className="remover"
                      aria-label={`Remover pagamento em ${nomeDaForma(p.forma)}`}
                      onClick={() => aoMudar(pagamentos.filter((_, j) => j !== i))}
                    >
                      ×
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}

        <dl className="situacao">
          <dt>Pago</dt>
          <dd>{formatarDinheiro(s.pago)}</dd>
          <dt>Falta</dt>
          <dd className={s.falta > 0 ? 'falta' : ''}>{formatarDinheiro(s.falta)}</dd>
          <dt>Troco</dt>
          <dd className="troco">{formatarDinheiro(s.troco)}</dd>
        </dl>

        {s.problemas.map((p) => (
          <p key={p} className="mensagem erro">
            {p}
          </p>
        ))}
        <MensagemErro erro={erro} />

        <div className="acoes">
          <button type="button" className="secundario" onClick={aoFechar}>
            Voltar <kbd>Esc</kbd>
          </button>
          <button type="button" onClick={aoFinalizar} disabled={!s.pronto || enviando}>
            {enviando ? 'Finalizando…' : (
              <>
                Finalizar <kbd>Enter</kbd>
              </>
            )}
          </button>
        </div>
        {!forma && pagamentos.length === 0 && (
          <p className="dica suave">Tecle 1, 2, 3 ou 4 para escolher a forma de pagamento.</p>
        )}
      </div>
    </div>
  );
}
