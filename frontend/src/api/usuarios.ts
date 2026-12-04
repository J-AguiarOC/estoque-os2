import { api } from './cliente';
import type { Usuario, UsuarioAtualizacaoRequest, UsuarioRequest } from './tipos';

/** Tudo daqui é só do ADMIN. Lista em ordem de login (poucos usuários: sem paginação). */
export function listarUsuarios(): Promise<Usuario[]> {
  return api.get<Usuario[]>('/api/usuarios');
}

export function criarUsuario(req: UsuarioRequest): Promise<Usuario> {
  return api.post<Usuario>('/api/usuarios', req);
}

export function atualizarUsuario(id: number, req: UsuarioAtualizacaoRequest): Promise<Usuario> {
  return api.put<Usuario>(`/api/usuarios/${id}`, req);
}

export function definirAtivo(id: number, ativo: boolean): Promise<Usuario> {
  return api.patch<Usuario>(`/api/usuarios/${id}/status`, { ativo });
}

export function redefinirSenha(id: number, senha: string): Promise<void> {
  return api.put<void>(`/api/usuarios/${id}/senha`, { senha });
}
