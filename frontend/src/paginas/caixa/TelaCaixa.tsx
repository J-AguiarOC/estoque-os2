import { useEffect, useState } from 'react';
import { buscarCaixa, caixaAtual, listarCaixas } from '../../api/caixas';
import type { Caixa, StatusCaixa } from '../../api/tipos';
import { useUsuario } from '../../auth/AuthContext';
import { pode } from '../../auth/permissoes';
import { AbrirCaixa } from '../../componentes/AbrirCaixa';
import { Dialogo } from '../../componentes/Dialogo';
import { MensagemErro } from '../../componentes/MensagemErro';
import { Paginacao } from '../../componentes/Paginacao';
import { useAtraso } from '../../hooks/useAtraso';
import { useConsulta } from '../../hooks/useConsulta';
import { formatarDinheiro, paraCentavos } from '../../util/dinheiro';
import { formatarDataHora } from '../../util/formato';
import { PainelCaixa } from './PainelCaixa';

/**
 * O caixa de quem está logado: abrir, sangria, suprimento e fechamento cego.
 * ADMIN e VENDAS veem também os caixas de todos; o ADMIN fecha o de quem saiu sem fechar.
 */
export function TelaCaixa() {
  const usuario = useUsuario();
  const veTodos = pode(usuario.perfil, 'verTodosOperadores');
  const [meu, setMeu] = useState<Caixa | null | undefined>(undefined);
  const [erro, setErro] = useState<unknown>(null);
  const [versaoLista, setVersaoLista] = useState(0);

  useEffect(() => {
    caixaAtual().then(setMeu, setErro);
  }, []);

  function mudou(c: Caixa) {
    setMeu(c);
    setVersaoLista((v) => v + 1);
  }

  return (
    <section className="gestao">
      <h1>Caixa</h1>
      <MensagemErro erro={erro} />
      {meu === undefined && !erro && <p className="carregando">Carregando…</p>}
      {meu === null && <AbrirCaixa aoAbrir={mudou} />}
      {meu && (
        <div className="cartao-largo">
          {meu.status === 'FECHADO' && (
            <p className="mensagem sucesso" role="status">
              Caixa fechado. Confira a conferência abaixo.
            </p>
          )}
          <PainelCaixa caixa={meu} podeOperar aoMudar={mudou} />
          {meu.status === 'FECHADO' && (
            <div className="acoes">
              <button type="button" onClick={() => setMeu(null)}>
                Abrir novo caixa
              </button>
            </div>
          )}
        </div>
      )}
      {veTodos && <ListaCaixas versao={versaoLista} />}
    </section>
  );
}

function ListaCaixas({ versao }: { versao: number }) {
  const usuario = useUsuario();
  const [status, setStatus] = useState<StatusCaixa | ''>('');
  const [texto, setTexto] = useState('');
  const operador = useAtraso(texto.trim());
  const [pagina, setPagina] = useState(0);
  const [aberto, setAberto] = useState<number | null>(null);
  const consulta = useConsulta(() => listarCaixas(status, operador, pagina), `${status}|${operador}|${pagina}|${versao}`);

  return (
    <section className="pilha">
      <h2>Caixas de todos os operadores</h2>
      <div className="barra-ferramentas">
        <select
          aria-label="Situação"
          value={status}
          onChange={(e) => {
            setStatus(e.target.value as StatusCaixa | '');
            setPagina(0);
          }}
        >
          <option value="">Abertos e fechados</option>
          <option value="ABERTO">Abertos</option>
          <option value="FECHADO">Fechados</option>
        </select>
        <input
          aria-label="Operador"
          placeholder="Login do operador"
          value={texto}
          onChange={(e) => {
            setTexto(e.target.value);
            setPagina(0);
          }}
        />
      </div>
      <MensagemErro erro={consulta.erro} />
      {consulta.dados && consulta.dados.content.length === 0 && <p className="vazio">Nenhum caixa.</p>}
      {consulta.dados && consulta.dados.content.length > 0 && (
        <div className="tabela" aria-busy={consulta.carregando}>
          <table>
            <thead>
              <tr>
                <th className="num">Nº</th>
                <th>Operador</th>
                <th>Situação</th>
                <th>Abertura</th>
                <th>Fechamento</th>
                <th className="num">Fundo</th>
                <th className="num">Diferença</th>
                <th aria-label="Ações" />
              </tr>
            </thead>
            <tbody>
              {consulta.dados.content.map((c) => (
                <tr key={c.id}>
                  <td className="num">{c.id}</td>
                  <td>{c.operador}</td>
                  <td>
                    <span className={`etiqueta ${c.status === 'ABERTO' ? 'ok' : ''}`}>{c.status === 'ABERTO' ? 'aberto' : 'fechado'}</span>
                  </td>
                  <td>{formatarDataHora(c.dataAbertura)}</td>
                  <td>{c.dataFechamento && formatarDataHora(c.dataFechamento)}</td>
                  <td className="num">{formatarDinheiro(paraCentavos(c.fundoTroco))}</td>
                  <td className={`num ${c.diferenca !== null && c.diferenca < 0 ? 'negativo' : ''}`}>
                    {c.diferenca !== null && formatarDinheiro(paraCentavos(c.diferenca))}
                  </td>
                  <td className="acoes-linha">
                    <button type="button" className="secundario" onClick={() => setAberto(c.id)}>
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
      {aberto !== null && (
        <DetalheCaixa
          id={aberto}
          podeOperar={pode(usuario.perfil, 'operarCaixaAlheio')}
          aoFechar={() => setAberto(null)}
          aoMudar={consulta.recarregar}
        />
      )}
    </section>
  );
}

function DetalheCaixa({ id, podeOperar, aoFechar, aoMudar }: { id: number; podeOperar: boolean; aoFechar: () => void; aoMudar: () => void }) {
  const [caixa, setCaixa] = useState<Caixa | null>(null);
  const [erro, setErro] = useState<unknown>(null);
  useEffect(() => {
    buscarCaixa(id).then(setCaixa, setErro);
  }, [id]);

  return (
    <Dialogo titulo={`Caixa ${id}`} aoFechar={aoFechar} largura={760}>
      <MensagemErro erro={erro} />
      {!caixa && !erro && <p className="carregando">Carregando…</p>}
      {caixa && (
        <PainelCaixa
          caixa={caixa}
          podeOperar={podeOperar}
          aoMudar={(c) => {
            setCaixa(c);
            aoMudar();
          }}
        />
      )}
    </Dialogo>
  );
}
