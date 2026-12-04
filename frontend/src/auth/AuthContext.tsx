import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { aoNaoAutorizado, definirCredenciais, ErroApi } from '../api/cliente';
import { buscarMe } from '../api/me';
import type { Me } from '../api/tipos';
import { MINUTOS_INATIVIDADE, monitorarInatividade } from './inatividade';
import {
  acaoAposFalhaNoF5,
  apagarCredenciais,
  apagarSessao,
  fimDoTurno,
  HORAS_MAXIMAS_SESSAO,
  lerSessao,
  manterSoDoLogin,
  registrarUso,
  salvarSessao,
  type SessaoSalva,
} from './sessao';

interface Auth {
  usuario: Me | null;
  /** Conferindo a sessão salva depois de um F5. */
  verificando: boolean;
  /** Por que a sessão acabou (mostrado na tela de login). */
  aviso: string | null;
  entrar(login: string, senha: string): Promise<void>;
  sair(aviso?: string): void;
}

const AuthContext = createContext<Auth | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [usuario, setUsuario] = useState<Me | null>(null);
  // horários da sessão em uso (criação e último uso), para o F5 não renovar o prazo
  const [prazo, setPrazo] = useState<SessaoSalva | null>(null);
  const [verificando, setVerificando] = useState(() => lerSessao() !== null);
  const [aviso, setAviso] = useState<string | null>(null);

  const sair = useCallback((motivo?: string) => {
    definirCredenciais(null);
    apagarSessao();
    setUsuario(null);
    setAviso(motivo ?? null);
  }, []);

  const entrar = useCallback(async (login: string, senha: string) => {
    const credenciais = { login: login.trim(), senha };
    const me = await buscarMe(credenciais);
    manterSoDoLogin(me.login); // a venda em andamento de outro operador não fica na aba
    definirCredenciais(credenciais);
    const agora = Date.now();
    salvarSessao(credenciais, agora);
    setPrazo({ credenciais, criadaEm: agora, ultimoUso: agora });
    setAviso(null);
    setUsuario(me);
  }, []);

  useEffect(() => {
    aoNaoAutorizado(() => sair('Sua sessão foi encerrada (senha alterada ou usuário desativado). Entre novamente.'));
  }, [sair]);

  // Depois de um F5: confere de novo a senha salva na aba.
  useEffect(() => {
    const salvas = lerSessao(); // vencida, nem confere: volta para o login
    if (!salvas) return;
    let vigente = true;
    buscarMe(salvas.credenciais)
      .then((me) => {
        if (!vigente) return;
        definirCredenciais(salvas.credenciais);
        setPrazo(salvas);
        setUsuario(me);
      })
      .catch((erro: unknown) => {
        if (!vigente) return;
        const status = erro instanceof ErroApi ? erro.status : 0;
        if (acaoAposFalhaNoF5(status) === 'sair') {
          apagarCredenciais(); // a venda em andamento fica para quando o mesmo login entrar de novo
        } else {
          // sem rede ou servidor indisponível: mantém a sessão salva para o próximo F5
          setAviso(erro instanceof Error ? erro.message : 'Servidor indisponível. Tente de novo em instantes.');
        }
      })
      .finally(() => {
        if (vigente) setVerificando(false);
      });
    return () => {
      vigente = false;
    };
  }, []);

  useEffect(() => {
    if (!usuario || !prazo) return;
    return monitorarInatividade(
      window,
      MINUTOS_INATIVIDADE * 60_000,
      (motivo) =>
        sair(
          motivo === 'limite'
            ? `Sessão encerrada depois de ${HORAS_MAXIMAS_SESSAO} horas. Entre novamente.`
            : `Sessão encerrada depois de ${MINUTOS_INATIVIDADE} minutos sem uso.`,
        ),
      { inicio: prazo.ultimoUso, expiraEm: fimDoTurno(prazo), aoUsar: registrarUso },
    );
  }, [usuario, prazo, sair]);

  const valor = useMemo(
    () => ({ usuario, verificando, aviso, entrar, sair }),
    [usuario, verificando, aviso, entrar, sair],
  );
  return <AuthContext.Provider value={valor}>{children}</AuthContext.Provider>;
}

export function useAuth(): Auth {
  const auth = useContext(AuthContext);
  if (!auth) throw new Error('useAuth fora do AuthProvider');
  return auth;
}

/** Para telas que só existem com alguém logado (dentro de RotaProtegida). */
export function useUsuario(): Me {
  const { usuario } = useAuth();
  if (!usuario) throw new Error('useUsuario sem usuário logado');
  return usuario;
}
