import { useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { ErroApi } from '../../api/cliente';
import {
  aguardarPecas,
  buscarOrdem,
  cancelarOrdem,
  comprovanteOrdem,
  finalizarOrdem,
  iniciarOrdem,
} from '../../api/ordens';
import type { OrdemServico } from '../../api/tipos';
import { useUsuario } from '../../auth/AuthContext';
import { pode } from '../../auth/permissoes';
import { imprimirHtml } from '../../componentes/comprovante';
import { Dialogo } from '../../componentes/Dialogo';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useEnvio } from '../../hooks/useEnvio';
import { formatarDinheiro, paraCentavos } from '../../util/dinheiro';
import { formatarDataHora } from '../../util/formato';
import { formatarQuantidade, paraMilesimos } from '../../util/quantidade';
import { FormOrdemDialogo } from './FormOrdemDialogo';
import { acoesDa, classeSituacao, SITUACOES } from './ordem';

const dinheiro = (v: number) => formatarDinheiro(paraCentavos(v));

interface Props {
  id: number;
  aoFechar: () => void;
  /** depois de qualquer mudança: a lista recarrega */
  aoMudar: () => void;
}

/** Detalhe da OS com os botões das transições válidas para a situação e o perfil. */
export function DetalheOrdem({ id, aoFechar, aoMudar }: Props) {
  const usuario = useUsuario();
  const [os, setOs] = useState<OrdemServico | null>(null);
  const [erroCarga, setErroCarga] = useState<unknown>(null);
  const [modo, setModo] = useState<'ver' | 'editar' | 'finalizar'>('ver');
  const acao = useEnvio();
  const impressao = useEnvio();

  useEffect(() => {
    buscarOrdem(id).then(setOs, setErroCarga);
  }, [id]);

  function atualizada(nova: OrdemServico) {
    setOs(nova);
    setModo('ver');
    aoMudar();
  }

  async function executar(fn: () => Promise<OrdemServico>) {
    const nova = await acao.executar(fn);
    if (nova) atualizada(nova);
  }

  const acoes = os ? acoesDa(os.status, usuario.perfil) : [];

  return (
    <Dialogo titulo={os ? `OS nº ${os.id}` : 'Ordem de serviço'} aoFechar={aoFechar} largura={880}>
      <MensagemErro erro={erroCarga} />
      {!os && !erroCarga && <p className="carregando">Carregando…</p>}
      {os && (
        <div className="pilha">
          <p className="suave">
            {os.cliente}
            {os.clienteId !== null && ' (cadastro)'} · aberta em {formatarDataHora(os.dataAbertura)}
            {os.dataFechamento && ` · encerrada em ${formatarDataHora(os.dataFechamento)}`}
            <span className={`etiqueta ${classeSituacao(os.status)}`}>{SITUACOES[os.status]}</span>
          </p>

          <Resumo os={os} />

          {modo === 'finalizar' && <Finalizar os={os} aoConcluir={atualizada} aoVoltar={() => setModo('ver')} />}

          {modo !== 'finalizar' && (
            <>
              <MensagemErro erro={acao.erro} />
              <MensagemErro erro={impressao.erro} />
              <div className="acoes fim">
                {pode(usuario.perfil, 'verAuditoria') && (
                  <Link className="botao secundario" to={`/auditoria?entidade=ORDEM_SERVICO&entidadeId=${os.id}`}>
                    Ver auditoria
                  </Link>
                )}
                {acoes.includes('cancelar') && (
                  <button
                    type="button"
                    className="secundario perigo"
                    disabled={acao.enviando}
                    onClick={() => {
                      if (window.confirm(`Cancelar a OS nº ${os.id}? Ela não poderá mais ser alterada.`)) {
                        void executar(() => cancelarOrdem(os.id));
                      }
                    }}
                  >
                    Cancelar OS
                  </button>
                )}
                {acoes.includes('editar') && (
                  <button type="button" className="secundario" onClick={() => setModo('editar')}>
                    Editar
                  </button>
                )}
                {acoes.includes('aguardar') && (
                  <button type="button" className="secundario" disabled={acao.enviando} onClick={() => void executar(() => aguardarPecas(os.id))}>
                    Aguardar peças
                  </button>
                )}
                {(acoes.includes('iniciar') || acoes.includes('retomar')) && (
                  <button type="button" disabled={acao.enviando} onClick={() => void executar(() => iniciarOrdem(os.id))}>
                    {acoes.includes('retomar') ? 'Retomar' : 'Iniciar'}
                  </button>
                )}
                {acoes.includes('finalizar') && (
                  <button type="button" onClick={() => setModo('finalizar')}>
                    Finalizar
                  </button>
                )}
                <button
                  type="button"
                  className="secundario"
                  disabled={impressao.enviando}
                  onClick={() => void impressao.executar(async () => imprimirHtml(await comprovanteOrdem(os.id)))}
                >
                  {impressao.enviando ? 'Abrindo impressão…' : 'Imprimir'}
                </button>
              </div>
            </>
          )}

          {modo === 'editar' && <FormOrdemDialogo os={os} aoSalvar={atualizada} aoFechar={() => setModo('ver')} />}
        </div>
      )}
    </Dialogo>
  );
}

function Resumo({ os }: { os: OrdemServico }) {
  return (
    <>
      {os.descricaoProblema && (
        <p>
          <strong>Problema:</strong> {os.descricaoProblema}
        </p>
      )}
      {os.solucao && (
        <p>
          <strong>Serviço realizado:</strong> {os.solucao}
        </p>
      )}
      {os.itens.length === 0 ? (
        <p className="suave">Sem peças.</p>
      ) : (
        <div className="tabela">
          <table>
            <thead>
              <tr>
                <th>SKU</th>
                <th>Peça</th>
                <th className="num">Qtd.</th>
                <th className="num">Preço</th>
                <th className="num">Subtotal</th>
              </tr>
            </thead>
            <tbody>
              {os.itens.map((i) => (
                <tr key={i.produtoId}>
                  <td className="mono">{i.sku}</td>
                  <td>{i.produto}</td>
                  <td className="num">{formatarQuantidade(paraMilesimos(i.quantidade), i.unidade)}</td>
                  <td className="num">{dinheiro(i.precoUnitario)}</td>
                  <td className="num">{dinheiro(i.subtotal)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <dl className="resumo vertical">
        <div>
          <dt>Peças</dt>
          <dd>{dinheiro(os.valorPecas)}</dd>
        </div>
        <div>
          <dt>Mão de obra</dt>
          <dd>{dinheiro(os.valorMaoDeObra)}</dd>
        </div>
        <div>
          <dt>Total</dt>
          <dd>
            <strong>{dinheiro(os.valorTotal)}</strong>
          </dd>
        </div>
      </dl>
    </>
  );
}

interface FinalizarProps {
  os: OrdemServico;
  aoConcluir: (os: OrdemServico) => void;
  aoVoltar: () => void;
}

/** Baixa todas as peças de uma vez; faltando alguma, nada é baixado e a lista do que falta aparece. */
function Finalizar({ os, aoConcluir, aoVoltar }: FinalizarProps) {
  const [solucao, setSolucao] = useState(os.solucao ?? '');
  const envio = useEnvio();
  const faltas = envio.erro instanceof ErroApi ? envio.erro.faltas : [];

  async function enviar(e: FormEvent) {
    e.preventDefault();
    const nova = await envio.executar(() => finalizarOrdem(os.id, solucao));
    if (nova) aoConcluir(nova);
  }

  return (
    <form className="pilha alerta" onSubmit={enviar} noValidate>
      <h3>Finalizar a OS nº {os.id}</h3>
      <p>
        {os.itens.length > 0
          ? 'As peças abaixo saem do estoque agora, todas de uma vez. Depois disso a OS não muda mais.'
          : 'A OS não tem peças: nada sai do estoque. Depois disso ela não muda mais.'}
      </p>
      <label className="campo largo">
        Serviço realizado (opcional)
        <textarea rows={2} maxLength={500} value={solucao} onChange={(e) => setSolucao(e.target.value)} autoFocus />
      </label>
      {faltas.length > 0 ? (
        <section className="falta-estoque" role="alert">
          <p>
            <strong>Estoque insuficiente.</strong> Nada foi baixado. Dê entrada nas peças ou ajuste a OS:
          </p>
          <ul>
            {faltas.map((f) => (
              <li key={f.produtoId}>
                <strong>{f.sku}</strong> – {f.nome}: disponível{' '}
                <strong>{formatarQuantidade(paraMilesimos(f.disponivel), f.unidade)}</strong>, na OS{' '}
                <strong>{formatarQuantidade(paraMilesimos(f.necessario), f.unidade)}</strong>
              </li>
            ))}
          </ul>
        </section>
      ) : (
        <MensagemErro erro={envio.erro} />
      )}
      <div className="acoes fim">
        <button type="button" className="secundario" onClick={aoVoltar}>
          Voltar
        </button>
        <button type="submit" disabled={envio.enviando}>
          {envio.enviando ? 'Finalizando…' : 'Confirmar finalização'}
        </button>
      </div>
    </form>
  );
}
