import type { Perfil, Usuario, UsuarioAtualizacaoRequest, UsuarioRequest } from '../../api/tipos';

export const PERFIS: readonly { perfil: Perfil; nome: string; descricao: string }[] = [
  { perfil: 'CAIXA', nome: 'Caixa', descricao: 'Vende e opera o próprio caixa.' },
  { perfil: 'VENDAS', nome: 'Vendas', descricao: 'Vende, consulta todos os caixas e abre ordens de serviço.' },
  { perfil: 'ESTOQUE', nome: 'Estoque', descricao: 'Cadastra produtos, movimenta o estoque e finaliza OS.' },
  { perfil: 'ADMIN', nome: 'Administrador', descricao: 'Tudo, inclusive usuários, auditoria, preços e cancelamentos.' },
];

export function nomeDoPerfil(p: Perfil): string {
  return PERFIS.find((x) => x.perfil === p)?.nome ?? p;
}

const LOGIN = /^[A-Za-z0-9._-]{3,50}$/;

/**
 * Espelho de PoliticaSenha.java, para avisar antes de enviar. A lista de senhas comuns fica só na API:
 * o 400 dela aparece no campo.
 */
export function problemasDaSenha(senha: string, login: string): string[] {
  if (!senha.trim()) return ['informe a senha'];
  const problemas: string[] = [];
  if ([...senha].length < 10) problemas.push('mínimo de 10 caracteres');
  if (new TextEncoder().encode(senha).length > 72) problemas.push('máximo de 72 bytes (letras acentuadas contam 2)');
  if (!/\p{Ll}/u.test(senha)) problemas.push('pelo menos uma letra minúscula');
  if (!/\p{Lu}/u.test(senha)) problemas.push('pelo menos uma letra maiúscula');
  if (!/\p{Nd}/u.test(senha)) problemas.push('pelo menos um número');
  const l = login.trim().toLowerCase();
  if (l && senha.toLowerCase().includes(l)) problemas.push('não pode conter o login');
  return problemas;
}

export function erroSenha(senha: string, login: string): string | undefined {
  const p = problemasDaSenha(senha, login);
  return p.length > 0 ? `Senha fraca: ${p.join('; ')}` : undefined;
}

function erroNome(nome: string): string | undefined {
  if (!nome.trim()) return 'Informe o nome';
  if (nome.trim().length > 120) return 'Até 120 caracteres';
  return undefined;
}

export function validarNovoUsuario(f: UsuarioRequest): { req: UsuarioRequest | null; erros: Partial<Record<keyof UsuarioRequest, string>> } {
  const login = f.login.trim().toLowerCase();
  const erros: Partial<Record<keyof UsuarioRequest, string>> = {};
  if (!LOGIN.test(login)) erros.login = 'De 3 a 50 caracteres: letras sem acento, números, ponto, hífen ou sublinhado';
  const nome = erroNome(f.nome);
  if (nome) erros.nome = nome;
  const senha = erroSenha(f.senha, login);
  if (senha) erros.senha = senha;
  if (Object.keys(erros).length > 0) return { req: null, erros };
  return { req: { login, nome: f.nome.trim(), senha: f.senha, perfil: f.perfil }, erros };
}

export function validarEdicao(f: UsuarioAtualizacaoRequest): {
  req: UsuarioAtualizacaoRequest | null;
  erros: Partial<Record<keyof UsuarioAtualizacaoRequest, string>>;
} {
  const nome = erroNome(f.nome);
  return nome ? { req: null, erros: { nome } } : { req: { nome: f.nome.trim(), perfil: f.perfil }, erros: {} };
}

/** O próprio usuário logado não se desativa nem tira o próprio perfil (a API recusa com 422). */
export function acoesNoUsuario(u: Usuario, loginLogado: string): { alternarAtivo: boolean; mudarPerfil: boolean } {
  const proprio = u.login === loginLogado.toLowerCase();
  return { alternarAtivo: !proprio, mudarPerfil: !proprio };
}
