import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router';
import { listarVendas } from '../../api/vendas';
import { useUsuario } from '../../auth/AuthContext';
import { pode } from '../../auth/permissoes';
import { MensagemErro } from '../../componentes/MensagemErro';
import { Paginacao } from '../../componentes/Paginacao';
import { useAtraso } from '../../hooks/useAtraso';
import { useConsulta } from '../../hooks/useConsulta';
import { formatarDinheiro, paraCentavos } from '../../util/dinheiro';
import { formatarDataHora } from '../../util/formato';
import { DetalheVenda } from './DetalheVenda';
import { erroFiltro, filtroInicial, paramsVendas, type FiltroVendas } from './filtro';

/** Histórico de vendas. O CAIXA vê só as próprias (a API filtra); ADMIN e VENDAS filtram por operador. */
export function TelaVendas() {
  const usuario = useUsuario();
  const veTodos = pode(usuario.perfil, 'verTodosOperadores');
  const [busca] = useSearchParams();
  const [filtro, setFiltro] = useState<FiltroVendas>(() => filtroInicial(new Date(), busca.get('caixa') ?? ''));
  const digitado = useAtraso(filtro);
  const problema = erroFiltro(digitado);
  // só vai à API o último filtro válido (número com letra daria erro do servidor)
  const [aplicado, setAplicado] = useState(filtro);
  const [pagina, setPagina] = useState(0);
  const [aberta, setAberta] = useState<number | null>(null);

  useEffect(() => {
    if (!erroFiltro(digitado)) {
      setAplicado(digitado);
      setPagina(0);
    }
  }, [digitado]);

  const params = paramsVendas(aplicado, pagina);
  const consulta = useConsulta(() => listarVendas(params), params.toString());

  const campo = (nome: keyof FiltroVendas) => ({
    value: filtro[nome],
    onChange: (e: { target: { value: string } }) => setFiltro((f) => ({ ...f, [nome]: e.target.value })),
  });

  return (
    <section className="gestao">
      <h1>Vendas</h1>
      <form className="barra-ferramentas filtros" onSubmit={(e) => e.preventDefault()}>
        <label>
          De
          <input type="date" {...campo('de')} />
        </label>
        <label>
          Até
          <input type="date" {...campo('ate')} />
        </label>
        <label>
          Nº da venda
          <input inputMode="numeric" size={8} {...campo('numero')} />
        </label>
        <label>
          Situação
          <select {...campo('status')}>
            <option value="">Todas</option>
            <option value="CONCLUIDA">Concluídas</option>
            <option value="CANCELADA">Canceladas</option>
          </select>
        </label>
        {veTodos && (
          <label>
            Operador
            <input placeholder="login" size={12} {...campo('operador')} />
          </label>
        )}
        {filtro.caixaId && (
          <span className="etiqueta filtro-ativo">
            caixa {filtro.caixaId}
            <button type="button" className="remover" aria-label="Tirar o filtro de caixa" onClick={() => setFiltro((f) => ({ ...f, caixaId: '' }))}>
              ×
            </button>
          </span>
        )}
        <button
          type="button"
          className="secundario"
          onClick={() => setFiltro(filtroInicial(new Date()))}
        >
          Hoje
        </button>
      </form>
      {!veTodos && <p className="suave dica">Você vê somente as suas vendas.</p>}

      {problema && <p className="mensagem aviso">{problema}</p>}
      <MensagemErro erro={consulta.erro} />

      {consulta.dados && consulta.dados.content.length === 0 && <p className="vazio">Nenhuma venda com esses filtros.</p>}
      {consulta.dados && consulta.dados.content.length > 0 && (
        <div className="tabela" aria-busy={consulta.carregando}>
          <table>
            <thead>
              <tr>
                <th className="num">Nº</th>
                <th>Data e hora</th>
                <th>Operador</th>
                <th>Cliente</th>
                <th className="num">Caixa</th>
                <th>Situação</th>
                <th className="num">Total</th>
                <th className="num">Devolvido</th>
                <th aria-label="Ações" />
              </tr>
            </thead>
            <tbody>
              {consulta.dados.content.map((v) => (
                <tr key={v.id} className={v.status === 'CANCELADA' ? 'inativo' : undefined} onClick={() => setAberta(v.id)}>
                  <td className="num">{v.numero}</td>
                  <td>{formatarDataHora(v.dataHora)}</td>
                  <td>{v.operador}</td>
                  <td>{v.clienteNome ?? ''}</td>
                  <td className="num">{v.caixaId}</td>
                  <td>
                    <span className={`etiqueta ${v.status === 'CANCELADA' ? 'cancelada' : 'ok'}`}>
                      {v.status === 'CANCELADA' ? 'cancelada' : 'concluída'}
                    </span>
                  </td>
                  <td className="num">{formatarDinheiro(paraCentavos(v.total))}</td>
                  <td className="num">{v.valorDevolvido > 0 ? formatarDinheiro(paraCentavos(v.valorDevolvido)) : ''}</td>
                  <td className="acoes-linha">
                    <button
                      type="button"
                      className="secundario"
                      onClick={(e) => {
                        e.stopPropagation();
                        setAberta(v.id);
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

      {aberta !== null && <DetalheVenda id={aberta} aoFechar={() => setAberta(null)} aoMudar={consulta.recarregar} />}
    </section>
  );
}
