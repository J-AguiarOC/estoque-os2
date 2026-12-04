import { describe, expect, it } from 'vitest';
import type { RegistroAuditoria } from '../../api/tipos';
import { formatarDinheiro } from '../../util/dinheiro';
import { descreverMudanca, erroFiltroAuditoria, filtroDaUrl, linkDoRegistro, NOMES_ACOES, paramsAuditoria } from './auditoria';

const registro = (r: Partial<RegistroAuditoria>): RegistroAuditoria => ({
  id: 1,
  dataHora: '2026-12-04T10:00:00',
  usuario: 'admin',
  acao: 'ALTERACAO_PRECO_PRODUTO',
  entidade: 'PRODUTO',
  entidadeId: 5,
  campo: null,
  valorAnterior: null,
  valorNovo: null,
  detalhe: null,
  ...r,
});

describe('rótulos', () => {
  it('toda ação tem nome em português', () => {
    for (const nome of Object.values(NOMES_ACOES)) expect(nome).toMatch(/^[A-ZÁÉÍÓÚÇ]/);
    expect(Object.keys(NOMES_ACOES)).toHaveLength(13);
  });
});

describe('descreverMudanca', () => {
  it('CPF/CNPJ do cliente mascarado e formatado', () => {
    expect(
      descreverMudanca(registro({ campo: 'documento', valorAnterior: '***982247**', valorNovo: '**222333******' })),
    ).toBe('CPF/CNPJ: ***.982.247-** → **.222.333/****-**');
    expect(descreverMudanca(registro({ campo: 'documento', valorAnterior: null, valorNovo: '***982247**' }))).toBe(
      'CPF/CNPJ: ***.982.247-**',
    );
  });

  it('preço em reais', () => {
    expect(descreverMudanca(registro({ campo: 'precoVenda', valorAnterior: '25.00', valorNovo: '29.90' }))).toBe(
      `Preço de venda: ${formatarDinheiro(2500)} → ${formatarDinheiro(2990)}`,
    );
  });

  it('situação e ativo em palavras', () => {
    expect(descreverMudanca(registro({ campo: 'status', valorAnterior: 'EM_ANDAMENTO', valorNovo: 'CANCELADA' }))).toBe(
      'Situação: Em andamento → Cancelada',
    );
    expect(descreverMudanca(registro({ campo: 'ativo', valorAnterior: 'true', valorNovo: 'false' }))).toBe(
      'Situação: ativo → inativo',
    );
  });

  it('criação sem valor anterior; senha sem valores', () => {
    expect(descreverMudanca(registro({ campo: 'perfil', valorNovo: 'CAIXA' }))).toBe('Perfil: Caixa');
    expect(descreverMudanca(registro({ campo: 'senha' }))).toBe('Senha trocada');
    expect(descreverMudanca(registro({}))).toBe('');
  });
});

describe('filtros', () => {
  it('lê o registro da URL (vindo da OS ou do usuário)', () => {
    const f = filtroDaUrl(new URLSearchParams('entidade=ORDEM_SERVICO&entidadeId=12'), new Date(2026, 11, 4));
    expect(f).toMatchObject({ entidade: 'ORDEM_SERVICO', entidadeId: '12', de: '', ate: '' });
  });

  it('sem registro na URL, começa nos últimos 7 dias', () => {
    expect(filtroDaUrl(new URLSearchParams(), new Date(2026, 11, 4))).toMatchObject({ de: '2026-11-28', ate: '2026-12-04' });
  });

  it('parâmetros só com o que foi preenchido', () => {
    const p = paramsAuditoria({ acao: 'STATUS_USUARIO', usuario: ' Admin ', de: '', ate: '', entidade: '', entidadeId: '' }, 1);
    expect(p.toString()).toBe('page=1&size=50&acao=STATUS_USUARIO&usuario=admin');
  });

  it('o nº do registro só vai junto com o tipo (com "Todos" ele some da tela)', () => {
    const f = { acao: '' as const, usuario: '', de: '', ate: '', entidade: '', entidadeId: '5' };
    expect(paramsAuditoria(f, 0).has('entidadeId')).toBe(false);
    expect(erroFiltroAuditoria({ ...f, entidadeId: 'x' })).toBeNull();
    expect(paramsAuditoria({ ...f, entidade: 'VENDA' }, 0).get('entidadeId')).toBe('5');
  });

  it('período invertido e id com letras são recusados', () => {
    expect(erroFiltroAuditoria({ acao: '', usuario: '', de: '2026-12-05', ate: '2026-12-01', entidade: '', entidadeId: '' })).toBeTruthy();
    expect(erroFiltroAuditoria({ acao: '', usuario: '', de: '', ate: '', entidade: 'VENDA', entidadeId: '1a' })).toBeTruthy();
  });

  it('link para a OS afetada; os demais registros não têm tela de detalhe', () => {
    expect(linkDoRegistro(registro({ entidade: 'ORDEM_SERVICO', entidadeId: 3 }))).toBe('/ordens-servico?os=3');
    expect(linkDoRegistro(registro({ entidade: 'PRODUTO' }))).toBeNull();
  });
});
