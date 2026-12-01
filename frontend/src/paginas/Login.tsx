import { useState, type FormEvent } from 'react';
import { Navigate, useLocation } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { telaInicial } from '../auth/permissoes';
import { MensagemErro } from '../componentes/MensagemErro';
import { caminhoDe, caminhoPermitido } from '../telas';

export function Login() {
  const { usuario, entrar, aviso } = useAuth();
  const local = useLocation();
  const [login, setLogin] = useState('');
  const [senha, setSenha] = useState('');
  const [erro, setErro] = useState<unknown>(null);
  const [enviando, setEnviando] = useState(false);

  if (usuario) {
    const pedido = (local.state as { de?: string } | null)?.de;
    const destino = caminhoPermitido(pedido, usuario.perfil) ?? caminhoDe(telaInicial(usuario.perfil));
    return <Navigate to={destino} replace />;
  }

  async function enviar(e: FormEvent) {
    e.preventDefault();
    setErro(null);
    setEnviando(true);
    try {
      await entrar(login, senha);
    } catch (falha) {
      setErro(falha);
      setSenha('');
    } finally {
      setEnviando(false);
    }
  }

  return (
    <main className="login">
      <form onSubmit={enviar} className="cartao">
        <h1>Estoque e PDV</h1>
        {aviso && !erro && <div className="mensagem aviso">{aviso}</div>}
        <MensagemErro erro={erro} />
        <label>
          Usuário
          <input
            value={login}
            onChange={(e) => setLogin(e.target.value)}
            autoFocus
            autoComplete="username"
            autoCapitalize="none"
            spellCheck={false}
            required
          />
        </label>
        <label>
          Senha
          <input
            type="password"
            value={senha}
            onChange={(e) => setSenha(e.target.value)}
            autoComplete="current-password"
            required
          />
        </label>
        <button type="submit" disabled={enviando}>
          {enviando ? 'Entrando…' : 'Entrar'}
        </button>
      </form>
    </main>
  );
}
