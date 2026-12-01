import { api, type Credenciais } from './cliente';
import type { Me } from './tipos';

/** Com credenciais explícitas, serve de verificação de login. */
export function buscarMe(credenciais?: Credenciais): Promise<Me> {
  return api.get<Me>('/api/me', { credenciais });
}
