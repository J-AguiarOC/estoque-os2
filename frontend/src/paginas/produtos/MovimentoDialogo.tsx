import { useState, type FormEvent } from 'react';
import { movimentar } from '../../api/produtos';
import type { Movimentacao, Produto, TipoMovimentacao } from '../../api/tipos';
import { Campo, errosDaApi } from '../../componentes/Campo';
import { Dialogo } from '../../componentes/Dialogo';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useEnvio } from '../../hooks/useEnvio';
import { formatarQuantidade, paraMilesimos } from '../../util/quantidade';
import { validarMovimento, type ErrosForm, type FormMovimento } from './formProduto';

interface Props {
  produto: Produto;
  aoRegistrar: (mov: Movimentacao) => void;
  aoFechar: () => void;
}

/** Entrada (compra, carga inicial) ou saída manual (perda, uso interno). Vendas baixam sozinhas. */
export function MovimentoDialogo({ produto, aoRegistrar, aoFechar }: Props) {
  const [form, setForm] = useState<FormMovimento>({ tipo: 'ENTRADA', quantidade: '', preco: '', observacao: '' });
  const [erros, setErros] = useState<ErrosForm>({});
  const envio = useEnvio();
  const api = errosDaApi(envio.erro);

  async function registrar(e: FormEvent) {
    e.preventDefault();
    const { req, erros: novos } = validarMovimento(form, produto.unidade);
    setErros(novos);
    if (!req) return;
    const mov = await envio.executar(() => movimentar(produto.id, req));
    if (mov) aoRegistrar(mov);
  }

  const tipo = (t: TipoMovimentacao) => (
    <label className="opcao">
      <input type="radio" name="tipo" checked={form.tipo === t} onChange={() => setForm((f) => ({ ...f, tipo: t }))} />
      {t === 'ENTRADA' ? 'Entrada' : 'Saída'}
    </label>
  );

  return (
    <Dialogo titulo={`Movimentar ${produto.sku}`} aoFechar={aoFechar}>
      <form className="pilha" onSubmit={registrar} noValidate>
        <p className="suave">
          {produto.nome} · saldo atual <strong>{formatarQuantidade(paraMilesimos(produto.quantidadeEstoque), produto.unidade)}</strong>
        </p>
        <fieldset className="opcoes">
          <legend>Tipo</legend>
          {tipo('ENTRADA')}
          {tipo('SAIDA')}
        </fieldset>
        <Campo
          rotulo={`Quantidade (${produto.unidade})`}
          value={form.quantidade}
          onChange={(e) => setForm((f) => ({ ...f, quantidade: e.target.value }))}
          erro={erros.quantidade ?? api.quantidade}
          inputMode="decimal"
        />
        <Campo
          rotulo="Preço unitário (R$)"
          value={form.preco}
          onChange={(e) => setForm((f) => ({ ...f, preco: e.target.value }))}
          erro={erros.preco ?? api.precoUnitario}
          dica={form.tipo === 'ENTRADA' ? 'Vazio usa o preço de custo do cadastro.' : 'Vazio usa o preço de venda do cadastro.'}
          inputMode="decimal"
        />
        <Campo
          rotulo="Observação"
          value={form.observacao}
          onChange={(e) => setForm((f) => ({ ...f, observacao: e.target.value }))}
          erro={erros.observacao ?? api.observacao}
          placeholder="Ex.: NF 1234, perda, inventário"
          maxLength={255}
        />
        <MensagemErro erro={envio.erro} listarCampos={false} />
        <div className="acoes fim">
          <button type="button" className="secundario" onClick={aoFechar}>
            Cancelar
          </button>
          <button type="submit" disabled={envio.enviando}>
            {envio.enviando ? 'Registrando…' : form.tipo === 'ENTRADA' ? 'Registrar entrada' : 'Registrar saída'}
          </button>
        </div>
      </form>
    </Dialogo>
  );
}
