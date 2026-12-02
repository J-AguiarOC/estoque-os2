import { api } from './cliente';
import type { Cliente, ClienteRequest, Pagina } from './tipos';

/** Parte do nome ou começo do CPF/CNPJ (com ou sem pontuação). */
export function listarClientes(q: string, inativos: boolean, pagina: number, tamanho = 20): Promise<Pagina<Cliente>> {
  const params = new URLSearchParams({
    q,
    inativos: String(inativos),
    page: String(pagina),
    size: String(tamanho),
    sort: 'nome',
  });
  return api.get<Pagina<Cliente>>(`/api/clientes?${params}`);
}

export function criarCliente(req: ClienteRequest): Promise<Cliente> {
  return api.post<Cliente>('/api/clientes', req);
}

/** ADMIN e VENDAS. */
export function atualizarCliente(id: number, req: ClienteRequest): Promise<Cliente> {
  return api.put<Cliente>(`/api/clientes/${id}`, req);
}

/** Só ADMIN. */
export function inativarCliente(id: number): Promise<void> {
  return api.delete<void>(`/api/clientes/${id}`);
}

/** Só ADMIN. */
export function reativarCliente(id: number): Promise<Cliente> {
  return api.post<Cliente>(`/api/clientes/${id}/reativar`);
}
