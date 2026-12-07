import { api } from './cliente';
import type { ImportacaoProdutos, Movimentacao, MovimentacaoRequest, Pagina, Produto, ProdutoRequest } from './tipos';

/** Produto ativo com o código de barras (leitor). 404 se não houver. */
export function produtoPorCodigo(codigo: string): Promise<Produto> {
  return api.get<Produto>(`/api/produtos/codigo/${encodeURIComponent(codigo)}`);
}

/** Parte do nome, parte do SKU ou código de barras exato; só produtos ativos. */
export function buscarProdutos(q: string, tamanho = 20): Promise<Pagina<Produto>> {
  const params = new URLSearchParams({ q, size: String(tamanho), sort: 'nome' });
  return api.get<Pagina<Produto>>(`/api/produtos?${params}`);
}

/** Lista da tela de produtos: página a página, com os inativos se pedidos. */
export function listarProdutos(q: string, inativos: boolean, pagina: number, tamanho = 20): Promise<Pagina<Produto>> {
  const params = new URLSearchParams({
    q,
    inativos: String(inativos),
    page: String(pagina),
    size: String(tamanho),
    sort: 'nome',
  });
  return api.get<Pagina<Produto>>(`/api/produtos?${params}`);
}

export function criarProduto(req: ProdutoRequest): Promise<Produto> {
  return api.post<Produto>('/api/produtos', req);
}

export function atualizarProduto(id: number, req: ProdutoRequest): Promise<Produto> {
  return api.put<Produto>(`/api/produtos/${id}`, req);
}

/** 422 se ainda houver estoque. */
export function inativarProduto(id: number): Promise<void> {
  return api.delete<void>(`/api/produtos/${id}`);
}

export function reativarProduto(id: number): Promise<Produto> {
  return api.post<Produto>(`/api/produtos/${id}/reativar`);
}

export function movimentar(id: number, req: MovimentacaoRequest): Promise<Movimentacao> {
  return api.post<Movimentacao>(`/api/produtos/${id}/movimentacoes`, req);
}

/** Mais recentes primeiro. */
export function historicoProduto(id: number, pagina: number, tamanho = 15): Promise<Pagina<Movimentacao>> {
  const params = new URLSearchParams({ page: String(pagina), size: String(tamanho) });
  return api.get<Pagina<Movimentacao>>(`/api/produtos/${id}/movimentacoes?${params}`);
}

/** Planilha CSV de produtos novos. simular=true só confere; sem simulação é tudo ou nada. */
export function importarProdutos(arquivo: Blob, simular: boolean): Promise<ImportacaoProdutos> {
  return api.enviarArquivo<ImportacaoProdutos>(`/api/produtos/importacao?simular=${simular}`, arquivo);
}
