/** Do texto lido ao produto: código de barras primeiro, depois a busca por SKU ou nome. */
import { ErroApi } from '../../api/cliente';
import type { Pagina, Produto } from '../../api/tipos';
import { ehCodigoBarras } from './entradaCodigo';

export type Localizado =
  | { tipo: 'um'; produto: Produto }
  | { tipo: 'varios'; produtos: Produto[] }
  | { tipo: 'nenhum' };

export interface FontesProduto {
  porCodigo(codigo: string): Promise<Produto>;
  buscar(q: string): Promise<Pagina<Produto>>;
}

export async function localizar(termo: string, fontes: FontesProduto): Promise<Localizado> {
  if (ehCodigoBarras(termo)) {
    try {
      return { tipo: 'um', produto: await fontes.porCodigo(termo) };
    } catch (erro) {
      // 404: pode ser um SKU só de dígitos; segue para a busca geral
      if (!(erro instanceof ErroApi && erro.status === 404)) throw erro;
    }
  }
  const { content } = await fontes.buscar(termo);
  const sku = termo.toUpperCase();
  const exato = content.find((p) => p.sku === sku || p.codigoBarras === termo);
  if (exato) return { tipo: 'um', produto: exato };
  if (content.length === 1) return { tipo: 'um', produto: content[0]! };
  if (content.length === 0) return { tipo: 'nenhum' };
  return { tipo: 'varios', produtos: content };
}
