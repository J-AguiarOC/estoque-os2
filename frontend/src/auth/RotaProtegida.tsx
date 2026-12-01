import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router';
import { useAuth } from './AuthContext';
import { podeAcessar, type Tela } from './permissoes';

/** Exige login e, se informada a tela, o perfil que a acessa. */
export function RotaProtegida({ tela, children }: { tela?: Tela; children: ReactNode }) {
  const { usuario } = useAuth();
  const local = useLocation();

  if (!usuario) {
    return <Navigate to="/login" replace state={{ de: local.pathname }} />;
  }
  if (tela && !podeAcessar(usuario.perfil, tela)) {
    return (
      <section>
        <h1>Sem permissão</h1>
        <p>O perfil {usuario.perfil} não acessa esta tela.</p>
      </section>
    );
  }
  return children;
}
