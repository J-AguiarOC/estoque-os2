import type { Cliente, ClienteRequest } from '../../api/tipos';
import { documentoMascarado, erroDocumento, formatarDocumento } from '../../util/documento';

export function formDeCliente(c?: Cliente): ClienteRequest {
  return {
    nome: c?.nome ?? '',
    documento: formatarDocumento(c?.documento ?? null),
    telefone: c?.telefone ?? '',
    email: c?.email ?? '',
  };
}

/**
 * Regras do ClienteRequest e do Documento.java; a API confere de novo. O documento mascarado (quem não é
 * ADMIN) volta como veio: a API o mantém.
 */
export function validarCliente(f: ClienteRequest): { req: ClienteRequest | null; erros: Partial<Record<keyof ClienteRequest, string>> } {
  const erros: Partial<Record<keyof ClienteRequest, string>> = {};
  const req: ClienteRequest = {
    nome: f.nome.trim(),
    documento: f.documento.trim(),
    telefone: f.telefone.trim(),
    email: f.email.trim(),
  };
  if (!req.nome) erros.nome = 'Informe o nome';
  else if (req.nome.length > 120) erros.nome = 'Até 120 caracteres';
  const doc = documentoMascarado(req.documento) ? null : erroDocumento(req.documento);
  if (doc) erros.documento = doc;
  if (req.telefone && !/^[0-9()+\- ]{1,20}$/.test(req.telefone)) erros.telefone = 'Até 20 caracteres: números, espaço, ( ) + -';
  if (req.email && (req.email.length > 120 || !/^[^@\s]+@[^@\s]+$/.test(req.email))) erros.email = 'E-mail inválido';
  return Object.keys(erros).length > 0 ? { req: null, erros } : { req, erros };
}
