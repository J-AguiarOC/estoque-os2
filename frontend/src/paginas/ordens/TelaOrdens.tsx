import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router';
import { listarOrdens } from '../../api/ordens';
import type { OrdemServico, StatusOrdemServico } from '../../api/tipos';
import { useUsuario } from '../../auth/AuthContext';
import { pode } from '../../auth/permissoes';
import { MensagemErro } from '../../componentes/MensagemErro';
import { Paginacao } from '../../componentes/Paginacao';
import { useAtraso } from '../../hooks/useAtraso';
import { useConsulta } from '../../hooks/useConsulta';
import { formatarDinheiro, paraCentavos } from '../../util/dinheiro';
import { formatarDataHora } from '../../util/formato';
import { DetalheOrdem } from './DetalheOrdem';
import { FormOrdemDialogo } from './FormOrdemDialogo';
import { classeSituacao, erroFiltroOrdens, FILTRO_VAZIO, paramsOrdens, SITUACOES, type FiltroOrdens } from './ordem';

/** Ordens de serviço: ADMIN e VENDAS abrem e editam; o ESTOQUE consulta e finaliza. {@code ?os=ID} abre o detalhe. */
export function TelaOrdens() {
  const usuario = useUsuario();
  const podeAbrir = pode(usuario.perfil, 'editarOs');
  const [busca, setBusca] = useSearchParams();
  const [filtro, setFiltro] = useState<FiltroOrdens>(FILTRO_VAZIO);
  const digitado = useAtraso(filtro);
  const problema = erroFiltroOrdens(digitado);
  const [aplicado, setAplicado] = useState(filtro);
  const [pagina, setPagina] = useState(0);
  const [nova, setNova] = useState(false);
  const [aviso, setAviso] = useState<string | null>(null);
  const aberta = Number(busca.get('os')) || null;

  useEffect(() => {
    if (!erroFiltroOrdens(digitado)) {
      setAplicado(digitado);
      setPagina(0);
    }
  }, [digitado]);

  const params = paramsOrdens(aplicado, pagina);
  const consulta = useConsulta(() => listarOrdens(params), params.toString());

  const abrir = (id: number | null) =>
    setBusca(
      (b) => {
        const n = new URLSearchParams(b);
        if (id === null) n.delete('os');
        else n.set('os', String(id));
        return n;
      },
      { replace: true },
    );

  const campo = (nome: keyof FiltroOrdens) => ({
    value: filtro[nome],
    onChange: (e: { target: { value: string } }) => setFiltro((f) => ({ ...f, [nome]: e.target.value })),
  });

  function criada(os: OrdemServico) {
    setNova(false);
    setAviso(`OS nº ${os.id} aberta.`);
    consulta.recarregar();
    abrir(os.id);
  }

  return (
    <section className="gestao">
      <div className="cabecalho">
        <h1>Ordens de serviço</h1>
        {podeAbrir && (
          <button type="button" onClick={() => setNova(true)}>
            Nova OS
          </button>
        )}
      </div>

      <form className="barra-ferramentas filtros" onSubmit={(e) => e.preventDefault()}>
        <input type="search" aria-label="Buscar OS" placeholder="Nº da OS ou nome do cliente" autoFocus {...campo('q')} />
        <label>
          Situação
          <select {...campo('status')}>
            <option value="">Todas</option>
            {(Object.keys(SITUACOES) as StatusOrdemServico[]).map((s) => (
              <option key={s} value={s}>
                {SITUACOES[s]}
              </option>
            ))}
          </select>
        </label>
        <label>
          Aberta de
          <input type="date" {...campo('de')} />
        </label>
        <label>
          até
          <input type="date" {...campo('ate')} />
        </label>
        <button type="button" className="secundario" onClick={() => setFiltro(FILTRO_VAZIO)}>
          Limpar
        </button>
      </form>

      {aviso && (
        <p className="mensagem sucesso" role="status">
          {aviso}
        </p>
      )}
      {problema && <p className="mensagem aviso">{problema}</p>}
      <MensagemErro erro={consulta.erro} />

      {consulta.dados && consulta.dados.content.length === 0 && <p className="vazio">Nenhuma OS com esses filtros.</p>}
      {consulta.dados && consulta.dados.content.length > 0 && (
        <div className="tabela" aria-busy={consulta.carregando}>
          <table>
            <thead>
              <tr>
                <th className="num">Nº</th>
                <th>Cliente</th>
                <th>Aberta em</th>
                <th>Situação</th>
                <th className="num">Total</th>
                <th aria-label="Ações" />
              </tr>
            </thead>
            <tbody>
              {consulta.dados.content.map((o) => (
                <tr key={o.id} className={o.status === 'CANCELADA' ? 'inativo' : undefined} onClick={() => abrir(o.id)}>
                  <td className="num">{o.id}</td>
                  <td>{o.cliente}</td>
                  <td>{formatarDataHora(o.dataAbertura)}</td>
                  <td>
                    <span className={`etiqueta ${classeSituacao(o.status)}`}>{SITUACOES[o.status]}</span>
                  </td>
                  <td className="num">{formatarDinheiro(paraCentavos(o.valorTotal))}</td>
                  <td className="acoes-linha">
                    <button
                      type="button"
                      className="secundario"
                      onClick={(e) => {
                        e.stopPropagation();
                        abrir(o.id);
                      }}
                    >
                      Detalhes
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {consulta.dados && <Paginacao pagina={consulta.dados.page} aoMudar={setPagina} />}

      {nova && <FormOrdemDialogo aoSalvar={criada} aoFechar={() => setNova(false)} />}
      {aberta !== null && <DetalheOrdem key={aberta} id={aberta} aoFechar={() => abrir(null)} aoMudar={consulta.recarregar} />}
    </section>
  );
}
