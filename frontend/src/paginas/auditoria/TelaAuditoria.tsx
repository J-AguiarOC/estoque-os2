import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { listarAuditoria } from '../../api/auditoria';
import type { AcaoAuditada } from '../../api/tipos';
import { MensagemErro } from '../../componentes/MensagemErro';
import { Paginacao } from '../../componentes/Paginacao';
import { useAtraso } from '../../hooks/useAtraso';
import { useConsulta } from '../../hooks/useConsulta';
import { formatarDataHora } from '../../util/formato';
import { ATALHOS, periodo } from '../relatorios/relatorios';
import {
  descreverMudanca,
  erroFiltroAuditoria,
  filtroDaUrl,
  linkDoRegistro,
  NOMES_ACOES,
  NOMES_ENTIDADES,
  paramsAuditoria,
  type FiltroAuditoria,
} from './auditoria';

/** Trilha de auditoria (só ADMIN): quem fez o quê, quando, com o valor antes e depois. */
export function TelaAuditoria() {
  const [url] = useSearchParams();
  const [filtro, setFiltro] = useState<FiltroAuditoria>(() => filtroDaUrl(url, new Date()));
  const digitado = useAtraso(filtro);
  const problema = erroFiltroAuditoria(digitado);
  const [aplicado, setAplicado] = useState(filtro);
  const [pagina, setPagina] = useState(0);

  // vindo de outra tela com outro registro (o componente continua montado)
  useEffect(() => {
    setFiltro(filtroDaUrl(url, new Date()));
  }, [url]);

  useEffect(() => {
    if (!erroFiltroAuditoria(digitado)) {
      setAplicado(digitado);
      setPagina(0);
    }
  }, [digitado]);

  const params = paramsAuditoria(aplicado, pagina);
  const consulta = useConsulta(() => listarAuditoria(params), params.toString());

  const campo = (nome: keyof FiltroAuditoria) => ({
    value: filtro[nome],
    onChange: (e: { target: { value: string } }) => setFiltro((f) => ({ ...f, [nome]: e.target.value })),
  });

  return (
    <section className="gestao">
      <h1>Auditoria</h1>
      <form className="barra-ferramentas filtros" onSubmit={(e) => e.preventDefault()}>
        <label>
          Ação
          <select {...campo('acao')}>
            <option value="">Todas</option>
            {(Object.keys(NOMES_ACOES) as AcaoAuditada[]).map((a) => (
              <option key={a} value={a}>
                {NOMES_ACOES[a]}
              </option>
            ))}
          </select>
        </label>
        <label>
          Usuário
          <input placeholder="login" size={12} {...campo('usuario')} />
        </label>
        <label>
          De
          <input type="date" {...campo('de')} />
        </label>
        <label>
          Até
          <input type="date" {...campo('ate')} />
        </label>
        <label>
          Registro
          <select {...campo('entidade')}>
            <option value="">Todos</option>
            {Object.entries(NOMES_ENTIDADES).map(([valor, nome]) => (
              <option key={valor} value={valor}>
                {nome}
              </option>
            ))}
          </select>
        </label>
        {filtro.entidade && (
          <label>
            Nº
            <input inputMode="numeric" size={6} {...campo('entidadeId')} />
          </label>
        )}
        {ATALHOS.filter((a) => a.atalho !== 'ontem').map((a) => (
          <button
            key={a.atalho}
            type="button"
            className="secundario"
            onClick={() => setFiltro((f) => ({ ...f, ...periodo(a.atalho, new Date()) }))}
          >
            {a.titulo}
          </button>
        ))}
        <button type="button" className="secundario" onClick={() => setFiltro((f) => ({ ...f, de: '', ate: '' }))}>
          Tudo
        </button>
      </form>

      {problema && <p className="mensagem aviso">{problema}</p>}
      <MensagemErro erro={consulta.erro} />

      {consulta.dados && consulta.dados.content.length === 0 && <p className="vazio">Nenhum registro com esses filtros.</p>}
      {consulta.dados && consulta.dados.content.length > 0 && (
        <div className="tabela" aria-busy={consulta.carregando}>
          <table>
            <thead>
              <tr>
                <th>Data e hora</th>
                <th>Usuário</th>
                <th>Ação</th>
                <th>Registro</th>
                <th>Mudança</th>
                <th>Detalhe</th>
              </tr>
            </thead>
            <tbody>
              {consulta.dados.content.map((r) => {
                const link = linkDoRegistro(r);
                const nome = `${NOMES_ENTIDADES[r.entidade] ?? r.entidade} nº ${r.entidadeId}`;
                return (
                  <tr key={r.id}>
                    <td>{formatarDataHora(r.dataHora)}</td>
                    <td className="mono">{r.usuario}</td>
                    <td>{NOMES_ACOES[r.acao] ?? r.acao}</td>
                    <td>{link ? <Link to={link}>{nome}</Link> : nome}</td>
                    <td>{descreverMudanca(r)}</td>
                    <td className="detalhe-auditoria suave">{r.detalhe}</td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
      {consulta.dados && <Paginacao pagina={consulta.dados.page} aoMudar={setPagina} />}
    </section>
  );
}
