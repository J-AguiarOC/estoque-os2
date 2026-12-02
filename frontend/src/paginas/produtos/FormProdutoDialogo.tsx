import { useState, type FormEvent } from 'react';
import { atualizarProduto, criarProduto } from '../../api/produtos';
import type { Produto } from '../../api/tipos';
import { Campo, errosDaApi } from '../../componentes/Campo';
import { Dialogo } from '../../componentes/Dialogo';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useEnvio } from '../../hooks/useEnvio';
import { formDeProduto, UNIDADES, validarProduto, type ErrosForm, type FormProduto } from './formProduto';

interface Props {
  /** ausente = produto novo */
  produto?: Produto;
  aoSalvar: (produto: Produto) => void;
  aoFechar: () => void;
}

/** Cadastro e edição (ADMIN e ESTOQUE). O estoque não se edita aqui: só por entrada e saída. */
export function FormProdutoDialogo({ produto, aoSalvar, aoFechar }: Props) {
  const [form, setForm] = useState<FormProduto>(() => formDeProduto(produto));
  const [erros, setErros] = useState<ErrosForm>({});
  const envio = useEnvio();
  const api = errosDaApi(envio.erro);
  const erro = (campo: keyof FormProduto) => erros[campo] ?? api[campo];

  // editar o campo tira a mensagem dele; as demais ficam até o próximo Salvar
  const mudar = (campo: keyof FormProduto) => (e: { target: { value: string } }) => {
    setForm((f) => ({ ...f, [campo]: e.target.value }));
    setErros(({ [campo]: _, ...resto }) => resto);
  };

  async function salvar(e: FormEvent) {
    e.preventDefault();
    const { req, erros: novos } = validarProduto(form);
    setErros(novos);
    if (!req) return;
    const salvo = await envio.executar(() => (produto ? atualizarProduto(produto.id, req) : criarProduto(req)));
    if (salvo) aoSalvar(salvo);
  }

  return (
    <Dialogo titulo={produto ? `Editar ${produto.sku}` : 'Novo produto'} aoFechar={aoFechar} largura={620}>
      <form className="form-grade" onSubmit={salvar} noValidate>
        <Campo rotulo="SKU" value={form.sku} onChange={mudar('sku')} erro={erro('sku')} maxLength={50} autoComplete="off" />
        <Campo
          rotulo="Código de barras"
          value={form.codigoBarras}
          onChange={mudar('codigoBarras')}
          erro={erro('codigoBarras')}
          dica="Opcional. Leia a etiqueta com o leitor ou digite (8 a 14 dígitos)."
          inputMode="numeric"
          autoComplete="off"
        />
        <Campo largo rotulo="Nome" value={form.nome} onChange={mudar('nome')} erro={erro('nome')} maxLength={120} />
        <Campo largo rotulo="Descrição" value={form.descricao} onChange={mudar('descricao')} erro={erro('descricao')} maxLength={255} />
        <Campo rotulo="Preço de custo (R$)" value={form.precoCusto} onChange={mudar('precoCusto')} erro={erro('precoCusto')} inputMode="decimal" placeholder="0,00" />
        <Campo rotulo="Preço de venda (R$)" value={form.precoVenda} onChange={mudar('precoVenda')} erro={erro('precoVenda')} inputMode="decimal" placeholder="0,00" />
        <label className="campo">
          Unidade
          <select value={form.unidade} onChange={(e) => setForm((f) => ({ ...f, unidade: e.target.value as FormProduto['unidade'] }))}>
            {UNIDADES.map((u) => (
              <option key={u.valor} value={u.valor}>
                {u.rotulo}
              </option>
            ))}
          </select>
        </label>
        <Campo rotulo="Estoque mínimo" value={form.estoqueMinimo} onChange={mudar('estoqueMinimo')} erro={erro('estoqueMinimo')} inputMode="decimal" />
        <div className="largo">
          <MensagemErro erro={envio.erro} listarCampos={false} />
        </div>
        <div className="largo acoes fim">
          <button type="button" className="secundario" onClick={aoFechar}>
            Cancelar
          </button>
          <button type="submit" disabled={envio.enviando}>
            {envio.enviando ? 'Salvando…' : 'Salvar'}
          </button>
        </div>
      </form>
    </Dialogo>
  );
}
