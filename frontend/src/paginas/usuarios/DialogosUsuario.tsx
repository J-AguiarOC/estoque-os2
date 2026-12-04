import { useState, type FormEvent } from 'react';
import { atualizarUsuario, criarUsuario, redefinirSenha } from '../../api/usuarios';
import type { Perfil, Usuario, UsuarioRequest } from '../../api/tipos';
import { Campo, errosDaApi } from '../../componentes/Campo';
import { Dialogo } from '../../componentes/Dialogo';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useEnvio } from '../../hooks/useEnvio';
import { erroSenha, PERFIS, validarEdicao, validarNovoUsuario } from './formUsuario';

function EscolherPerfil({ valor, aoMudar, travado }: { valor: Perfil; aoMudar: (p: Perfil) => void; travado?: boolean }) {
  return (
    <fieldset className="pilha" disabled={travado}>
      <legend>Perfil</legend>
      {PERFIS.map((p) => (
        <label key={p.perfil} className="opcao">
          <input type="radio" name="perfil" checked={valor === p.perfil} onChange={() => aoMudar(p.perfil)} />
          <span>
            <strong>{p.nome}</strong> <span className="suave">— {p.descricao}</span>
          </span>
        </label>
      ))}
      {travado && <small className="suave">Você não pode mudar o seu próprio perfil.</small>}
    </fieldset>
  );
}

interface NovoProps {
  aoSalvar: (u: Usuario) => void;
  aoFechar: () => void;
}

export function NovoUsuarioDialogo({ aoSalvar, aoFechar }: NovoProps) {
  const [form, setForm] = useState<UsuarioRequest>({ login: '', nome: '', senha: '', perfil: 'CAIXA' });
  const [erros, setErros] = useState<Partial<Record<keyof UsuarioRequest, string>>>({});
  const envio = useEnvio();
  const api = errosDaApi(envio.erro);
  const erro = (c: keyof UsuarioRequest) => erros[c] ?? api[c];
  const mudar = (c: 'login' | 'nome' | 'senha') => (e: { target: { value: string } }) => {
    setForm((f) => ({ ...f, [c]: e.target.value }));
    setErros(({ [c]: _, ...resto }) => resto);
  };

  async function salvar(e: FormEvent) {
    e.preventDefault();
    const { req, erros: novos } = validarNovoUsuario(form);
    setErros(novos);
    if (!req) return;
    const u = await envio.executar(() => criarUsuario(req));
    if (u) aoSalvar(u);
  }

  return (
    <Dialogo titulo="Novo usuário" aoFechar={aoFechar} largura={560}>
      <form className="pilha" onSubmit={salvar} noValidate>
        <Campo rotulo="Login" value={form.login} onChange={mudar('login')} erro={erro('login')} maxLength={50} autoComplete="off" dica="Não muda depois. Ex.: maria.silva" />
        <Campo rotulo="Nome" value={form.nome} onChange={mudar('nome')} erro={erro('nome')} maxLength={120} />
        <Campo
          rotulo="Senha inicial"
          type="password"
          value={form.senha}
          onChange={mudar('senha')}
          erro={erro('senha')}
          autoComplete="new-password"
          dica="10 caracteres ou mais, com maiúscula, minúscula e número, sem o login."
        />
        <EscolherPerfil valor={form.perfil} aoMudar={(perfil) => setForm((f) => ({ ...f, perfil }))} />
        <MensagemErro erro={envio.erro} listarCampos={false} />
        <div className="acoes fim">
          <button type="button" className="secundario" onClick={aoFechar}>
            Cancelar
          </button>
          <button type="submit" disabled={envio.enviando}>
            {envio.enviando ? 'Criando…' : 'Criar usuário'}
          </button>
        </div>
      </form>
    </Dialogo>
  );
}

interface EditarProps {
  usuario: Usuario;
  /** o próprio logado: o perfil fica travado */
  proprio: boolean;
  aoSalvar: (u: Usuario) => void;
  aoFechar: () => void;
}

export function EditarUsuarioDialogo({ usuario, proprio, aoSalvar, aoFechar }: EditarProps) {
  const [nome, setNome] = useState(usuario.nome);
  const [perfil, setPerfil] = useState<Perfil>(usuario.perfil);
  const [erroNome, setErroNome] = useState<string | undefined>();
  const envio = useEnvio();

  async function salvar(e: FormEvent) {
    e.preventDefault();
    const { req, erros } = validarEdicao({ nome, perfil });
    setErroNome(erros.nome);
    if (!req) return;
    const u = await envio.executar(() => atualizarUsuario(usuario.id, req));
    if (u) aoSalvar(u);
  }

  return (
    <Dialogo titulo={`Editar ${usuario.login}`} aoFechar={aoFechar} largura={560}>
      <form className="pilha" onSubmit={salvar} noValidate>
        <Campo rotulo="Nome" value={nome} onChange={(e) => setNome(e.target.value)} erro={erroNome ?? errosDaApi(envio.erro).nome} maxLength={120} />
        <EscolherPerfil valor={perfil} aoMudar={setPerfil} travado={proprio} />
        {perfil !== usuario.perfil && (
          <p className="mensagem aviso">O novo perfil vale a partir da próxima ação do usuário.</p>
        )}
        <MensagemErro erro={envio.erro} listarCampos={false} />
        <div className="acoes fim">
          <button type="button" className="secundario" onClick={aoFechar}>
            Cancelar
          </button>
          <button type="submit" disabled={envio.enviando}>
            {envio.enviando ? 'Salvando…' : 'Salvar'}
          </button>
        </div>
      </form>
    </Dialogo>
  );
}

interface SenhaProps {
  usuario: Usuario;
  /** a própria senha: depois de trocar, entra de novo com a nova */
  proprio: boolean;
  aoSalvar: () => void;
  aoFechar: () => void;
}

export function SenhaDialogo({ usuario, proprio, aoSalvar, aoFechar }: SenhaProps) {
  const [senha, setSenha] = useState('');
  const [confirmacao, setConfirmacao] = useState('');
  const [erros, setErros] = useState<{ senha?: string; confirmacao?: string }>({});
  const envio = useEnvio();

  async function salvar(e: FormEvent) {
    e.preventDefault();
    const novos: { senha?: string; confirmacao?: string } = {};
    const fraca = erroSenha(senha, usuario.login);
    if (fraca) novos.senha = fraca;
    if (senha !== confirmacao) novos.confirmacao = 'As senhas não conferem';
    setErros(novos);
    if (Object.keys(novos).length > 0) return;
    const ok = await envio.executar(async () => {
      await redefinirSenha(usuario.id, senha);
      return true;
    });
    if (ok) aoSalvar();
  }

  return (
    <Dialogo titulo={`Nova senha de ${usuario.login}`} aoFechar={aoFechar}>
      <form className="pilha" onSubmit={salvar} noValidate>
        <Campo
          rotulo="Nova senha"
          type="password"
          value={senha}
          onChange={(e) => setSenha(e.target.value)}
          erro={erros.senha ?? errosDaApi(envio.erro).senha}
          autoComplete="new-password"
          dica="10 caracteres ou mais, com maiúscula, minúscula e número, sem o login."
        />
        <Campo
          rotulo="Repita a senha"
          type="password"
          value={confirmacao}
          onChange={(e) => setConfirmacao(e.target.value)}
          erro={erros.confirmacao}
          autoComplete="new-password"
        />
        {proprio ? (
          <p className="mensagem aviso">É a sua senha: depois de trocar, você entra de novo com a nova.</p>
        ) : (
          <p className="suave dica">Passe a senha ao usuário pessoalmente. Ela não aparece na auditoria.</p>
        )}
        <MensagemErro erro={envio.erro} listarCampos={false} />
        <div className="acoes fim">
          <button type="button" className="secundario" onClick={aoFechar}>
            Cancelar
          </button>
          <button type="submit" disabled={envio.enviando}>
            {envio.enviando ? 'Salvando…' : 'Trocar senha'}
          </button>
        </div>
      </form>
    </Dialogo>
  );
}
