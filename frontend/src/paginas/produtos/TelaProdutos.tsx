import { useState } from 'react';
import { inativarProduto, listarProdutos, reativarProduto } from '../../api/produtos';
import type { Produto } from '../../api/tipos';
import { useUsuario } from '../../auth/AuthContext';
import { pode } from '../../auth/permissoes';
import { MensagemErro } from '../../componentes/MensagemErro';
import { Paginacao } from '../../componentes/Paginacao';
import { useAtraso } from '../../hooks/useAtraso';
import { useConsulta } from '../../hooks/useConsulta';
import { useEnvio } from '../../hooks/useEnvio';
import { formatarDinheiro, paraCentavos } from '../../util/dinheiro';
import { formatarQuantidade, paraMilesimos } from '../../util/quantidade';
import { FormProdutoDialogo } from './FormProdutoDialogo';
import { HistoricoDialogo } from './HistoricoDialogo';
import { ImportacaoDialogo } from './ImportacaoDialogo';
import { MovimentoDialogo } from './MovimentoDialogo';

type Aberto =
  | { tipo: 'form'; produto?: Produto }
  | { tipo: 'movimento'; produto: Produto }
  | { tipo: 'historico'; produto: Produto }
  | { tipo: 'importacao' }
  | null;

/**
 * Produtos: VENDAS consulta (preço, estoque, histórico); ADMIN e ESTOQUE também cadastram, dão entrada
 * e saída e inativam. O custo só chega da API para quem pode vê-lo.
 */
export function TelaProdutos() {
  const usuario = useUsuario();
  const editor = pode(usuario.perfil, 'editarProduto');
  const verCusto = pode(usuario.perfil, 'verCusto');

  const [texto, setTexto] = useState('');
  const busca = useAtraso(texto.trim());
  const [inativos, setInativos] = useState(false);
  const [pagina, setPagina] = useState(0);
  const [aberto, setAberto] = useState<Aberto>(null);
  const [aviso, setAviso] = useState<string | null>(null);
  const acao = useEnvio();

  const consulta = useConsulta(() => listarProdutos(busca, inativos, pagina), `${busca}|${inativos}|${pagina}`);

  function filtrar(novoTexto: string) {
    setTexto(novoTexto);
    setPagina(0);
  }

  function concluir(mensagem: string) {
    setAberto(null);
    setAviso(mensagem);
    consulta.recarregar();
  }

  async function alternarAtivo(p: Produto) {
    setAviso(null);
    if (p.ativo && !window.confirm(`Inativar ${p.sku} – ${p.nome}? Ele deixa de aparecer na venda.`)) return;
    const ok = await acao.executar(async () => {
      await (p.ativo ? inativarProduto(p.id) : reativarProduto(p.id));
      return true;
    });
    if (ok) setAviso(`Produto ${p.sku} ${p.ativo ? 'inativado' : 'reativado'}.`);
    consulta.recarregar();
  }

  const qtd = (p: Produto, q: number) => formatarQuantidade(paraMilesimos(q), p.unidade);

  return (
    <section className="gestao">
      <div className="cabecalho">
        <h1>Produtos</h1>
        {editor && (
          <div className="acoes">
            <button type="button" className="secundario" onClick={() => setAberto({ tipo: 'importacao' })}>
              Importar planilha
            </button>
            <button type="button" onClick={() => setAberto({ tipo: 'form' })}>
              Novo produto
            </button>
          </div>
        )}
      </div>

      <div className="barra-ferramentas">
        <input
          type="search"
          aria-label="Buscar produto"
          placeholder="Buscar por nome, SKU ou código de barras"
          value={texto}
          onChange={(e) => filtrar(e.target.value)}
          autoFocus
        />
        {editor && (
          <label className="opcao">
            <input
              type="checkbox"
              checked={inativos}
              onChange={(e) => {
                setInativos(e.target.checked);
                setPagina(0);
              }}
            />
            Mostrar inativos
          </label>
        )}
      </div>

      {aviso && (
        <p className="mensagem sucesso" role="status">
          {aviso}
        </p>
      )}
      <MensagemErro erro={acao.erro ?? consulta.erro} />

      {consulta.dados && consulta.dados.content.length === 0 && (
        <p className="vazio">{busca ? `Nenhum produto para “${busca}”.` : 'Nenhum produto cadastrado.'}</p>
      )}
      {consulta.dados && consulta.dados.content.length > 0 && (
        <div className="tabela" aria-busy={consulta.carregando}>
          <table>
            <thead>
              <tr>
                <th>SKU</th>
                <th>Nome</th>
                <th>Código de barras</th>
                <th className="num">Preço</th>
                {verCusto && <th className="num">Custo</th>}
                <th className="num">Estoque</th>
                <th className="num">Mínimo</th>
                <th aria-label="Ações" />
              </tr>
            </thead>
            <tbody>
              {consulta.dados.content.map((p) => (
                <tr key={p.id} className={p.ativo ? undefined : 'inativo'}>
                  <td className="mono">{p.sku}</td>
                  <td>
                    {p.nome}
                    {!p.ativo && <span className="etiqueta">inativo</span>}
                  </td>
                  <td className="mono">{p.codigoBarras}</td>
                  <td className="num">{formatarDinheiro(paraCentavos(p.precoVenda))}</td>
                  {verCusto && <td className="num">{p.precoCusto === undefined ? '' : formatarDinheiro(paraCentavos(p.precoCusto))}</td>}
                  <td className={`num${p.abaixoDoMinimo && p.ativo ? ' negativo' : ''}`} title={p.abaixoDoMinimo ? 'Abaixo do mínimo' : undefined}>
                    {qtd(p, p.quantidadeEstoque)}
                  </td>
                  <td className="num suave">{qtd(p, p.estoqueMinimo)}</td>
                  <td className="acoes-linha">
                    {editor && p.ativo && (
                      <>
                        <button type="button" className="secundario" onClick={() => setAberto({ tipo: 'form', produto: p })}>
                          Editar
                        </button>
                        <button type="button" className="secundario" onClick={() => setAberto({ tipo: 'movimento', produto: p })}>
                          Entrada/saída
                        </button>
                      </>
                    )}
                    <button type="button" className="secundario" onClick={() => setAberto({ tipo: 'historico', produto: p })}>
                      Histórico
                    </button>
                    {editor && (
                      <button type="button" className="secundario" disabled={acao.enviando} onClick={() => void alternarAtivo(p)}>
                        {p.ativo ? 'Inativar' : 'Reativar'}
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {consulta.dados && <Paginacao pagina={consulta.dados.page} aoMudar={setPagina} />}

      {aberto?.tipo === 'form' && (
        <FormProdutoDialogo
          produto={aberto.produto}
          aoFechar={() => setAberto(null)}
          aoSalvar={(p) => concluir(aberto.produto ? `Produto ${p.sku} atualizado.` : `Produto ${p.sku} cadastrado. Dê entrada no estoque para vender.`)}
        />
      )}
      {aberto?.tipo === 'movimento' && (
        <MovimentoDialogo
          produto={aberto.produto}
          aoFechar={() => setAberto(null)}
          aoRegistrar={(m) =>
            concluir(
              `${m.tipo === 'ENTRADA' ? 'Entrada' : 'Saída'} de ${qtd(aberto.produto, m.quantidade)} em ${aberto.produto.sku}. Saldo: ${qtd(aberto.produto, m.saldoApos)}.`,
            )
          }
        />
      )}
      {aberto?.tipo === 'importacao' && (
        <ImportacaoDialogo
          aoFechar={() => setAberto(null)}
          aoImportar={(n) => concluir(`${n.toLocaleString('pt-BR')} ${n === 1 ? 'produto importado' : 'produtos importados'}.`)}
        />
      )}
      {aberto?.tipo === 'historico' && <HistoricoDialogo produto={aberto.produto} aoFechar={() => setAberto(null)} />}
    </section>
  );
}
