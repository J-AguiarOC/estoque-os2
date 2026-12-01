import { api } from './cliente';
import type { Pagina, Produto } from './tipos';

/** Produto ativo com o código de barras (leitor). 404 se não houver. */
export function produtoPorCodigo(codigo: string): Promise<Produto> {
  return api.get<Produto>(`/api/produtos/codigo/${encodeURIComponent(codigo)}`);
}

/** Parte do nome, parte do SKU ou código de barras exato; só produtos ativos. */
export function buscarProdutos(q: string, tamanho = 20): Promise<Pagina<Produto>> {
  const params = new URLSearchParams({ q, size: String(tamanho), sort: 'nome' });
  return api.get<Pagina<Produto>>(`/api/produtos?${params}`);
}
