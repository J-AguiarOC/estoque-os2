import { NavLink, Outlet } from 'react-router';
import { useAuth, useUsuario } from '../auth/AuthContext';
import { podeAcessar } from '../auth/permissoes';
import { TELAS } from '../telas';

export function Layout() {
  const usuario = useUsuario();
  const { sair } = useAuth();
  const itens = TELAS.filter((t) => podeAcessar(usuario.perfil, t.tela));

  return (
    <div className="app">
      <header className="topo">
        <span className="marca">Estoque e PDV</span>
        <nav className="menu">
          {itens.map((t) => (
            <NavLink key={t.tela} to={t.caminho}>
              {t.titulo}
            </NavLink>
          ))}
        </nav>
        <div className="usuario">
          <span>{usuario.nome}</span>
          <span className="perfil">{usuario.perfil}</span>
          <button type="button" className="secundario" onClick={() => sair()}>
            Sair
          </button>
        </div>
      </header>
      <main className="conteudo">
        <Outlet />
      </main>
    </div>
  );
}
