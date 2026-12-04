import { useState } from 'react';
import { Link } from 'react-router';
import { definirAtivo, listarUsuarios } from '../../api/usuarios';
import type { Usuario } from '../../api/tipos';
import { useUsuario } from '../../auth/AuthContext';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useConsulta } from '../../hooks/useConsulta';
import { useEnvio } from '../../hooks/useEnvio';
import { formatarDataHora } from '../../util/formato';
import { EditarUsuarioDialogo, NovoUsuarioDialogo, SenhaDialogo } from './DialogosUsuario';
import { acoesNoUsuario, nomeDoPerfil } from './formUsuario';

type Aberto = { tipo: 'novo' } | { tipo: 'editar' | 'senha'; usuario: Usuario } | null;

/** Usuários (só ADMIN). O login não muda; desativar mantém o histórico e bloqueia o acesso na hora. */
export function TelaUsuarios() {
  const logado = useUsuario();
  const consulta = useConsulta(listarUsuarios, 'usuarios');
  const [aberto, setAberto] = useState<Aberto>(null);
  const [aviso, setAviso] = useState<string | null>(null);
  const acao = useEnvio();

  function concluir(texto: string) {
    setAberto(null);
    setAviso(texto);
    consulta.recarregar();
  }

  async function alternarAtivo(u: Usuario) {
    setAviso(null);
    if (u.ativo && !window.confirm(`Desativar ${u.login}? Ele perde o acesso imediatamente.`)) return;
    const novo = await acao.executar(() => definirAtivo(u.id, !u.ativo));
    if (novo) concluir(`${novo.login} ${novo.ativo ? 'reativado' : 'desativado'}.`);
  }

  return (
    <section className="gestao">
      <div className="cabecalho">
        <h1>Usuários</h1>
        <button type="button" onClick={() => setAberto({ tipo: 'novo' })}>
          Novo usuário
        </button>
      </div>

      {aviso && (
        <p className="mensagem sucesso" role="status">
          {aviso}
        </p>
      )}
      <MensagemErro erro={acao.erro} />
      <MensagemErro erro={consulta.erro} />

      {consulta.dados && (
        <div className="tabela" aria-busy={consulta.carregando}>
          <table>
            <thead>
              <tr>
                <th>Login</th>
                <th>Nome</th>
                <th>Perfil</th>
                <th>Situação</th>
                <th>Criado em</th>
                <th aria-label="Ações" />
              </tr>
            </thead>
            <tbody>
              {consulta.dados.map((u) => {
                const pode = acoesNoUsuario(u, logado.login);
                return (
                  <tr key={u.id} className={u.ativo ? undefined : 'inativo'}>
                    <td className="mono">
                      {u.login}
                      {!pode.alternarAtivo && <span className="etiqueta">você</span>}
                    </td>
                    <td>{u.nome}</td>
                    <td>{nomeDoPerfil(u.perfil)}</td>
                    <td>
                      <span className={`etiqueta ${u.ativo ? 'ok' : 'cancelada'}`}>{u.ativo ? 'ativo' : 'inativo'}</span>
                    </td>
                    <td>{formatarDataHora(u.dataCriacao)}</td>
                    <td className="acoes-linha">
                      <button type="button" className="secundario" onClick={() => setAberto({ tipo: 'editar', usuario: u })}>
                        Editar
                      </button>
                      <button type="button" className="secundario" onClick={() => setAberto({ tipo: 'senha', usuario: u })}>
                        Senha
                      </button>
                      {pode.alternarAtivo && (
                        <button
                          type="button"
                          className={u.ativo ? 'secundario perigo' : 'secundario'}
                          disabled={acao.enviando}
                          onClick={() => void alternarAtivo(u)}
                        >
                          {u.ativo ? 'Desativar' : 'Reativar'}
                        </button>
                      )}
                      <Link className="botao secundario" to={`/auditoria?entidade=USUARIO&entidadeId=${u.id}`}>
                        Histórico
                      </Link>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {aberto?.tipo === 'novo' && (
        <NovoUsuarioDialogo aoFechar={() => setAberto(null)} aoSalvar={(u) => concluir(`Usuário ${u.login} criado.`)} />
      )}
      {aberto?.tipo === 'editar' && (
        <EditarUsuarioDialogo
          usuario={aberto.usuario}
          proprio={!acoesNoUsuario(aberto.usuario, logado.login).mudarPerfil}
          aoFechar={() => setAberto(null)}
          aoSalvar={(u) => concluir(`Usuário ${u.login} atualizado.`)}
        />
      )}
      {aberto?.tipo === 'senha' && (
        <SenhaDialogo
          usuario={aberto.usuario}
          proprio={!acoesNoUsuario(aberto.usuario, logado.login).alternarAtivo}
          aoFechar={() => setAberto(null)}
          aoSalvar={() => concluir(`Senha de ${aberto.usuario.login} trocada.`)}
        />
      )}
    </section>
  );
}
