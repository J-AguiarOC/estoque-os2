import { describe, expect, it } from 'vitest';
import type { Usuario } from '../../api/tipos';
import { acoesNoUsuario, problemasDaSenha, validarEdicao, validarNovoUsuario } from './formUsuario';

describe('problemasDaSenha (espelho de PoliticaSenha; a API decide)', () => {
  it('aceita senha forte', () => {
    expect(problemasDaSenha('Balcao2026x', 'joao')).toEqual([]);
  });

  it('lista cada regra que falta', () => {
    expect(problemasDaSenha('abc', 'joao')).toEqual([
      'mínimo de 10 caracteres',
      'pelo menos uma letra maiúscula',
      'pelo menos um número',
    ]);
  });

  it('não pode conter o login, sem diferença de maiúsculas', () => {
    expect(problemasDaSenha('Joao2026Balcao', 'JOAO')).toEqual(['não pode conter o login']);
  });

  it('acentos contam 2 bytes no limite de 72', () => {
    expect(problemasDaSenha('Á1' + 'ã'.repeat(35), 'x')).toContain('máximo de 72 bytes (letras acentuadas contam 2)');
  });
});

describe('validarNovoUsuario', () => {
  it('login no formato da API, nome e senha obrigatórios', () => {
    const { req, erros } = validarNovoUsuario({ login: 'jo ão', nome: ' ', senha: '', perfil: 'VENDAS' });
    expect(req).toBeNull();
    expect(Object.keys(erros).sort()).toEqual(['login', 'nome', 'senha']);
  });

  it('pedido aparado, com o login em minúsculas', () => {
    const { req } = validarNovoUsuario({ login: ' Maria.Silva ', nome: ' Maria ', senha: 'Balcao2026x', perfil: 'CAIXA' });
    expect(req).toEqual({ login: 'maria.silva', nome: 'Maria', senha: 'Balcao2026x', perfil: 'CAIXA' });
  });
});

describe('validarEdicao', () => {
  it('nome obrigatório', () => {
    expect(validarEdicao({ nome: '', perfil: 'VENDAS' }).erros.nome).toBeTruthy();
    expect(validarEdicao({ nome: ' Ana ', perfil: 'VENDAS' }).req).toEqual({ nome: 'Ana', perfil: 'VENDAS' });
  });
});

describe('acoesNoUsuario', () => {
  const u = (login: string, ativo = true): Usuario => ({ id: 1, login, nome: 'X', perfil: 'ADMIN', ativo, dataCriacao: '' });

  it('o próprio usuário não se desativa nem muda o próprio perfil', () => {
    expect(acoesNoUsuario(u('admin'), 'admin')).toEqual({ alternarAtivo: false, mudarPerfil: false });
  });

  it('os demais podem tudo (a API ainda protege o último ADMIN)', () => {
    expect(acoesNoUsuario(u('chefe'), 'admin')).toEqual({ alternarAtivo: true, mudarPerfil: true });
  });
});
