import { api } from './cliente';
import type { OrdemServico, OrdemServicoRequest, OrdemServicoResumo, Pagina } from './tipos';

/** Lista, mais recentes primeiro. Os parâmetros vêm de paginas/ordens/ordem (paramsOrdens). */
export function listarOrdens(params: URLSearchParams): Promise<Pagina<OrdemServicoResumo>> {
  return api.get<Pagina<OrdemServicoResumo>>(`/api/ordens-servico?${params}`);
}

export function buscarOrdem(id: number): Promise<OrdemServico> {
  return api.get<OrdemServico>(`/api/ordens-servico/${id}`);
}

/** ADMIN e VENDAS. */
export function criarOrdem(req: OrdemServicoRequest): Promise<OrdemServico> {
  return api.post<OrdemServico>('/api/ordens-servico', req);
}

/** ADMIN e VENDAS, só enquanto a OS não está encerrada. Os itens enviados substituem os atuais. */
export function atualizarOrdem(id: number, req: OrdemServicoRequest): Promise<OrdemServico> {
  return api.put<OrdemServico>(`/api/ordens-servico/${id}`, req);
}

/** Também retoma uma OS que aguardava peças. */
export function iniciarOrdem(id: number): Promise<OrdemServico> {
  return api.patch<OrdemServico>(`/api/ordens-servico/${id}/iniciar`);
}

export function aguardarPecas(id: number): Promise<OrdemServico> {
  return api.patch<OrdemServico>(`/api/ordens-servico/${id}/aguardar-pecas`);
}

/** ADMIN, ESTOQUE e VENDAS. Baixa o estoque de todos os itens (tudo ou nada; 422 com as faltas). */
export function finalizarOrdem(id: number, solucao: string): Promise<OrdemServico> {
  return api.patch<OrdemServico>(`/api/ordens-servico/${id}/finalizar`, solucao.trim() ? { solucao: solucao.trim() } : {});
}

export function cancelarOrdem(id: number): Promise<OrdemServico> {
  return api.patch<OrdemServico>(`/api/ordens-servico/${id}/cancelar`);
}

/** HTML da via da OS (80 mm, sem valor fiscal). */
export function comprovanteOrdem(id: number): Promise<string> {
  return api.texto(`/api/ordens-servico/${id}/comprovante`);
}
