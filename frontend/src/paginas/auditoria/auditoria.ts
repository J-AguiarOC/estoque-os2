import type { AcaoAuditada, RegistroAuditoria, StatusOrdemServico } from '../../api/tipos';
import { formatarDinheiro, lerDinheiro } from '../../util/dinheiro';
import { formatarDocumento } from '../../util/documento';
import { SITUACOES } from '../ordens/ordem';
import { periodo } from '../relatorios/relatorios';
import { nomeDoPerfil } from '../usuarios/formUsuario';

export const NOMES_ACOES: Record<AcaoAuditada, string> = {
  CANCELAMENTO_OS: 'Cancelamento de OS',
  ALTERACAO_PRECO_PRODUTO: 'Preço do produto alterado',
  PRECO_MANUAL_ITEM_OS: 'Preço manual em peça da OS',
  PRECO_MANUAL_VENDA: 'Preço manual na venda',
  DESCONTO_ACIMA_LIMITE: 'Desconto acima do limite',
  CANCELAMENTO_VENDA: 'Cancelamento de venda',
  DEVOLUCAO_VENDA: 'Devolução de venda',
  CRIACAO_USUARIO: 'Usuário criado',
  ALTERACAO_USUARIO: 'Usuário alterado',
  STATUS_USUARIO: 'Usuário ativado ou desativado',
  REDEFINICAO_SENHA: 'Senha redefinida',
  ALTERACAO_CLIENTE: 'Cliente alterado',
  STATUS_CLIENTE: 'Cliente ativado ou inativado',
};

export const NOMES_ENTIDADES: Record<string, string> = {
  ORDEM_SERVICO: 'OS',
  PRODUTO: 'Produto',
  VENDA: 'Venda',
  USUARIO: 'Usuário',
  CLIENTE: 'Cliente',
};

const NOMES_CAMPOS: Record<string, string> = {
  precoVenda: 'Preço de venda',
  precoCusto: 'Preço de custo',
  precoUnitario: 'Preço unitário',
  status: 'Situação',
  ativo: 'Situação',
  perfil: 'Perfil',
  nome: 'Nome',
  desconto: 'Desconto',
  valorDevolvido: 'Valor devolvido',
  documento: 'CPF/CNPJ',
  telefone: 'Telefone',
  email: 'E-mail',
};

const CAMPOS_DINHEIRO = new Set(['precoVenda', 'precoCusto', 'precoUnitario', 'desconto', 'valorDevolvido']);

function valor(campo: string, v: string): string {
  if (CAMPOS_DINHEIRO.has(campo)) {
    const c = lerDinheiro(v);
    return c === null ? v : formatarDinheiro(c);
  }
  if (campo === 'ativo') return v === 'true' ? 'ativo' : 'inativo';
  if (campo === 'perfil') return nomeDoPerfil(v as never);
  if (campo === 'documento') return formatarDocumento(v); // já vem mascarado da API
  if (campo === 'status' && v in SITUACOES) return SITUACOES[v as StatusOrdemServico];
  if (campo === 'status') return v.charAt(0) + v.slice(1).toLowerCase(); // CONCLUIDA → Concluida (venda)
  return v;
}

/** "Preço de venda: R$ 25,00 → R$ 29,90". A senha nunca tem valores gravados. */
export function descreverMudanca(r: RegistroAuditoria): string {
  if (!r.campo) return '';
  if (r.campo === 'senha') return 'Senha trocada';
  const nome = NOMES_CAMPOS[r.campo] ?? r.campo;
  const antes = r.valorAnterior === null ? null : valor(r.campo, r.valorAnterior);
  const depois = r.valorNovo === null ? null : valor(r.campo, r.valorNovo);
  if (antes !== null && depois !== null) return `${nome}: ${antes} → ${depois}`;
  return `${nome}: ${depois ?? antes ?? ''}`;
}

/** Tela de detalhe do registro afetado, quando há. */
export function linkDoRegistro(r: RegistroAuditoria): string | null {
  return r.entidade === 'ORDEM_SERVICO' ? `/ordens-servico?os=${r.entidadeId}` : null;
}

/** Textos do filtro; datas no formato do input date. */
export interface FiltroAuditoria {
  acao: AcaoAuditada | '';
  usuario: string;
  de: string;
  ate: string;
  entidade: string;
  entidadeId: string;
}

/**
 * Vindo de uma OS ou de um usuário ({@code ?entidade=&entidadeId=}), mostra todo o histórico dele.
 * Senão, os últimos 7 dias.
 */
export function filtroDaUrl(url: URLSearchParams, hoje: Date): FiltroAuditoria {
  const entidade = url.get('entidade') ?? '';
  const entidadeId = url.get('entidadeId') ?? '';
  const p = entidade ? { de: '', ate: '' } : periodo('semana', hoje);
  return { acao: '', usuario: '', ...p, entidade, entidadeId };
}

export function erroFiltroAuditoria(f: FiltroAuditoria): string | null {
  if (f.de && f.ate && f.de > f.ate) return 'A data inicial deve ser anterior ou igual à final.';
  if (f.entidade && f.entidadeId.trim() && !/^\d+$/.test(f.entidadeId.trim())) return 'O número do registro tem só dígitos.';
  return null;
}

export function paramsAuditoria(f: FiltroAuditoria, pagina: number, tamanho = 50): URLSearchParams {
  const p = new URLSearchParams({ page: String(pagina), size: String(tamanho) });
  if (f.acao) p.set('acao', f.acao);
  if (f.usuario.trim()) p.set('usuario', f.usuario.trim().toLowerCase());
  if (f.de) p.set('de', f.de);
  if (f.ate) p.set('ate', f.ate);
  // o nº só vale junto com o tipo de registro (com "Todos", o campo some da tela)
  if (f.entidade) {
    p.set('entidade', f.entidade);
    if (f.entidadeId.trim()) p.set('entidadeId', f.entidadeId.trim());
  }
  return p;
}
