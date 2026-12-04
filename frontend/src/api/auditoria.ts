import { api } from './cliente';
import type { Pagina, RegistroAuditoria } from './tipos';

/** Só ADMIN. Mais recentes primeiro; os parâmetros vêm de paginas/auditoria/auditoria (paramsAuditoria). */
export function listarAuditoria(params: URLSearchParams): Promise<Pagina<RegistroAuditoria>> {
  return api.get<Pagina<RegistroAuditoria>>(`/api/auditoria?${params}`);
}
