import { CampoEdicao } from '../../componentes/CampoEdicao';
import { dinheiroParaEdicao, formatarDinheiro } from '../../util/dinheiro';
import type { Resumo } from './carrinho';
import { lerDesconto } from './entradaCodigo';

interface Props {
  resumo: Resumo;
  quantidadeItens: number;
  aoDescontoVenda: (centavos: number) => void;
  aoPagar: () => void;
  aoTerminarEdicao: () => void;
}

export function PainelTotais({ resumo, quantidadeItens, aoDescontoVenda, aoPagar, aoTerminarEdicao }: Props) {
  const aposItens = resumo.subtotal - resumo.descontoItens;
  return (
    <aside className="painel-totais">
      <dl>
        <dt>Itens</dt>
        <dd>{quantidadeItens}</dd>
        <dt>Subtotal</dt>
        <dd>{formatarDinheiro(resumo.subtotal)}</dd>
        <dt>Desconto nos itens</dt>
        <dd>{formatarDinheiro(resumo.descontoItens)}</dd>
        <dt>
          <label htmlFor="desconto-venda">
            Desconto na venda <kbd>F8</kbd>
          </label>
        </dt>
        <dd>
          <CampoEdicao
            id="desconto-venda"
            rotulo="Desconto na venda (R$ ou %)"
            texto={dinheiroParaEdicao(resumo.descontoVenda)}
            ler={(t) => lerDesconto(t, aposItens)}
            aoConfirmar={aoDescontoVenda}
            aoTerminar={aoTerminarEdicao}
          />
        </dd>
      </dl>
      <div className="total">
        <span>Total</span>
        <strong>{formatarDinheiro(resumo.total)}</strong>
      </div>
      {resumo.problemas.length > 0 && (
        <ul className="mensagem erro problemas">
          {resumo.problemas.map((p) => (
            <li key={p}>{p}</li>
          ))}
        </ul>
      )}
      <button
        type="button"
        className="pagar"
        onClick={aoPagar}
        disabled={quantidadeItens === 0 || resumo.problemas.length > 0}
      >
        Pagamento <kbd>F4</kbd>
      </button>
      <p className="dica suave">Descontos aceitam R$ (5,00) ou % (10%).</p>
    </aside>
  );
}
