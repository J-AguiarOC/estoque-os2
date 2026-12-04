import type { ReactNode } from 'react';
import { Navigate, Route, Routes } from 'react-router';
import { useAuth, useUsuario } from './auth/AuthContext';
import { telaInicial, type Tela } from './auth/permissoes';
import { RotaProtegida } from './auth/RotaProtegida';
import { Layout } from './componentes/Layout';
import { Login } from './paginas/Login';
import { TelaAuditoria } from './paginas/auditoria/TelaAuditoria';
import { TelaCaixa } from './paginas/caixa/TelaCaixa';
import { TelaClientes } from './paginas/clientes/TelaClientes';
import { TelaOrdens } from './paginas/ordens/TelaOrdens';
import { TelaProdutos } from './paginas/produtos/TelaProdutos';
import { TelaRelatorios } from './paginas/relatorios/TelaRelatorios';
import { TelaUsuarios } from './paginas/usuarios/TelaUsuarios';
import { TelaVenda } from './paginas/venda/TelaVenda';
import { TelaVendas } from './paginas/vendas/TelaVendas';
import { caminhoDe, TELAS } from './telas';

/** Uma tela por item do menu (TELAS); faltar uma é erro de tipo. */
const PAGINAS: Record<Tela, ReactNode> = {
  venda: <TelaVenda />,
  caixa: <TelaCaixa />,
  vendas: <TelaVendas />,
  clientes: <TelaClientes />,
  produtos: <TelaProdutos />,
  ordens: <TelaOrdens />,
  relatorios: <TelaRelatorios />,
  usuarios: <TelaUsuarios />,
  auditoria: <TelaAuditoria />,
};

function Inicio() {
  return <Navigate to={caminhoDe(telaInicial(useUsuario().perfil))} replace />;
}

export function App() {
  const { verificando } = useAuth();
  if (verificando) return <p className="carregando">Carregando…</p>;

  return (
    <Routes>
      <Route path="/login" element={<Login />} />
      <Route
        element={
          <RotaProtegida>
            <Layout />
          </RotaProtegida>
        }
      >
        <Route index element={<Inicio />} />
        {TELAS.map((t) => (
          <Route
            key={t.tela}
            path={t.caminho}
            element={
              <RotaProtegida tela={t.tela}>
                {PAGINAS[t.tela]}
              </RotaProtegida>
            }
          />
        ))}
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
