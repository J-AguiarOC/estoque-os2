import { useEffect, useState, type FormEvent } from 'react';
import type { FormaPagamento, VendaResponse } from '../../api/tipos';
import { buscarVenda, cancelarVenda, comprovanteHtml, devolverItens } from '../../api/vendas';
import { useUsuario } from '../../auth/AuthContext';
import { pode } from '../../auth/permissoes';
import { Campo } from '../../componentes/Campo';
import { imprimirHtml } from '../../componentes/comprovante';
import { Dialogo } from '../../componentes/Dialogo';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useEnvio } from '../../hooks/useEnvio';
import { formatarDinheiro, paraCentavos } from '../../util/dinheiro';
import { formatarDataHora } from '../../util/formato';
import { formatarQuantidade, paraMilesimos } from '../../util/quantidade';
import { nomeDaForma } from '../venda/pagamento';
import { erroMotivo, formasPagas, montarDevolucao, podeDevolver, restante } from './devolucao';

const dinheiro = (v: number) => formatarDinheiro(paraCentavos(v));

interface Props {
  id: number;
  aoFechar: () => void;
  /** depois de cancelar ou devolver: a lista recarrega */
  aoMudar: () => void;
}

/** Detalhe da venda. Cancelar e devolver só aparecem para o ADMIN (a API recusa os demais). */
export function DetalheVenda({ id, aoFechar, aoMudar }: Props) {
  const usuario = useUsuario();
  const admin = pode(usuario.perfil, 'cancelarVenda');
  const [venda, setVenda] = useState<VendaResponse | null>(null);
  const [erro, setErro] = useState<unknown>(null);
  const [modo, setModo] = useState<'ver' | 'cancelar' | 'devolver'>('ver');
  const impressao = useEnvio();

  useEffect(() => {
    buscarVenda(id).then(setVenda, setErro);
  }, [id]);

  function atualizada(v: VendaResponse) {
    setVenda(v);
    setModo('ver');
    aoMudar();
  }

  return (
    <Dialogo titulo={venda ? `Venda nº ${venda.numero}` : 'Venda'} aoFechar={aoFechar} largura={880}>
      <MensagemErro erro={erro} />
      {!venda && !erro && <p className="carregando">Carregando…</p>}
      {venda && (
        <div className="pilha">
          <p className="suave">
            {formatarDataHora(venda.dataHora)} · operador {venda.operador}{venda.clienteNome ? ` · cliente ${venda.clienteNome}` : ''} · caixa {venda.caixaId}{' '}
            <span className={`etiqueta ${venda.status === 'CANCELADA' ? 'cancelada' : 'ok'}`}>
              {venda.status === 'CANCELADA' ? 'cancelada' : 'concluída'}
            </span>
          </p>

          {modo === 'ver' && <Resumo venda={venda} />}
          {modo === 'cancelar' && <Cancelar venda={venda} aoConcluir={atualizada} aoVoltar={() => setModo('ver')} />}
          {modo === 'devolver' && <Devolver venda={venda} aoConcluir={atualizada} aoVoltar={() => setModo('ver')} />}

          {modo === 'ver' && (
            <>
              <MensagemErro erro={impressao.erro} />
              <div className="acoes fim">
                {admin && podeDevolver(venda) && (
                  <button type="button" className="secundario" onClick={() => setModo('devolver')}>
                    Devolver itens
                  </button>
                )}
                {admin && venda.status === 'CONCLUIDA' && (
                  <button type="button" className="secundario perigo" onClick={() => setModo('cancelar')}>
                    Cancelar venda
                  </button>
                )}
                <button
                  type="button"
                  disabled={impressao.enviando}
                  onClick={() => void impressao.executar(async () => imprimirHtml(await comprovanteHtml(venda.id)))}
                >
                  {impressao.enviando ? 'Abrindo impressão…' : 'Reimprimir comprovante'}
                </button>
              </div>
            </>
          )}
        </div>
      )}
    </Dialogo>
  );
}

function Resumo({ venda }: { venda: VendaResponse }) {
  const algoDevolvido = venda.itens.some((i) => i.quantidadeDevolvida > 0);
  const desconto = venda.descontoItens + venda.descontoVenda;
  return (
    <>
      <div className="tabela">
        <table>
          <thead>
            <tr>
              <th>SKU</th>
              <th>Produto</th>
              <th className="num">Qtd.</th>
              <th className="num">Preço</th>
              <th className="num">Desconto</th>
              <th className="num">Total</th>
              {algoDevolvido && <th className="num">Devolvido</th>}
            </tr>
          </thead>
          <tbody>
            {venda.itens.map((i) => (
              <tr key={i.produtoId}>
                <td className="mono">{i.sku}</td>
                <td>{i.nome}</td>
                <td className="num">{formatarQuantidade(paraMilesimos(i.quantidade), i.unidade)}</td>
                <td className="num">{dinheiro(i.precoUnitario)}</td>
                <td className="num">{i.desconto > 0 ? dinheiro(i.desconto) : ''}</td>
                <td className="num">{dinheiro(i.total)}</td>
                {algoDevolvido && (
                  <td className="num">{i.quantidadeDevolvida > 0 && formatarQuantidade(paraMilesimos(i.quantidadeDevolvida), i.unidade)}</td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="duas-colunas">
        <dl className="resumo vertical">
          <div>
            <dt>Subtotal</dt>
            <dd>{dinheiro(venda.subtotal)}</dd>
          </div>
          {desconto > 0 && (
            <div>
              <dt>Descontos</dt>
              <dd>− {dinheiro(desconto)}</dd>
            </div>
          )}
          <div>
            <dt>Total</dt>
            <dd>
              <strong>{dinheiro(venda.total)}</strong>
            </dd>
          </div>
          {venda.valorDevolvido > 0 && (
            <div>
              <dt>Devolvido ao cliente</dt>
              <dd className="negativo">− {dinheiro(venda.valorDevolvido)}</dd>
            </div>
          )}
        </dl>
        <dl className="resumo vertical">
          {venda.pagamentos.map((p, n) => (
            <div key={n}>
              <dt>{nomeDaForma(p.forma)}</dt>
              <dd>{dinheiro(p.valorRecebido)}</dd>
            </div>
          ))}
          {venda.troco > 0 && (
            <div>
              <dt>Troco</dt>
              <dd>{dinheiro(venda.troco)}</dd>
            </div>
          )}
        </dl>
      </div>

      {venda.devolucoes.length > 0 && (
        <section className="pilha">
          <h3>Cancelamento e devoluções</h3>
          <ul className="lista-simples">
            {venda.devolucoes.map((d) => (
              <li key={d.id}>
                <strong>{d.tipo === 'CANCELAMENTO' ? 'Cancelamento' : 'Devolução'}</strong> de {dinheiro(d.valor)} em{' '}
                {formatarDataHora(d.dataHora)} por {d.usuario} — “{d.motivo}”. Reembolso:{' '}
                {d.reembolsos.map((r) => `${nomeDaForma(r.forma)} ${dinheiro(r.valor)}`).join(', ')} (caixa {d.caixaId}).
              </li>
            ))}
          </ul>
        </section>
      )}
    </>
  );
}

interface AcaoProps {
  venda: VendaResponse;
  aoConcluir: (v: VendaResponse) => void;
  aoVoltar: () => void;
}

function Cancelar({ venda, aoConcluir, aoVoltar }: AcaoProps) {
  const [motivo, setMotivo] = useState('');
  const [erro, setErro] = useState<string | null>(null);
  const envio = useEnvio();
  const aDevolver = venda.total - venda.valorDevolvido;

  async function enviar(e: FormEvent) {
    e.preventDefault();
    const m = erroMotivo(motivo);
    setErro(m);
    if (m) return;
    const v = await envio.executar(() => cancelarVenda(venda.id, { motivo: motivo.trim() }));
    if (v) aoConcluir(v);
  }

  return (
    <form className="pilha alerta" onSubmit={enviar} noValidate>
      <h3>Cancelar a venda nº {venda.numero}</h3>
      <p>
        Todos os itens ainda não devolvidos voltam ao estoque e {dinheiro(aDevolver)} volta ao cliente nas formas em que
        foi pago. A venda não é apagada: fica como cancelada, com o motivo.
      </p>
      <Campo rotulo="Motivo" value={motivo} onChange={(e) => setMotivo(e.target.value)} erro={erro ?? undefined} maxLength={255} />
      <MensagemErro erro={envio.erro} />
      <div className="acoes fim">
        <button type="button" className="secundario" onClick={aoVoltar}>
          Voltar
        </button>
        <button type="submit" className="perigo" disabled={envio.enviando}>
          {envio.enviando ? 'Cancelando…' : 'Confirmar cancelamento'}
        </button>
      </div>
    </form>
  );
}

function Devolver({ venda, aoConcluir, aoVoltar }: AcaoProps) {
  const [quantidades, setQuantidades] = useState<Record<number, string>>({});
  const [motivo, setMotivo] = useState('');
  const [reembolsos, setReembolsos] = useState<Partial<Record<FormaPagamento, string>>>({});
  const [erros, setErros] = useState<Partial<Record<string, string>>>({});
  const envio = useEnvio();
  const formas = formasPagas(venda);

  async function enviar(e: FormEvent) {
    e.preventDefault();
    const { req, erros: novos } = montarDevolucao(venda, quantidades, motivo, reembolsos);
    setErros(novos);
    if (!req) return;
    const v = await envio.executar(() => devolverItens(venda.id, req));
    if (v) aoConcluir(v);
  }

  return (
    <form className="pilha alerta" onSubmit={enviar} noValidate>
      <h3>Devolver itens da venda nº {venda.numero}</h3>
      <p className="suave">
        Informe quanto volta de cada item. O valor devolvido inclui a parte do item no desconto da venda e é calculado ao
        confirmar.
      </p>
      <div className="tabela">
        <table>
          <thead>
            <tr>
              <th>Produto</th>
              <th className="num">Pode devolver</th>
              <th className="num">Devolver</th>
            </tr>
          </thead>
          <tbody>
            {venda.itens.map((i) => {
              const resta = restante(i);
              const erro = erros[`item.${i.produtoId}`];
              return (
                <tr key={i.produtoId}>
                  <td>
                    <span className="mono">{i.sku}</span> {i.nome}
                  </td>
                  <td className="num">{formatarQuantidade(resta, i.unidade)}</td>
                  <td className="num">
                    {resta > 0 && (
                      <input
                        className="campo-edicao qtd"
                        aria-label={`Quantidade a devolver de ${i.sku}`}
                        aria-invalid={erro ? true : undefined}
                        title={erro}
                        inputMode="decimal"
                        value={quantidades[i.produtoId] ?? ''}
                        onChange={(e) => setQuantidades((q) => ({ ...q, [i.produtoId]: e.target.value }))}
                      />
                    )}
                    {erro && <small className="erro-campo bloco">{erro}</small>}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      {erros.itens && <p className="erro-campo">{erros.itens}</p>}
      <Campo rotulo="Motivo" value={motivo} onChange={(e) => setMotivo(e.target.value)} erro={erros.motivo} maxLength={255} />
      {formas.length > 1 && (
        <fieldset className="pilha">
          <legend>Reembolso por forma (venda paga em mais de uma forma)</legend>
          <p className="suave dica">A soma precisa ser igual ao valor devolvido. Se não bater, a mensagem mostra o valor certo.</p>
          <div className="form-grade">
            {formas.map((f) => (
              <Campo
                key={f}
                rotulo={`${nomeDaForma(f)} (R$)`}
                value={reembolsos[f] ?? ''}
                onChange={(e) => setReembolsos((r) => ({ ...r, [f]: e.target.value }))}
                erro={erros[`reembolso.${f}`]}
                inputMode="decimal"
                placeholder="0,00"
              />
            ))}
          </div>
        </fieldset>
      )}
      <MensagemErro erro={envio.erro} />
      <div className="acoes fim">
        <button type="button" className="secundario" onClick={aoVoltar}>
          Voltar
        </button>
        <button type="submit" disabled={envio.enviando}>
          {envio.enviando ? 'Devolvendo…' : 'Confirmar devolução'}
        </button>
      </div>
    </form>
  );
}
