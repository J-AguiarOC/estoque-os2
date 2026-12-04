import { useState } from 'react';
import { BUSCA_MINIMA_CLIENTE, inativarCliente, listarClientes, reativarCliente } from '../../api/clientes';
import type { Cliente } from '../../api/tipos';
import { useUsuario } from '../../auth/AuthContext';
import { pode } from '../../auth/permissoes';
import { MensagemErro } from '../../componentes/MensagemErro';
import { Paginacao } from '../../componentes/Paginacao';
import { useAtraso } from '../../hooks/useAtraso';
import { useConsulta } from '../../hooks/useConsulta';
import { useEnvio } from '../../hooks/useEnvio';
import { formatarDocumento } from '../../util/documento';
import { FormClienteDialogo } from './FormClienteDialogo';

/** Clientes: o balcão busca e cadastra; VENDAS e ADMIN alteram; só o ADMIN inativa e reativa. */
export function TelaClientes() {
  const usuario = useUsuario();
  const podeCadastrar = pode(usuario.perfil, 'cadastrarCliente');
  const podeAlterar = pode(usuario.perfil, 'alterarCliente');
  const podeInativar = pode(usuario.perfil, 'inativarCliente');
  // LGPD: fora o ADMIN, a API só lista com um termo de busca (ClienteService.listar)
  const listaSemBusca = pode(usuario.perfil, 'listarTodosClientes');

  const [texto, setTexto] = useState('');
  const busca = useAtraso(texto.trim());
  const [inativos, setInativos] = useState(false);
  const [pagina, setPagina] = useState(0);
  const [editando, setEditando] = useState<{ cliente?: Cliente } | null>(null);
  const [aviso, setAviso] = useState<string | null>(null);
  const acao = useEnvio();

  const buscaCurta = !listaSemBusca && busca.length < BUSCA_MINIMA_CLIENTE;
  const consulta = useConsulta(
    () => (buscaCurta ? Promise.resolve(null) : listarClientes(busca, inativos, pagina)),
    `${busca}|${inativos}|${pagina}`,
  );

  async function alternarAtivo(c: Cliente) {
    setAviso(null);
    if (c.ativo && !window.confirm(`Inativar o cliente ${c.nome}?`)) return;
    const ok = await acao.executar(async () => {
      await (c.ativo ? inativarCliente(c.id) : reativarCliente(c.id));
      return true;
    });
    if (ok) setAviso(`Cliente ${c.nome} ${c.ativo ? 'inativado' : 'reativado'}.`);
    consulta.recarregar();
  }

  return (
    <section className="gestao">
      <div className="cabecalho">
        <h1>Clientes</h1>
        {podeCadastrar && (
          <button type="button" onClick={() => setEditando({})}>
            Novo cliente
          </button>
        )}
      </div>

      <div className="barra-ferramentas">
        <input
          type="search"
          aria-label="Buscar cliente"
          placeholder="Buscar por nome ou CPF/CNPJ"
          value={texto}
          onChange={(e) => {
            setTexto(e.target.value);
            setPagina(0);
          }}
          autoFocus
        />
        {podeInativar && (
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
      {buscaCurta && (
        <p className="suave">Digite ao menos {BUSCA_MINIMA_CLIENTE} letras do nome ou o CPF/CNPJ completo.</p>
      )}

      {consulta.dados && consulta.dados.content.length === 0 && (
        <p className="vazio">{busca ? `Nenhum cliente para “${busca}”.` : 'Nenhum cliente cadastrado.'}</p>
      )}
      {consulta.dados && consulta.dados.content.length > 0 && (
        <div className="tabela" aria-busy={consulta.carregando}>
          <table>
            <thead>
              <tr>
                <th>Nome</th>
                <th>CPF/CNPJ</th>
                <th>Telefone</th>
                <th>E-mail</th>
                {(podeAlterar || podeInativar) && <th aria-label="Ações" />}
              </tr>
            </thead>
            <tbody>
              {consulta.dados.content.map((c) => (
                <tr key={c.id} className={c.ativo ? undefined : 'inativo'}>
                  <td>
                    {c.nome}
                    {!c.ativo && <span className="etiqueta">inativo</span>}
                  </td>
                  <td className="mono">{formatarDocumento(c.documento)}</td>
                  <td>{c.telefone}</td>
                  <td>{c.email}</td>
                  {(podeAlterar || podeInativar) && (
                    <td className="acoes-linha">
                      {podeAlterar && c.ativo && (
                        <button type="button" className="secundario" onClick={() => setEditando({ cliente: c })}>
                          Editar
                        </button>
                      )}
                      {podeInativar && (
                        <button type="button" className="secundario" disabled={acao.enviando} onClick={() => void alternarAtivo(c)}>
                          {c.ativo ? 'Inativar' : 'Reativar'}
                        </button>
                      )}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {consulta.dados && <Paginacao pagina={consulta.dados.page} aoMudar={setPagina} />}

      {editando && (
        <FormClienteDialogo
          cliente={editando.cliente}
          aoFechar={() => setEditando(null)}
          aoSalvar={(c) => {
            setEditando(null);
            setAviso(editando.cliente ? `Cliente ${c.nome} atualizado.` : `Cliente ${c.nome} cadastrado.`);
            consulta.recarregar();
          }}
        />
      )}
    </section>
  );
}
