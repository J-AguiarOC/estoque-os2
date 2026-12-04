import { describe, expect, it } from 'vitest';
import { formDeCliente, validarCliente } from './formCliente';

describe('validarCliente', () => {
  it('só o nome é obrigatório', () => {
    expect(validarCliente({ nome: ' Balcão ', documento: '', telefone: '', email: '' })).toEqual({
      req: { nome: 'Balcão', documento: '', telefone: '', email: '' },
      erros: {},
    });
    expect(validarCliente({ nome: ' ', documento: '', telefone: '', email: '' }).erros.nome).toBeDefined();
  });

  it('confere CPF/CNPJ, telefone e e-mail', () => {
    const { req, erros } = validarCliente({ nome: 'X', documento: '529.982.247-24', telefone: 'abc', email: 'sem-arroba' });
    expect(req).toBeNull();
    expect(Object.keys(erros).sort()).toEqual(['documento', 'email', 'telefone']);
    expect(validarCliente({ nome: 'X', documento: '11.222.333/0001-81', telefone: '(11) 98765-4321', email: 'a@b.com' }).req).not.toBeNull();
  });
});

describe('formDeCliente', () => {
  it('mostra o documento formatado para editar', () => {
    const f = formDeCliente({ id: 1, nome: 'Maria', documento: '52998224725', telefone: null, email: null, ativo: true, dataCadastro: '' });
    expect(f).toEqual({ nome: 'Maria', documento: '529.982.247-25', telefone: '', email: '' });
  });
  it('documento mascarado volta como veio: a API mantém o cadastrado', () => {
    const f = formDeCliente({ id: 1, nome: 'Maria', documento: '***982247**', telefone: null, email: null, ativo: true, dataCadastro: '' });
    expect(f.documento).toBe('***.982.247-**');
    expect(validarCliente(f).req?.documento).toBe('***.982.247-**');
  });
});
