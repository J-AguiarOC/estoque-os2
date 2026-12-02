import { useEffect, useState } from 'react';
import { useUsuario } from '../../auth/AuthContext';
import { pode } from '../../auth/permissoes';
import { useAtraso } from '../../hooks/useAtraso';
import { AbaCurvaAbc, AbaEstoque } from './AbasEstoque';
import { AbaCaixas, AbaDevolucoes, AbaProdutos, AbaVendas } from './AbasVendas';
import {
  ABAS,
  abasDo,
  ATALHOS,
  atalhoAtivo,
  descreverPeriodo,
  erroPeriodo,
  filtroInicial,
  periodo,
  usaOperador,
  usaPeriodo,
  veValorDoEstoque,
  type Aba,
  type FiltroRelatorio,
} from './relatorios';

/**
 * Relatórios da seção 4.6 do escopo (vendas, mais vendidos, cancelamentos e devoluções, fechamentos de caixa)
 * e os de estoque, em abas conforme o perfil. Um só filtro de período vale para todas as abas.
 */
export function TelaRelatorios() {
  const usuario = useUsuario();
  const abas = abasDo(usuario.perfil);
  const veTodos = pode(usuario.perfil, 'verTodosOperadores');
  const [aba, setAba] = useState<Aba>(abas[0] ?? 'vendas');
  const [filtro, setFiltro] = useState<FiltroRelatorio>(() => filtroInicial(new Date()));
  const digitado = useAtraso(filtro);
  const problema = erroPeriodo(filtro);
  // só vai à API o último filtro válido: com uma data apagada a tela continua mostrando o anterior
  const [aplicado, setAplicado] = useState(filtro);

  useEffect(() => {
    if (!erroPeriodo(digitado)) setAplicado(digitado);
  }, [digitado]);

  const hoje = new Date();
  const ativo = atalhoAtivo(filtro, hoje);
  const campo = (nome: keyof FiltroRelatorio) => ({
    value: filtro[nome],
    onChange: (e: { target: { value: string } }) => setFiltro((f) => ({ ...f, [nome]: e.target.value })),
  });
  const props = { filtro: aplicado, veTodos };

  return (
    <section className="gestao">
      <h1>Relatórios</h1>

      <div className="abas" role="tablist" aria-label="Relatórios">
        {ABAS.filter((a) => abas.includes(a.aba)).map((a) => (
          <button
            key={a.aba}
            type="button"
            role="tab"
            id={`aba-${a.aba}`}
            aria-selected={aba === a.aba}
            aria-controls="painel-relatorio"
            onClick={() => setAba(a.aba)}
          >
            {a.titulo}
          </button>
        ))}
      </div>

      {usaPeriodo(aba) && (
        <form className="barra-ferramentas filtros" onSubmit={(e) => e.preventDefault()}>
          <label>
            De
            <input type="date" {...campo('de')} />
          </label>
          <label>
            Até
            <input type="date" {...campo('ate')} />
          </label>
          {veTodos && usaOperador(aba) && (
            <label>
              Operador
              <input placeholder="todos" size={12} {...campo('operador')} />
            </label>
          )}
          <span className="periodos" role="group" aria-label="Períodos prontos">
            {ATALHOS.map(({ atalho, titulo }) => (
              <button
                key={atalho}
                type="button"
                className="secundario"
                aria-pressed={ativo === atalho}
                onClick={() => setFiltro((f) => ({ ...f, ...periodo(atalho, new Date()) }))}
              >
                {titulo}
              </button>
            ))}
          </span>
        </form>
      )}
      {usaPeriodo(aba) && !problema && (
        <p className="suave dica">
          Período: {descreverPeriodo(aplicado.de, aplicado.ate)}
          {veTodos && usaOperador(aba) && aplicado.operador.trim() && ` · operador ${aplicado.operador.trim()}`}
          {!veTodos && usaOperador(aba) && ' · somente os seus dados'}
          {usaOperador(aba) && '. Cancelamentos e devoluções contam no dia em que foram feitos.'}
        </p>
      )}
      {usaPeriodo(aba) && problema && <p className="mensagem aviso">{problema}</p>}

      <div id="painel-relatorio" role="tabpanel" aria-labelledby={`aba-${aba}`}>
        {aba === 'vendas' && <AbaVendas {...props} />}
        {aba === 'produtos' && <AbaProdutos {...props} />}
        {aba === 'devolucoes' && <AbaDevolucoes {...props} />}
        {aba === 'caixas' && <AbaCaixas {...props} />}
        {aba === 'estoque' && <AbaEstoque veValor={veValorDoEstoque(usuario.perfil)} />}
        {aba === 'curva' && <AbaCurvaAbc filtro={aplicado} />}
      </div>
    </section>
  );
}
