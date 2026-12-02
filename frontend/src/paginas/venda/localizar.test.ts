import { describe, expect, it, vi } from 'vitest';
import { ErroApi } from '../../api/cliente';
import type { Produto } from '../../api/tipos';
import { localizar, type FontesProduto } from './localizar';

function produto(id: number, sku: string, codigoBarras: string | null = null): Produto {
  return {
    id, sku, nome: `Produto ${sku}`, descricao: null, precoVenda: 1, unidade: 'UN', codigoBarras,
    quantidadeEstoque: 1, estoqueMinimo: 0, abaixoDoMinimo: false, ativo: true,
  };
}

function fontes(porCodigo: Produto | null, busca: Produto[]): FontesProduto {
  return {
    porCodigo: vi.fn(() =>
      porCodigo ? Promise.resolve(porCodigo) : Promise.reject(new ErroApi(404, 'não encontrado')),
    ),
    buscar: vi.fn(() => Promise.resolve({ content: busca, page: { size: 20, number: 0, totalElements: busca.length, totalPages: 1 } })),
  };
}

describe('localizar', () => {
  it('código de barras vai direto à rota do leitor', async () => {
    const f = fontes(produto(1, 'PAR-1', '7891234567895'), []);
    await expect(localizar('7891234567895', f)).resolves.toMatchObject({ tipo: 'um', produto: { sku: 'PAR-1' } });
    expect(f.buscar).not.toHaveBeenCalled();
  });

  it('dígitos sem código cadastrado caem na busca (SKU numérico)', async () => {
    const f = fontes(null, [produto(1, '12345678')]);
    await expect(localizar('12345678', f)).resolves.toMatchObject({ tipo: 'um', produto: { sku: '12345678' } });
  });

  it('SKU exato ganha dos parecidos', async () => {
    const f = fontes(null, [produto(1, 'PAR-10'), produto(2, 'PAR-1'), produto(3, 'PAR-100')]);
    await expect(localizar('par-1', f)).resolves.toMatchObject({ tipo: 'um', produto: { id: 2 } });
    expect(f.porCodigo).not.toHaveBeenCalled();
  });

  it('um resultado entra direto; vários abrem a lista; nenhum avisa', async () => {
    await expect(localizar('arruela', fontes(null, [produto(1, 'ARR-1')]))).resolves.toMatchObject({ tipo: 'um' });
    await expect(localizar('par', fontes(null, [produto(1, 'PAR-1'), produto(2, 'PAR-2')]))).resolves.toMatchObject({
      tipo: 'varios',
    });
    await expect(localizar('xyz', fontes(null, []))).resolves.toEqual({ tipo: 'nenhum' });
  });

  it('erro que não é 404 no leitor sobe (sem rede, sem permissão)', async () => {
    const f: FontesProduto = {
      porCodigo: () => Promise.reject(new ErroApi(0, 'sem rede')),
      buscar: vi.fn(),
    };
    await expect(localizar('7891234567895', f)).rejects.toMatchObject({ status: 0 });
    expect(f.buscar).not.toHaveBeenCalled();
  });
});
