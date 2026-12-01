/**
 * Espelho dos DTOs (records) da API. Escritos à mão: quando um record mudar, mudar aqui.
 * Dinheiro e quantidade chegam como número JSON; converter com util/dinheiro e util/quantidade.
 */

export type Perfil = 'ADMIN' | 'ESTOQUE' | 'VENDAS' | 'CAIXA';

export type UnidadeMedida = 'UN' | 'KG' | 'G' | 'M' | 'L';

/** GET /api/me (MeResponse) */
export interface Me {
  login: string;
  nome: string;
  perfil: Perfil;
}

/** Corpo de erro RFC 7807 do ApiExceptionHandler (e do 429 do BloqueioLoginFilter). */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  /** 400: mensagem por campo */
  erros?: Record<string, string>;
}
